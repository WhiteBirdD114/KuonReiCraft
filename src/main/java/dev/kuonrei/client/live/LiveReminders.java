package dev.kuonrei.client.live;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiProgress;
import net.neoforged.neoforge.network.PacketDistributor;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** All mutable reminder state is confined to the game client thread. */
@EventBusSubscriber(modid=KuonReiMod.ID, value=Dist.CLIENT)
public final class LiveReminders {
    private static final ExecutorService IO = Executors.newFixedThreadPool(2,
        Thread.ofPlatform().daemon().name("kuonreicraft-live-",0).factory());
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Shanghai"));
    private static final SoundEvent GREETING = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"live.greeting"));
    private static final String COMMAND = "kuonreicraft_live";
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(8000L);
    private static LiveSettings prefs;
    static boolean sayoriLive() {
        return connected && wasLive && prefs!=null && prefs.enabled && prefs.checkRoom
            && prefs.room==LiveSettings.DEFAULT_ROOM && "online".equals(roomStatus);
    }
    private static List<LiveFeed.Slot> slots = List.of();
    private static boolean claimAvailable;
    private static boolean connected, firstCheck, wasLive, openSettings;
    private static long readyAt, nextRoom, nextWiki, nextTick, revision, lastRefresh, pendingMute;
    private static CompletableFuture<?> roomJob, wikiJob;
    static String wikiStatus="idle", roomStatus="idle";

    private LiveReminders() {}
    static LiveSettings settings(){
        if (prefs==null) prefs=LiveSettings.read();
        return prefs;
    }
    static MutableComponent tr(String name,Object... args){
        return Component.translatable("live.kuonreicraft."+name,args);
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){
        ModList.get().getModContainerById(KuonReiMod.ID).orElseThrow().registerExtensionPoint(
            IConfigScreenFactory.class, (container, parent) -> new LiveSettingsScreen(parent));
    }
    @SubscribeEvent public static void commands(RegisterClientCommandsEvent event){
        event.getDispatcher().register(Commands.literal(COMMAND).executes(context -> {
            openSettings=true;
            return 1;
        }).then(Commands.literal("badge").executes(context->{
            if(claimAvailable){claimAvailable=false;claimBadge();}
            return 1;
        })).then(Commands.literal("skip").then(Commands.argument("start", LongArgumentType.longArg(1))
            .executes(context -> {
                long requested=LongArgumentType.getLong(context,"start");
                if(requested!=0 && requested==pendingMute){
                    LiveSettings s=settings();s.mutedStart=requested;s.mutedUntil=requested+7200;
                    s.save();pendingMute=0;
                    SystemToast.forceHide(Minecraft.getInstance().getToasts(),TOAST);
                    chat(tr("skipped"));
                }
                return 1;
            }))));
    }
    @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn event){
        reset();
        connected=true;
        firstCheck=true;
        readyAt=0;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){
        claimAvailable=false;
        connected=false;
        openSettings=false;
        reset();
    }
    private static void reset(){
        revision++;
        claimAvailable=false;
        if(roomJob!=null)roomJob.cancel(true);
        if(wikiJob!=null)wikiJob.cancel(true);
        roomJob=wikiJob=null;
        slots=List.of(); wasLive=false;pendingMute=0;
        nextRoom=nextWiki=nextTick=0;
        wikiStatus=roomStatus="idle";
    }
    static boolean apply(boolean refresh){
        boolean saved=settings().save();
        reset();
        if(!prefs.enabled){
            SystemToast.forceHide(Minecraft.getInstance().getToasts(),TOAST);
            Minecraft.getInstance().getSoundManager().stop(GREETING.getLocation(),null);
        }
        if(refresh && prefs.enabled){
            long now=Instant.now().getEpochSecond();
            if(readyAt!=0)readyAt=now;
            if(now>=lastRefresh+15){lastRefresh=now;poll(now);}
            else nextWiki=nextRoom=lastRefresh+15;
        }
        return saved;
    }
    private static MutableComponent settingsLink(){
        return tr("settings").withStyle(s->s.withColor(ChatFormatting.AQUA).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/"+COMMAND)));
    }
    private static MutableComponent link(String key,String url){
        return tr(key).withStyle(s->s.withColor(ChatFormatting.GREEN).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,url)));
    }
    private static void chat(Component message){Minecraft.getInstance().gui.getChat().addMessage(message);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        if(!connected || mc.player==null || mc.level==null) return;
        if(openSettings){openSettings=false;mc.setScreen(new LiveSettingsScreen(null));}
        long now=System.currentTimeMillis()/1000;
        if(now<nextTick)return;
        nextTick=now+1;
        LiveSettings s=settings();
        if(readyAt==0){
            if(mc.screen!=null)return;
            if(!s.introShown){
                chat(tr(s.enabled?"intro":"disabledIntro").append(" ").append(settingsLink()));
                s.introShown=true;s.save();
            }
            readyAt=now+10;
        }
        if(!s.enabled || now<readyAt || mc.screen instanceof LiveSettingsScreen)return;
        if(s.checkRoom && closeToStart(now) && nextRoom>now+60)nextRoom=now+60;
        poll(now);
        evaluate(now);
    }
    private static boolean active(long id){
        return revision==id && settings().enabled && Minecraft.getInstance().player!=null && connected;
    }
    private static void poll(long now){
        LiveSettings s=settings(); long id=revision; long room=s.room;String source=s.source;
        if(now>=nextWiki && wikiJob==null){
            wikiStatus="checking"; nextWiki=now+1800;
            wikiJob=CompletableFuture.supplyAsync(()->{
                try{return LiveFeed.schedule(source);}catch(Exception ignored){return null;}
            },IO).thenAcceptAsync(result->{
                if(revision!=id)return;
                wikiJob=null;
                if(result==null){wikiStatus="failed";nextWiki=Instant.now().getEpochSecond()+300;return;}
                slots=result;wikiStatus=result.isEmpty()?"empty":"ok";
                long time=Instant.now().getEpochSecond();
                if(closeToStart(time))nextRoom=Math.min(nextRoom,time+60);
            },Minecraft.getInstance());
        }
        if(s.checkRoom && now>=nextRoom && roomJob==null){
            roomStatus="checking"; nextRoom=now+(closeToStart(now)?60:s.pollMinutes*60L);
            roomJob=CompletableFuture.supplyAsync(()->{
                try{return LiveFeed.live(room);}catch(Exception ignored){return null;}
            },IO).thenAcceptAsync(result->{
                if(revision!=id)return;
                roomJob=null;
                if(result==null){roomStatus="failed";return;}
                roomStatus=result.live()?"online":"offline";
                if(!active(id))return;
                boolean joining=firstCheck; firstCheck=false;
                if(!result.live()){
                    wasLive=false;
                    if((room+":0").equals(s.lastLive)){s.lastLive="";s.save();}
                    return;
                }
                long time=Instant.now().getEpochSecond();
                long begin=result.start()==null?0:result.start().getEpochSecond();
                String key=room+":"+begin;
                boolean duplicate=key.equals(s.lastLive) || (wasLive && (begin==0 || (room+":0").equals(s.lastLive)));
                wasLive=true;
                if(duplicate){
                    if(begin>0 && !key.equals(s.lastLive)){s.lastLive=key;s.save();}
                    return;
                }
                pendingMute=0;
                s.lastLive=key;
                boolean muted=s.mutedStart>0 && time<=s.mutedUntil && time>=s.mutedStart-3600;
                s.mutedStart=s.mutedUntil=0;
                s.save();
                if(muted)return;
                if(joining && !s.joinNotice)return;
                long minutes=begin>0?Math.max(0,(time-begin)/60):0;
                Component title=minutes>0 && (joining || minutes>=s.pollMinutes+1)
                    ?streamText("ongoing",minutes):streamText(joining?"already":"now");
                MutableComponent body=result.title().isBlank()?streamText("defaultTitle"):Component.literal(result.title());
                if(s.playful && s.room==LiveSettings.DEFAULT_ROOM)body.append(" · ").append(tr("joke."+java.util.concurrent.ThreadLocalRandom.current().nextInt(4)));
                notifyPlayer(title,body,true);
                Minecraft client=Minecraft.getInstance();
                if(client.getConnection()!=null && client.getConnection().hasChannel(ReiProgress.LiveBadge.TYPE)){
                    if(client.isSingleplayer())claimBadge();
                    else {
                        claimAvailable=true;
                        if(s.display!=1)chat(tr("claim").withStyle(style->style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/"+COMMAND+" badge"))));
                    }
                }
            },Minecraft.getInstance());
        }
    }
    private static void claimBadge(){
        var connection=Minecraft.getInstance().getConnection();
        if(connection!=null && connection.hasChannel(ReiProgress.LiveBadge.TYPE))
            PacketDistributor.sendToServer(new ReiProgress.LiveBadge());
    }
    private static MutableComponent streamText(String key,Object... args){
        return tr((settings().room==LiveSettings.DEFAULT_ROOM?"":"room.")+key,args);
    }
    private static boolean closeToStart(long now){
        return slots.stream().anyMatch(slot->Math.abs(slot.start().getEpochSecond()-now)<=900);
    }
    private static void evaluate(long now){
        LiveSettings s=settings();
        if(s.checkRoom && (wasLive || roomJob!=null))return;
        for(var slot:slots){
            long start=slot.start().getEpochSecond(),left=start-now;
            String key=s.room+":"+start;
            if(start==s.mutedStart && now<=s.mutedUntil)continue;
            if(left>0 && left<=s.leadMinutes*60L && key.equals(s.lastSoon))break;
            boolean soon=left>0 && left<=s.leadMinutes*60L && !key.equals(s.lastSoon);
            boolean due=!s.checkRoom && left<=0 && left> -60 && !key.equals(s.lastDue);
            if(!soon && !due)continue;
            if(soon)s.lastSoon=key;else s.lastDue=key;
            pendingMute=soon && s.checkRoom?start:0;
            s.save();
            MutableComponent body=Component.literal(CLOCK.format(slot.start())+" · ")
                .append(slot.title().isBlank()?streamText("defaultTitle"):Component.literal(slot.title()));
            if(!slot.note().isBlank())body.append(" · ").append(slot.note());
            notifyPlayer(soon?streamText("soon",(left+59)/60):streamText("due"),body,false);
            break;
        }
    }
    static void notifyPlayer(Component title,Component body,boolean live){
        Minecraft mc=Minecraft.getInstance();LiveSettings s=settings();
        if(s.display!=2 || mc.player==null){
            String text=body.getString();
            if(text.codePointCount(0,text.length())>65)text=text.substring(0,text.offsetByCodePoints(0,64))+"…";
            mc.getToasts().addToast(SystemToast.multiline(mc,TOAST,title,Component.literal(text)));
        }
        if(s.display!=1 && mc.player!=null){
            MutableComponent line=Component.literal("[KuonReiCraft] ").withStyle(ChatFormatting.GOLD).append(title.copy().withStyle(ChatFormatting.YELLOW))
                .append("\n").append(body.copy().withStyle(ChatFormatting.WHITE)).append("\n")
                .append(link("watch","https://live.bilibili.com/"+s.room)).append("  ")
                .append(link("week",LiveFeed.schedulePage(s.source))).append("  ").append(settingsLink());
            if(!live && pendingMute!=0){
                String skip="/"+COMMAND+" skip "+pendingMute;
                line.append("  ").append(tr("skip").withStyle(style->style.withColor(ChatFormatting.GRAY)
                    .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,skip))));
            }
            chat(line);
        }
        if(s.sound!=0 && s.volume>0)mc.getSoundManager().play(SimpleSoundInstance.forUI(
            live && s.sound==1?GREETING:SoundEvents.EXPERIENCE_ORB_PICKUP,1f,s.volume/100f));
    }
}
