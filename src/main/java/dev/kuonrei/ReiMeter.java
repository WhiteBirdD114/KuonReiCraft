package dev.kuonrei;

import java.util.Locale;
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
    private static final String[] DIRECTIONS = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};

    private ReiMeter(Item.Properties properties) { super(properties); }

    // Call before ITEMS.register(bus). The item itself needs no extra event listener.
    public static void register(IEventBus bus) { }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player) || !(level instanceof ServerLevel server)
                || !player.isAlive() || player.isFakePlayer() || player.isSpectator()) return;
        // Main hand wins if both hands contain a meter, preventing duplicate scans.
        if (player.getMainHandItem() != stack && (player.getOffhandItem() != stack
                || player.getMainHandItem().is(this))) return;
        // Sparse, staggered updates reduce work and action-bar contention.
        if (Math.floorMod(level.getGameTime() + player.getId() * 13L, 80L) == 0)
            SayoriFeedback.reading(player,reading(server,player),true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel server
                && !player.getCooldowns().isOnCooldown(this)) {
            if (serverPlayer.isFakePlayer() || serverPlayer.isSpectator()) return InteractionResultHolder.pass(stack);
            SayoriFeedback.reading(serverPlayer,reading(server,serverPlayer),false);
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

    // Only the candidate list is cached. Every reading rechecks life, position and distance.
    private record Sample(long tick, java.util.List<java.lang.ref.WeakReference<ReiPig>> pigs) {}
    private static final java.util.Map<ServerLevel,Sample> SAMPLES=new java.util.WeakHashMap<>();
    private static java.util.List<ReiPig> candidates(ServerLevel level,AABB box,int range) {
        if (range>0) return level.getEntitiesOfClass(ReiPig.class,box.inflate(range+.01),ReiPig::isAlive);
        long now=level.getGameTime();
        Sample sample=SAMPLES.get(level);
        if(sample==null || now<sample.tick || now-sample.tick>=10) {
            var refs=new java.util.ArrayList<java.lang.ref.WeakReference<ReiPig>>();
            for (ReiPig pig:level.getEntities(KuonReiMod.PIG.get(),ReiPig::isAlive))
                refs.add(new java.lang.ref.WeakReference<>(pig));
            sample=new Sample(now,refs);
            SAMPLES.put(level,sample);
        }
        var visible=new java.util.ArrayList<ReiPig>();
        for (var ref:sample.pigs) {
            var pig=ref.get();
            if (pig!=null && pig.level()==level && pig.isAlive()) visible.add(pig);
        }
        return visible;
    }

    private static Component reading(ServerLevel level, ServerPlayer player) {
        ReiPig nearest = null;
        double best = Double.POSITIVE_INFINITY;
        AABB a = player.getBoundingBox();
        int range=ReiBalance.meterRange();
        for (ReiPig pig : candidates(level,a,range)) {
            AABB b = pig.getBoundingBox();
            double x = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
            double y = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
            double z = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
            double d = x*x + y*y + z*z;
            if ((range==0 || d<=(double)range*range) && d < best) { best = d; nearest = pig; }
        }
        if (nearest == null && range>0) return Component.translatable("hint.kuonreicraft.range",range).withStyle(ChatFormatting.GRAY);
        if (nearest == null) return Component.translatable("message.kuonreicraft.rei_meter.none").withStyle(ChatFormatting.GRAY);
        if (best == 0) ReiProgress.award(player,"zero");
        double distance = Math.sqrt(best);
        double dx = nearest.getX() - player.getX(), dz = nearest.getZ() - player.getZ();
        Component direction;
        if (best == 0) {
            direction = Component.translatable("message.kuonreicraft.rei_meter.here");
        } else if (dx * dx + dz * dz < 0.000001) {
            direction = Component.translatable("message.kuonreicraft.rei_meter."+(nearest.getY()>player.getY()?"above":"below"));
        } else {
            int index = Math.floorMod((int)Math.round(Math.atan2(-dx, dz) / (Math.PI / 4)), 8);
            direction = Component.translatable("message.kuonreicraft.rei_meter.direction." + DIRECTIONS[index]);
        }
        ChatFormatting color = distance < 8 ? ChatFormatting.RED : distance < 24 ? ChatFormatting.GOLD
            : distance < 64 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        String signal = distance < 8 ? "▮▮▮▮" : distance < 24 ? "▮▮▮▯" : distance < 64 ? "▮▮▯▯" : "▮▯▯▯";
        return Component.translatable("message.kuonreicraft.rei_meter.reading", direction,
            String.format(Locale.ROOT, "%.1f", distance), signal).withStyle(color);
    }
}
