package dev.kuonrei;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Keeps vanilla squid behavior, with underwater steering and bubbles instead of ink. */
public final class Jellyfish extends Squid {
    private static final double SURFACE_MARGIN = 0.06;
    private static final double MAX_SWIM_SPEED = 0.32;
    private static final double EPSILON = 1.0e-6;
    private static final double[] DIVE_STEPS = {0.0, -0.04, -0.10, -0.16};
    private static final float[] TURN_ANGLES = {0.0F, Mth.PI / 4, -Mth.PI / 4, Mth.HALF_PI, -Mth.HALF_PI, Mth.PI};
    private Vec3 bankHeading = Vec3.ZERO;
    private int bankTurnTicks;

    public Jellyfish(EntityType<? extends Jellyfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Squid.createAttributes().add(Attributes.MAX_HEALTH, 6.0);
    }

    @Override
    protected ParticleOptions getInkParticle() {
        return ParticleTypes.BUBBLE;
    }

    @Override
    public void travel(Vec3 input) {
        // Correct the squid's queued velocity just before vanilla applies it, never on land.
        if (!level().isClientSide && isAlive() && !isNoAi() && isInWaterOrBubble()) {
            setDeltaMovement(steerInWater(getDeltaMovement()));
        } else {
            bankTurnTicks = 0;
        }
        super.travel(input);
    }

    private Vec3 steerInWater(Vec3 wanted) {
        double speed = wanted.length();
        if (speed > MAX_SWIM_SPEED) wanted = wanted.scale(MAX_SWIM_SPEED / speed);
        if (bankTurnTicks > 0) {
            bankTurnTicks--;
            double horizontalSpeed = wanted.horizontalDistance();
            wanted = new Vec3(bankHeading.x * horizontalSpeed, wanted.y, bankHeading.z * horizontalSpeed);
        }

        AABB box = getBoundingBox();
        AABB probe = box.expandTowards(0.0, SURFACE_MARGIN, 0.0);
        if (waterFill(probe.move(wanted)) >= 1.0 - EPSILON
                && (speed < EPSILON || isClear(box, wanted))) return wanted;

        Vec3 best = Vec3.ZERO;
        double bestFill = waterFill(probe);
        boolean bestTurned = false;
        Vec3 forward = new Vec3(wanted.x, 0.0, wanted.z);
        int turnCount = forward.lengthSqr() > EPSILON ? TURN_ANGLES.length : 0;
        // Try leveling out or diving along the current heading before turning along the bank.
        // If there isn't room to dive, keep a clear horizontal step rather than pushing into the floor.
        for (int direction = 0; direction <= turnCount; direction++) {
            Vec3 horizontal = direction == turnCount ? Vec3.ZERO : forward.yRot(TURN_ANGLES[direction]);
            for (int pitch = -1; pitch < DIVE_STEPS.length; pitch++) {
                double y = pitch < 0 ? wanted.y : DIVE_STEPS[pitch];
                if (pitch >= 0 && Math.abs(y - wanted.y) < EPSILON) continue;
                Vec3 step = new Vec3(horizontal.x, y, horizontal.z);
                if (step.lengthSqr() < EPSILON) continue;
                if (step.lengthSqr() > MAX_SWIM_SPEED * MAX_SWIM_SPEED) {
                    step = step.scale(MAX_SWIM_SPEED / step.length());
                }
                double fill = waterFill(probe.move(step));
                if (fill <= EPSILON || fill < bestFill - EPSILON
                        || (best != Vec3.ZERO && fill <= bestFill + EPSILON) || !isClear(box, step)) continue;
                best = step;
                bestFill = Math.max(bestFill, fill);
                bestTurned = direction > 0 && direction < turnCount;
                if (fill >= 1.0 - EPSILON) break;
            }
            if (bestFill >= 1.0 - EPSILON && best != Vec3.ZERO) break;
        }
        if (bestTurned) {
            // Keep the detour briefly so the unchanged vanilla heading doesn't bounce back into the wall.
            bankHeading = new Vec3(best.x, 0.0, best.z).normalize();
            bankTurnTicks = 8;
        }
        return best;
    }

    private boolean isClear(AABB box, Vec3 step) {
        // Like entity movement, check the vertical leg before the horizontal leg.
        return !level().getBlockCollisions(this, box.expandTowards(0.0, step.y, 0.0)).iterator().hasNext()
                && !level().getBlockCollisions(this, box.move(0.0, step.y, 0.0)
                        .expandTowards(step.x, 0.0, step.z)).iterator().hasNext();
    }

    /** Fraction of the projected body (plus headroom) filled by actual water, including flowing water. */
    private double waterFill(AABB box) {
        Level level = level();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double volume = 0.0;
        for (int x = Mth.floor(box.minX); x < box.maxX; x++) {
            double width = Math.min(box.maxX, x + 1.0) - Math.max(box.minX, x);
            for (int z = Mth.floor(box.minZ); z < box.maxZ; z++) {
                if (!level.hasChunkAt(x, z)) continue;
                double area = width * (Math.min(box.maxZ, z + 1.0) - Math.max(box.minZ, z));
                for (int y = Mth.floor(box.minY); y < box.maxY; y++) {
                    pos.set(x, y, z);
                    FluidState fluid = level.getFluidState(pos);
                    if (fluid.is(FluidTags.WATER)) {
                        double top = Math.min(box.maxY, y + (double) fluid.getHeight(level, pos));
                        volume += area * Math.max(0.0, top - Math.max(box.minY, y));
                    }
                }
            }
        }
        return volume / ((box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ));
    }
}
