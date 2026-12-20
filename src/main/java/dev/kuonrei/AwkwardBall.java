package dev.kuonrei;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class AwkwardBall extends ThrowableItemProjectile {
    private static final int WEAKNESS_TICKS = 6 * 20;

    public AwkwardBall(EntityType<? extends AwkwardBall> type, Level level) { super(type, level); }
    public AwkwardBall(Level level, LivingEntity owner) { super(KuonReiMod.AWKWARD_PROJECTILE.get(), owner, level); }
    @Override protected Item getDefaultItem() { return KuonReiMod.AWKWARD_BALL.get(); }

    @Override protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level().isClientSide) return;
        Entity target = hit.getEntity();
        if (target.hurt(damageSources().thrown(this, getOwner()), 2f)
                && target instanceof LivingEntity living && living.isAlive()) {
            MobEffectInstance current = living.getEffect(MobEffects.WEAKNESS);
            int remaining = 0;
            if (current != null) {
                if (current.isInfiniteDuration() || current.getAmplifier() > 0) return;
                remaining = current.getDuration();
            }
            // Only guard against overflow of Minecraft's signed tick counter.
            int duration = (int) Math.min(Integer.MAX_VALUE, (long) remaining + WEAKNESS_TICKS);
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0), getOwner());
        }
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel server) {
            var pos = hit.getLocation();
            server.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y, pos.z, 9, .12, .12, .12, .05);
            discard();
        }
    }
}
