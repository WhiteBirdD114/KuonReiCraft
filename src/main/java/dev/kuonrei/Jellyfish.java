package dev.kuonrei;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Keeps vanilla squid behavior, with underwater steering and bubbles instead of ink. */
public final class Jellyfish extends Squid {
    private static final EntityDataAccessor<Boolean> ADMIRAL = SynchedEntityData.defineId(Jellyfish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DRY = SynchedEntityData.defineId(Jellyfish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HAT = SynchedEntityData.defineId(Jellyfish.class, EntityDataSerializers.BOOLEAN);
    private static final AttributeModifier ADMIRAL_HEALTH = new AttributeModifier(
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "admiral_health"), 24, AttributeModifier.Operation.ADD_VALUE);
    private final AdmiralBehavior admiral = new AdmiralBehavior();
    private boolean justNamed;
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

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ADMIRAL, false);
        builder.define(DRY, false);
        builder.define(HAT, false);
    }

    public boolean isAdmiral() { return entityData.get(ADMIRAL); }
    public boolean isDryAdmiral() { return isAdmiral() && entityData.get(DRY); }
    public boolean hasMelonHat() { return !isAdmiral() && entityData.get(HAT); }

    @Override public void setCustomName(Component name) {
        super.setCustomName(name);
        if (level().isClientSide) return;
        boolean active = name != null && switch (name.getString().strip()) {
            case "DriedJellyfish", "干水母", "海蜇老大", "海蜇老板" -> true;
            default -> false;
        };
        justNamed = active;
        if (active == isAdmiral()) return;
        entityData.set(ADMIRAL, active);
        entityData.set(DRY, active && !isInWaterOrBubble());
        var max = getAttribute(Attributes.MAX_HEALTH);
        if (active) {
            // Entity.load sets CustomName before reading Health. Rebuild the bonus rather than saving it twice.
            max.addOrUpdateTransientModifier(ADMIRAL_HEALTH);
            if (isAlive()) setHealth(getMaxHealth());
            setPersistenceRequired();
        } else {
            max.removeModifier(ADMIRAL_HEALTH);
            setHealth(Math.min(getHealth(), getMaxHealth()));
            admiral.stop();
        }
    }

    // Mob.interact handles name tags before mobInteract, then emits this event with the actual user.
    @Override public void gameEvent(Holder<GameEvent> event, Entity source) {
        if (justNamed && event == GameEvent.ENTITY_INTERACT && source instanceof ServerPlayer player) {
            justNamed = false;
            MelonProgress.award(player, "name_admiral");
        }
        super.gameEvent(event, source);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (entityData.get(HAT)) tag.putBoolean("MelonHat", true);
        admiral.save(tag);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        justNamed = false;
        entityData.set(HAT, tag.getBoolean("MelonHat"));
        admiral.load(tag);
        if (isAdmiral() || hasMelonHat()) setPersistenceRequired();
    }

    @Override public boolean canAttack(LivingEntity target) {
        return !isAdmiral() && super.canAttack(target);
    }

    @Override protected void handleAirSupply(int air) {
        if (isAdmiral()) setAirSupply(getMaxAirSupply());
        else super.handleAirSupply(air);
    }

    @Override public void tick() {
        justNamed = false;
        super.tick();
        if (isAdmiral() && isAlive() && level() instanceof ServerLevel world) {
            entityData.set(DRY, !isInWaterOrBubble());
            admiral.tick(this, world);
        }
    }

    public static void observeMeal(ReiPig pig) {
        if (!(pig.level() instanceof ServerLevel world) || !pig.isAlive()) return;
        for (Jellyfish jelly : world.getEntitiesOfClass(Jellyfish.class, pig.getBoundingBox().inflate(8),
                j -> j.isAlive() && j.isAdmiral() && j.distanceToSqr(pig) <= 64 && j.hasLineOfSight(pig))) {
            jelly.observeEating(pig, world);
        }
    }

    private void observeEating(ReiPig pig, ServerLevel world) {
        if (admiral.watchMeal(this, pig, world)) SayoriFeedback.bubble(this, "self_use");
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        justNamed = false;
        ItemStack stack = player.getItemInHand(hand);
        if (!isAdmiral() && !hasMelonHat() && MelonFarm.isSlice(stack)) {
            if (level() instanceof ServerLevel world) {
                stack.consume(1, player);
                entityData.set(HAT, true);
                setPersistenceRequired();
                playSound(SoundEvents.GENERIC_EAT, .7f, 1.3f);
                world.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(1), getZ(), 5, .22, .16, .22, .02);
            }
        } else if (isAdmiral() && stack.is(MelonContent.SODA.get())) {
            if (level() instanceof ServerLevel world && getHealth() < getMaxHealth() && admiral.drink(world.getGameTime())) {
                if (!player.hasInfiniteMaterials()) player.setItemInHand(hand,
                    ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
                heal(8);
                playSound(SoundEvents.GENERIC_DRINK, .8f, 1.15f);
                world.sendParticles(ParticleTypes.HEART, getX(), getY(1), getZ(), 3, .2, .1, .2, .02);
            }
        } else if (isAdmiral() && stack.is(Items.EMERALD)) {
            if (player instanceof ServerPlayer sp && !sp.isFakePlayer() && !sp.isSpectator()) admiral.gift(this, sp, stack);
        } else return super.mobInteract(player, hand);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected ParticleOptions getInkParticle() {
        return ParticleTypes.BUBBLE;
    }

    @Override
    public void travel(Vec3 input) {
        // Squid.aiStep overwrites velocity after travel, so steer just before the actual move.
        if (!level().isClientSide && isAlive() && !isNoAi() && isInWaterOrBubble()) {
            Vec3 wanted = isAdmiral() ? admiral.steer(this, getDeltaMovement()) : getDeltaMovement();
            setDeltaMovement(steerInWater(wanted));
        } else {
            bankTurnTicks = 0;
            if (!level().isClientSide && isAlive() && isAdmiral() && !isInWaterOrBubble()) {
                resetFallDistance();
                setDeltaMovement(isNoAi() ? Vec3.ZERO : admiral.hover(this));
            }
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
