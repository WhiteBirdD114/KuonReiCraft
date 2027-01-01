package dev.kuonrei;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;

/** Server-side only scans: the entity index contains already loaded entities. */
public final class ReiMeter extends Item {
    public static final DeferredItem<ReiMeter> ITEM = KuonReiMod.ITEMS.register("rei_meter",
        () -> new ReiMeter(new Item.Properties().stacksTo(1)));
    public record Fix(int id, double x, double y, double z, boolean passive) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
        static final Type<Fix> TYPE=new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"meter_fix"));
        static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,Fix> CODEC=
            net.minecraft.network.codec.StreamCodec.composite(
                net.minecraft.network.codec.ByteBufCodecs.VAR_INT,Fix::id,
                net.minecraft.network.codec.ByteBufCodecs.DOUBLE,Fix::x,
                net.minecraft.network.codec.ByteBufCodecs.DOUBLE,Fix::y,
                net.minecraft.network.codec.ByteBufCodecs.DOUBLE,Fix::z,
                net.minecraft.network.codec.ByteBufCodecs.BOOL,Fix::passive,Fix::new);
        @Override public Type<Fix> type(){return TYPE;}
    }
    private static java.util.function.Consumer<Fix> receiver=fix->{};
    public static void listen(java.util.function.Consumer<Fix> client){receiver=client;}

    private ReiMeter(Item.Properties properties) { super(properties); }

    public static void register(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e)->{
            if(e.getLevel() instanceof ServerLevel world && e.getEntity() instanceof ReiPig) SAMPLES.remove(world);
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent e)->{
            if(e.getLevel() instanceof ServerLevel world && e.getEntity() instanceof ReiPig) SAMPLES.remove(world);
        });
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event)->
            event.registrar("1").optional().playToClient(Fix.TYPE,Fix.CODEC,(fix,ctx)->receiver.accept(fix)));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player) || !(level instanceof ServerLevel server)
                || !player.isAlive() || player.isFakePlayer() || player.isSpectator()) return;
        // Main hand wins if both hands contain a meter, preventing duplicate scans.
        if (player.getMainHandItem() != stack && (player.getOffhandItem() != stack
                || player.getMainHandItem().is(this))) return;
        reading(server,player,true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel server
                && !player.getCooldowns().isOnCooldown(this)) {
            if (serverPlayer.isFakePlayer() || serverPlayer.isSpectator()) return InteractionResultHolder.pass(stack);
            reading(server,serverPlayer,false);
            party(serverPlayer, null);
            player.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        if (!(entity instanceof YakumoSayori sayori)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isFakePlayer() && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
            String state = sayori.poseState().name().toLowerCase(Locale.ROOT);
            if (sayori.isFollowingOwner() && state.equals("patrol")) state="follow";
            SayoriFeedback.reading(p,Component.translatable("hint.kuonreicraft.scan",
                Component.translatable("message.kuonreicraft.sayori.state."+state)).withStyle(ChatFormatting.GOLD),false);
            SayoriProgress.grant(p,"meter");
            party(p,sayori);
            p.getCooldowns().addCooldown(this,20);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    private static void party(ServerPlayer player, YakumoSayori guest) {
        if (!player.isHolding(BurgerItem::isBurger) || !(player.level() instanceof ServerLevel level)) return;
        var area=player.getBoundingBox().inflate(10);
        if (guest==null) {
            guest=level.getEntitiesOfClass(YakumoSayori.class,area,
                m -> m.isAlive() && !m.busyWriting() && !m.isPassenger() && (!m.isTame() || m.isOwnedBy(player)))
                .stream().min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(player))).orElse(null);
        }
        if (guest==null || guest.isPassenger() || guest.busyWriting() || (guest.isTame() && !guest.isOwnedBy(player))) return;
        var pigs=level.getEntitiesOfClass(ReiPig.class,area,ReiPig::isAlive);
        if (pigs.size()<8) return;
        for (ReiPig pig:pigs) pig.faceGuest(guest);
        guest.restBriefly();
        level.sendParticles(ParticleTypes.HEART,guest.getX(),guest.getY()+1,guest.getZ(),4,.25,.18,.25,.02);
        SayoriProgress.grant(player,"party");
    }

    // Shared per-dimension membership, invalidated on spawn/unload. Positions are never cached.
    private record Sample(long tick, java.util.List<java.lang.ref.WeakReference<ReiPig>> pigs) {}
    private static final Map<ServerLevel,Sample> SAMPLES=new WeakHashMap<>();
    private static final Map<ServerPlayer,Tracking> TRACKING=new WeakHashMap<>();
    private static final class Tracking {
        long lastTick=-2, sent;
        int id=-2;
        boolean contact;
        double x,y,z;
        net.minecraft.resources.ResourceKey<Level> dimension;
    }
    private static Sample candidates(ServerLevel level,long now) {
        Sample sample=SAMPLES.get(level);
        if(sample==null || now<sample.tick || now-sample.tick>=20) {
            var refs=new java.util.ArrayList<java.lang.ref.WeakReference<ReiPig>>();
            for (ReiPig pig:level.getEntities(KuonReiMod.PIG.get(),ReiPig::isAlive))
                refs.add(new java.lang.ref.WeakReference<>(pig));
            sample=new Sample(now,refs);
            SAMPLES.put(level,sample);
        }
        return sample;
    }

    private static void reading(ServerLevel level, ServerPlayer player,boolean passive) {
        ReiPig nearest = null;
        double best = Double.POSITIVE_INFINITY;
        AABB a = player.getBoundingBox();
        int range=ReiBalance.meterRange();
        long now=level.getGameTime();
        Tracking last=TRACKING.computeIfAbsent(player,k->new Tracking());
        boolean first=last.dimension!=level.dimension() || now-last.lastTick>1 || now<last.lastTick;
        if(passive && !first && last.lastTick==now)return;
        last.dimension=level.dimension();last.lastTick=now;
        var pigs=candidates(level,now).pigs;
        for(int i=0;i<pigs.size();i++) {
            ReiPig pig=pigs.get(i).get();
            if(pig==null || !pig.isAlive() || pig.level()!=level)continue;
            AABB b = pig.getBoundingBox();
            double x = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
            double y = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
            double z = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
            double d = x*x + y*y + z*z;
            if ((range==0 || d<=(double)range*range) && d < best) { best = d; nearest = pig; }
        }
        if (best == 0 && (first || !last.contact)) ReiProgress.award(player,"zero");
        last.contact=best==0;
        // Send changes immediately, but never spam idle readings or no-target messages.
        int id=nearest==null ? -1 : nearest.getId();
        if(passive && !first && last.id==id) {
            if(nearest==null)return;
            if(now-last.sent<20 && nearest.distanceToSqr(last.x,last.y,last.z)<.0025)return;
        }
        last.id=id;last.sent=now;
        if(nearest!=null){last.x=nearest.getX();last.y=nearest.getY();last.z=nearest.getZ();}
        if (player.connection.hasChannel(Fix.TYPE)) {
            Fix fix=nearest==null ? new Fix(-1,0,0,0,passive) :
                new Fix(nearest.getId(),nearest.getX(),nearest.getY(),nearest.getZ(),passive);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,fix);
        }
        if (nearest==null) {
            var empty=range>0 ? Component.translatable("hint.kuonreicraft.range",range)
                : Component.translatable("message.kuonreicraft.rei_meter.none");
            SayoriFeedback.reading(player,empty.withStyle(ChatFormatting.GRAY),passive);
        }
    }
}
