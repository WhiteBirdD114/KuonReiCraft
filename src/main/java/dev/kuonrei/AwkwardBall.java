package dev.kuonrei;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class AwkwardBall extends ThrowableItemProjectile {
    private static final int WEAKNESS_TICKS = 6 * 20;
    private static final int CONCENTRATED_WEAKNESS_TICKS = 6 * 20;
    private static final String GUARD_SHOT = "KuonReiGuardShot";
    private GuardTarget guard;
    private boolean expiredGuardShot;
    private record GuardTarget(UUID sayori, UUID owner, UUID victim, UUID attacker) {}

    public AwkwardBall(EntityType<? extends AwkwardBall> type, Level level) { super(type, level); }
    public AwkwardBall(Level level, LivingEntity owner) { super(KuonReiMod.AWKWARD_PROJECTILE.get(), owner, level); }
    @Override protected Item getDefaultItem() { return KuonReiMod.AWKWARD_BALL.get(); }

    static AwkwardBall guardShot(ServerLevel level, YakumoSayori sayori, LivingEntity victim, Mob attacker) {
        AwkwardBall ball = new AwkwardBall(level, sayori);
        ball.guard = new GuardTarget(sayori.getUUID(), sayori.getOwnerUUID(), victim.getUUID(), attacker.getUUID());
        var aim = attacker.getBoundingBox().getCenter().subtract(ball.position());
        ball.setNoGravity(true);
        ball.shoot(aim.x, aim.y, aim.z, 1.75f, 0);
        return ball;
    }

    // Ordinary player and ReiPig beans retain their original behavior. No guard volley is saved.
    @Override public boolean shouldBeSaved() { return guard == null && !expiredGuardShot && super.shouldBeSaved(); }
    @Override public boolean canUsePortal(boolean allowPassengers) {
        return guard == null && !expiredGuardShot && super.canUsePortal(allowPassengers);
    }

    @Override public void gameEvent(Holder<GameEvent> event, Entity source) {
        // Don't let automatic fire become a remotely triggered sculk signal.
        if (!((guard != null || expiredGuardShot) && event == GameEvent.PROJECTILE_SHOOT))
            super.gameEvent(event, source);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // Fail closed even if another mod explicitly serializes an unsaveable projectile.
        if (guard != null || expiredGuardShot) tag.putBoolean(GUARD_SHOT, true);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        expiredGuardShot = tag.getBoolean(GUARD_SHOT);
    }

    @Override public void tick() {
        if (!level().isClientSide && (expiredGuardShot || guard != null && tickCount > 12)) {
            discard();
            return;
        }
        super.tick();
    }

    @Override public boolean deflect(ProjectileDeflection deflection, Entity deflector, Entity newOwner, boolean fromAttack) {
        if (guard != null || expiredGuardShot) {
            if (!level().isClientSide) discard();
            return false;
        }
        return super.deflect(deflection, deflector, newOwner, fromAttack);
    }

    @Override protected boolean canHitEntity(Entity target) {
        if (expiredGuardShot || guard != null && !guard.attacker().equals(target.getUUID())) return false;
        // Avoid friendly fire and chain reactions in a crowded pen.
        return !(getOwner() instanceof ReiPig && target instanceof ReiPig) && super.canHitEntity(target);
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level().isClientSide) return;
        Entity target = hit.getEntity();
        if (expiredGuardShot || guard != null && !validGuardHit(target)) return;
        if (target.hurt(damageSources().thrown(this, getOwner()), 2f)
                && target instanceof LivingEntity living && living.isAlive()) {
            MobEffectInstance current = living.getEffect(MobEffects.WEAKNESS);
            if (getItem().is(BeanContent.CONCENTRATED_BEAN.get())) {
                if (current != null && (current.isInfiniteDuration() || current.getAmplifier() > 1)) return;
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CONCENTRATED_WEAKNESS_TICKS, 1), getOwner());
                return;
            }
            int remaining = 0;
            if (current != null) {
                if (current.isInfiniteDuration() || current.getAmplifier() > 0) return;
                remaining = current.getDuration();
            }
            // Only guard against overflow of Minecraft's signed tick counter.
            int duration = (int) Math.min(Integer.MAX_VALUE, (long) remaining + WEAKNESS_TICKS);
            if (living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0), getOwner())
                    && duration > 1200 && living instanceof net.minecraft.server.level.ServerPlayer p)
                ReiProgress.award(p,"exhausted");
        }
    }

    private boolean validGuardHit(Entity target) {
        return level() instanceof ServerLevel level && target instanceof Mob attacker
            && guard.attacker().equals(attacker.getUUID())
            && getOwner() instanceof YakumoSayori sayori && guard.sayori().equals(sayori.getUUID())
            && Objects.equals(guard.owner(), sayori.getOwnerUUID())
            && level.getEntity(guard.victim()) instanceof LivingEntity victim
            && SayoriGuard.protects(sayori, victim, attacker);
    }

    @Override protected void onHit(HitResult hit) {
        if (guard == null && !expiredGuardShot) super.onHit(hit);
        // Guard beans stop at blocks without activating projectile-sensitive blocks or redirecting projectiles.
        else if (hit instanceof EntityHitResult entityHit) onHitEntity(entityHit);
        if (level() instanceof ServerLevel server) {
            var pos = hit.getLocation();
            server.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y, pos.z, 9, .12, .12, .12, .05);
            discard();
        }
    }
}
