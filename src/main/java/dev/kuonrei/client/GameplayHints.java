package dev.kuonrei.client;

import dev.kuonrei.*;
import dev.kuonrei.client.ponder.SayoriPonder;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid=KuonReiMod.ID,value=Dist.CLIENT)
public final class GameplayHints {
    private record Caption(Component text,int until) {}
    private static final WeakHashMap<Entity,Caption> CAPTIONS=new WeakHashMap<>();
    private static int priority,until;
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){
        event.enqueueWork(()->{SayoriFeedback.listen(GameplayHints::receive);ReiMeter.listen(MeterArrow::accept);});
    }
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event){
        CAPTIONS.clear();priority=until=0;MeterArrow.reset();
    }
    static boolean busy(int now){return now<until;}
    private static void receive(SayoriFeedback.Cue cue){
        var mc=Minecraft.getInstance();var settings=HintSettingsScreen.settings();
        if(mc.level==null || mc.player==null || mc.options.hideGui)return;
        int kind=cue.kind();
        if(settings.immersive && kind!=SayoriFeedback.ACTIVE)return;
        if(kind==SayoriFeedback.CAPTION || kind==SayoriFeedback.FLAVOR){
            if(kind==SayoriFeedback.FLAVOR && !settings.flavor)return;
            var target=mc.level.getEntity(cue.entity());
            if(settings.bubbles && target!=null && target.distanceToSqr(mc.player)<256)
                CAPTIONS.put(target,new Caption(cue.text(),target.tickCount+40));
            return;
        }
        if(kind==SayoriFeedback.PASSIVE && !settings.meter || kind==SayoriFeedback.ERROR && !settings.errors)return;
        int now=mc.gui.getGuiTicks();
        if(now<until && priority>kind)return;
        priority=kind;until=now+(kind==SayoriFeedback.ERROR ? 28 : 36);
        mc.gui.setOverlayMessage(cue.text(),false);
    }
    @SubscribeEvent(priority=EventPriority.LOW) public static void caption(RenderNameTagEvent event){
        if(CAPTIONS.isEmpty())return;
        Entity target=event.getEntity();var cap=CAPTIONS.get(target);
        if(cap==null)return;
        if(target.tickCount>=cap.until){CAPTIONS.remove(target);return;}
        var mc=Minecraft.getInstance();var settings=HintSettingsScreen.settings();
        if(settings.immersive || !settings.bubbles || mc.options.hideGui || mc.player==null
            || target.isInvisibleTo(mc.player) || target.distanceToSqr(mc.player)>=256 || !mc.player.hasLineOfSight(target))return;
        event.setContent(cap.text);event.setCanRender(TriState.TRUE);
    }
    public static void tooltip(ItemTooltipEvent event){
        var item=event.getItemStack();
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        String key;
        if(id.getNamespace().equals(KuonReiMod.ID))key=BeanContent.isEightShot(item)?"volley":id.getPath();
        else if(SayoriBook.isArticle(item))key="article";
        else return;
        String prefix="hint.kuonreicraft.item."+key;
        if(!net.minecraft.client.resources.language.I18n.exists(prefix))return;
        var lines=event.getToolTip();var settings=HintSettingsScreen.settings();
        lines.add(Component.translatable(prefix).withStyle(ChatFormatting.GRAY));
        if (key.equals("article") && settings.flavor && !settings.immersive)
            lines.add(Component.translatable("tooltip.kuonreicraft.sayori.book").withStyle(ChatFormatting.DARK_GRAY,ChatFormatting.ITALIC));
        if(settings.details==2)return;
        // Ponder owns its own key label and binding. Never claim an unavailable scene.
        if(settings.details==0 && !key.equals("volley") && SayoriPonder.hasScene(item))return;
        if(settings.details==0 && !Screen.hasShiftDown()) {
            lines.add(Component.translatable("hint.kuonreicraft.shift").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        for(int i=1;i<=6;i++) {
            String detail=prefix+"."+i;
            if(!net.minecraft.client.resources.language.I18n.exists(detail))break;
            lines.add(Component.translatable(detail).withStyle(ChatFormatting.AQUA));
        }
        if(item.isDamageableItem() && !event.getFlags().isAdvanced())
            lines.add(Component.translatable("item.durability",item.getMaxDamage()-item.getDamageValue(),item.getMaxDamage()).withStyle(ChatFormatting.GRAY));
    }
}
