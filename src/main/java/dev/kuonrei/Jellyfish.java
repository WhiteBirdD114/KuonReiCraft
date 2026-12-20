package dev.kuonrei;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.level.Level;

/** Uses the vanilla squid's aquatic movement, but emits bubbles instead of ink. */
public final class Jellyfish extends Squid {
    public Jellyfish(EntityType<? extends Jellyfish> type, Level level) { super(type, level); }
    @Override protected ParticleOptions getInkParticle() { return ParticleTypes.BUBBLE; }
}
