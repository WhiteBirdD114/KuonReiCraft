package dev.kuonrei;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = KuonReiMod.ID)
public final class SayoriGuard {
    private static final int RANGE = 10, ATTACK_RANGE = 12, WITNESS_RANGE = 16;
    private static final int BURST_SIZE = 8, SHOT_INTERVAL = 4, BURST_CD = 30 * 20;
    private static final int BAN_HITS = 3, HIT_GAP = 6 * 20, BAN_CD = 60 * 20;
    private static final int EFFECT_TICKS = 10 * 20, BADGE_CD = 45 * 20;
    private static final String DATA = "kuonreicraft:sayori_guard";
    private static final String BADGE_UNTIL = "kuonreicraft:sayori_badge_until";
    private static final String BURST_UNTIL = "BurstUntil", BAN_UNTIL = "BanUntil";
    private static final Component BURST_MESSAGE = Component.translatable("message.kuonreicraft.sayori.burst");

    // Only in-progress volleys are ticked; do not save queued shots or hold entity references.
    private static final Map<ServerLevel, Map<UUID, Volley>> ACTIVE = new HashMap<>();
    private record Volley(UUID victim, UUID attacker, UUID owner, long nextShot, int fired,
                          boolean announced) {}

    private SayoriGuard() {}

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (event.getNewDamage() <= 0 || !(victim.level() instanceof ServerLevel level)
                || !(victim instanceof ReiPig || victim instanceof ServerPlayer p && realPlayer(p))
                || !victim.isAlive()) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof Mob attacker) || !hostile(attacker, victim)
                || !directMobAttack(source, attacker, victim) || !near(victim, attacker, ATTACK_RANGE)) return;

        YakumoSayori nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (YakumoSayori sayori : level.getEntitiesOfClass(YakumoSayori.class,
                victim.getBoundingBox().inflate(RANGE), s -> protects(s, victim, attacker))) {
            double candidate = sayori.distanceToSqr(victim);
            if (nearest == null || candidate < distance || candidate == distance && sayori.getId() < nearest.getId()) {
                nearest = sayori;
                distance = candidate;
            }
        }
        // Pick one defender before checking cooldowns, so nearby Sayoris do not all fire or rotate.
        if (nearest == null) return;
        long now = clock(level);
        CompoundTag data = state(nearest);
        boolean burst = now >= data.getLong(BURST_UNTIL);
        if (burst) data.putLong(BURST_UNTIL, now + BURST_CD);
        boolean ban = victim instanceof ServerPlayer && countOwnerHit(data, victim, attacker, now)
            && debuff(attacker, nearest, 3, 1);
        if (ban) {
            data.putLong(BAN_UNTIL, now + BAN_CD);
            nearest.guardPose();
            Component message = Component.translatable("message.kuonreicraft.sayori.ban", attacker.getDisplayName());
            notifyWitnesses(level, nearest, attacker, burst ? BURST_MESSAGE.copy().append(" ").append(message) : message);
        }
        if (burst) {
            ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>()).put(nearest.getUUID(),
                new Volley(victim.getUUID(), attacker.getUUID(), nearest.getOwnerUUID(), now + 1, 0, ban));
        }
    }

    private static boolean directMobAttack(DamageSource source, Mob attacker, LivingEntity victim) {
        Entity direct = source.getDirectEntity();
        LivingEntity target = attacker.getTarget();
        // Provoking a neutral mob (including via a pet) is not a guard trigger.
        LivingEntity provoker = attacker.getLastHurtByMob();
        if (attacker instanceof NeutralMob && (provoker instanceof Player
                || provoker instanceof OwnableEntity own && own.getOwnerUUID() != null)) return false;
        return !source.is(DamageTypes.THORNS)
            && (direct == attacker ? target == victim || target == null && !(attacker instanceof NeutralMob)
                // Do not treat arrows deliberately intercepted by players as attacks on them.
                : target == victim && direct instanceof TraceableEntity trace && trace.getOwner() == attacker);
    }

    private static boolean countOwnerHit(CompoundTag data, LivingEntity owner, Mob attacker, long now) {
        if (now < data.getLong(BAN_UNTIL)) return false;
        boolean same = data.hasUUID("HitOwner") && owner.getUUID().equals(data.getUUID("HitOwner"))
            && data.hasUUID("HitAttacker") && attacker.getUUID().equals(data.getUUID("HitAttacker"));
        long last = data.getLong("HitAt");
        if (same && last == now) return false;
        int hits = same && now > last && now - last <= HIT_GAP ? data.getInt("HitCount") + 1 : 1;
        if (hits >= BAN_HITS) {
            data.remove("HitOwner");
            data.remove("HitAttacker");
            data.remove("HitAt");
            data.remove("HitCount");
            return true;
        }
        data.putUUID("HitOwner", owner.getUUID());
        data.putUUID("HitAttacker", attacker.getUUID());
        data.putLong("HitAt", now);
        data.putInt("HitCount", hits);
        return false;
    }

    @SubscribeEvent
    public static void tickVolleys(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Map<UUID, Volley> volleys = ACTIVE.get(level);
        if (volleys == null) return;
        long now = clock(level);
        // Projectile spawn hooks may synchronously start other volleys.
        for (var entry : Map.copyOf(volleys).entrySet()) {
            Volley volley = entry.getValue();
            if (volley.nextShot() > now) continue;
            if (!(level.getEntity(entry.getKey()) instanceof YakumoSayori sayori)
                    || !(level.getEntity(volley.victim()) instanceof LivingEntity victim)
                    || !(level.getEntity(volley.attacker()) instanceof Mob attacker)
                    || !Objects.equals(sayori.getOwnerUUID(), volley.owner())
                    || !protects(sayori, victim, attacker)) {
                volleys.remove(entry.getKey(), volley);
                continue;
            }
            var ball = AwkwardBall.guardShot(level, sayori, victim, attacker);
            if (!level.addFreshEntity(ball)) {
                volleys.remove(entry.getKey(), volley);
                continue;
            }
            sayori.guardPose();
            sayori.getLookControl().setLookAt(attacker, 30, 30);
            level.playSound(null, sayori.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, .45f, 1f);
            if (volley.fired() == 0) {
                clouds(level, sayori);
                if (!volley.announced()) notifyWitnesses(level, sayori, null, BURST_MESSAGE);
            }
            if (volley.fired() + 1 == BURST_SIZE) volleys.remove(entry.getKey(), volley);
            else volleys.replace(entry.getKey(), volley, new Volley(volley.victim(), volley.attacker(), volley.owner(),
                now + SHOT_INTERVAL, volley.fired() + 1, volley.announced()));
        }
        if (volleys.isEmpty()) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    static boolean protects(YakumoSayori sayori, LivingEntity victim, Mob attacker) {
        if (!sayori.isAlive() || sayori.isNoAi() || sayori.isPassenger() || sayori.busyWriting()
                || !(sayori.level() instanceof ServerLevel level)
                || !victim.isAlive() || !near(sayori, victim, RANGE) || !near(sayori, attacker, ATTACK_RANGE)
                || !near(victim, attacker, ATTACK_RANGE)
                || !(victim instanceof ReiPig || victim instanceof ServerPlayer p && realPlayer(p)
                    && sayori.isOwnedBy(p))
                || !hostile(attacker, victim) || !hostile(attacker, sayori)) return false;
        UUID ownerId = sayori.getOwnerUUID();
        LivingEntity owner = ownerId == null ? null : sayori.getOwner();
        if (ownerId != null && owner == null) owner = level.getServer().getPlayerList().getPlayer(ownerId);
        // Without a known owner we cannot check their team. Fail closed for tamed defenders.
        return (ownerId == null || owner != null && hostile(attacker, owner)) && sayori.hasLineOfSight(attacker);
    }

    private static boolean hostile(LivingEntity target, LivingEntity protectedEntity) {
        return target instanceof Mob mob && mob instanceof Enemy && mob.isAlive() && !mob.isInvulnerable()
            && !mob.isSpectator() && !mob.isPassenger() && !mob.isVehicle()
            && !(mob instanceof TamableAnimal) && !(mob instanceof OwnableEntity own && own.getOwnerUUID() != null)
            && !(mob instanceof TraceableEntity trace && trace.getOwner() instanceof Player)
            && !mob.getType().is(Tags.EntityTypes.BOSSES) && mob.getType() != EntityType.ENDER_DRAGON
            && mob.getType() != EntityType.WITHER && mob.getType() != EntityType.WARDEN
            && mob != protectedEntity && !protectedEntity.isAlliedTo(mob) && !mob.isAlliedTo(protectedEntity);
    }

    private static boolean near(Entity a, Entity b, int range) {
        return a.level() == b.level() && a.distanceToSqr(b) <= range * range;
    }

    private static boolean realPlayer(ServerPlayer player) {
        return !player.isFakePlayer() && !player.isSpectator();
    }

    private static CompoundTag state(YakumoSayori sayori) {
        CompoundTag persistent = sayori.getPersistentData();
        CompoundTag data = persistent.getCompound(DATA);
        persistent.put(DATA, data);
        return data;
    }

    private static long clock(ServerLevel level) { return level.getServer().overworld().getGameTime(); }

    private static boolean debuff(LivingEntity target, LivingEntity source, int slow, int weakness) {
        boolean slowed = target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EFFECT_TICKS, slow), source);
        boolean weakened = target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EFFECT_TICKS, weakness), source);
        return slowed || weakened;
    }

    private static void clouds(ServerLevel level, YakumoSayori sayori) {
        for (int i = 0; i < BURST_SIZE; i++) {
            double angle = i * Math.PI / 4;
            double x = Math.cos(angle), z = Math.sin(angle);
            level.sendParticles(ParticleTypes.CLOUD, sayori.getX() + .45 * x, sayori.getY() + .5,
                sayori.getZ() + .45 * z, 0, .02 * x, .02, .02 * z, 1);
        }
    }

    private static void notifyWitnesses(ServerLevel level, YakumoSayori sayori, Mob banned, Component message) {
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                sayori.getBoundingBox().inflate(WITNESS_RANGE), p -> realPlayer(p) && p.isAlive()
                    && near(p, sayori, WITNESS_RANGE) && !sayori.isInvisibleTo(p) && p.hasLineOfSight(sayori))) {
            if (banned != null && (!near(player, banned, WITNESS_RANGE) || banned.isInvisibleTo(player)
                    || !player.hasLineOfSight(banned))) continue;
            player.displayClientMessage(message, true);
            if (banned != null) SayoriProgress.grant(player, "ban");
        }
    }

    public static final class Badge extends Item {
        public Badge(Item.Properties properties) { super(properties); }

        @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player,
                LivingEntity target, InteractionHand hand) {
            if (player.isSpectator() || !player.isAlive() || target.level() != player.level() || !hostile(target, player)
                    || target instanceof NeutralMob neutral && neutral.getTarget() != player && !neutral.isAngryAt(player)
                    || !player.canInteractWithEntity(target, 0) || !player.hasLineOfSight(target))
                return InteractionResult.PASS;
            if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            if (!realPlayer(serverPlayer) || !serverPlayer.getItemInHand(hand).is(this)
                    || !stack.isDamageableItem()) return InteractionResult.FAIL;

            CompoundTag playerData = serverPlayer.getPersistentData();
            CompoundTag persisted = playerData.getCompound(Player.PERSISTED_NBT_TAG);
            long now = clock(serverPlayer.serverLevel());
            long remaining = persisted.getLong(BADGE_UNTIL) - now;
            if (remaining > 0) {
                serverPlayer.getCooldowns().addCooldown(this, (int) Math.min(remaining, BADGE_CD));
                return InteractionResult.FAIL;
            }
            if (!debuff(target, serverPlayer, 1, 0)) return InteractionResult.FAIL;
            persisted.putLong(BADGE_UNTIL, now + BADGE_CD);
            playerData.put(Player.PERSISTED_NBT_TAG, persisted);
            player.getCooldowns().addCooldown(this, BADGE_CD);
            player.awardStat(Stats.ITEM_USED.get(this));
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            return InteractionResult.CONSUME;
        }
    }
}
