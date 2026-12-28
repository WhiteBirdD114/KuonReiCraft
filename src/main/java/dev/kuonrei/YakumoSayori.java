package dev.kuonrei;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

public final class YakumoSayori extends TamableAnimal implements FlyingAnimal {
    public enum State { PATROL, REST, PET, NAP, WRITING, GUARD, DANCE, SCARED }
    private static final State[] STATES = State.values();
    private static final EntityDataAccessor<Byte> STATE =
        SynchedEntityData.defineId(YakumoSayori.class, EntityDataSerializers.BYTE);

    private int writingTicks, paperCooldown;
    private ItemStack pendingBook = ItemStack.EMPTY;
    private int petUntil, guardUntil, restUntil, scaredUntil, nextMove, nextScan;
    private Vec3 threat;
    private BlockPos plush;
    private boolean music, following, seekingCover;
    private Player lure;
    private int nextLureScan, nextPlushHeart;

    public YakumoSayori(EntityType<? extends YakumoSayori> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 25, true);
        setPathfindingMalus(PathType.WATER, -1);
        setPathfindingMalus(PathType.DANGER_FIRE, -1);
        setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ARMOR, 2)
            .add(Attributes.MOVEMENT_SPEED, .24).add(Attributes.FLYING_SPEED, .27)
            .add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, (byte)0);
    }

    public State poseState() { return STATES[entityData.get(STATE)]; }
    public boolean isFollowingOwner() { return following; }
    public boolean busyWriting() { return writingTicks > 0 || (level().isClientSide && poseState() == State.WRITING); }

    private void pose(State state) {
        if (poseState() != state) {
            entityData.set(STATE, (byte)state.ordinal());
            nextMove = 0;
        }
        boolean sit = state == State.WRITING || state == State.REST || state == State.NAP
            || (state == State.PET && isOrderedToSit());
        if (isInSittingPose() != sit) setInSittingPose(sit);
        if (state != State.PATROL && state != State.SCARED) navigation.stop();
    }

    public void guardPose() {
        if (level().isClientSide || busyWriting() || isPassenger()) return;
        guardUntil = tickCount + 24;
        pose(State.GUARD);
    }

    public void restBriefly() {
        if (level().isClientSide || busyWriting()) return;
        restUntil = tickCount + 60;
        if (tickCount >= guardUntil && tickCount >= scaredUntil) pose(State.REST);
    }

    @Override public boolean isFood(ItemStack stack) { return false; }
    @Override public boolean canFallInLove() { return false; }
    @Override public boolean canMate(Animal other) { return false; }
    @Override public YakumoSayori getBreedOffspring(ServerLevel world, AgeableMob mate) { return null; }
    @Override public boolean canAttack(LivingEntity target) { return false; }
    @Override public boolean isFlying() { return !onGround() && !isPassenger(); }
    @Override protected boolean canFlyToOwner() { return true; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override protected PathNavigation createNavigation(Level level) {
        var nav = new FlyingPathNavigation(this, level);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override public void travel(Vec3 input) {
        if (isPassenger()) return;
        if (isControlledByLocalInstance()) {
            boolean moving = poseState() == State.PATROL || poseState() == State.SCARED;
            if (moving) moveRelative(getSpeed(), input);
            if (isInWaterOrBubble() || isInLava()) setDeltaMovement(getDeltaMovement().add(0, .06, 0));
            else if (isInSittingPose()) setDeltaMovement(getDeltaMovement().add(0, -.06, 0));
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(moving ? .76 : .52));
            fallDistance = 0;
        }
        calculateEntityAnimation(true);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (!super.hurt(source, amount)) return false;
        if (!level().isClientSide && isAlive()) {
            threat = source.getEntity() != null ? source.getEntity().position() : source.getSourcePosition();
            scaredUntil = tickCount + 80;
            guardUntil = petUntil = restUntil = nextMove = 0;
            navigation.stop();
            if (!busyWriting() && !isPassenger()) pose(State.SCARED);
        }
        return true;
    }

    // One movement arbiter: following, fleeing and wandering never compete for the same path.
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (busyWriting()) { pose(State.WRITING); return; }
        if (isPassenger()) { pose(State.REST); return; }
        if (tickCount < scaredUntil) {
            pose(State.SCARED);
            if (tickCount >= nextMove) {
                nextMove = tickCount + 12;
                flyNear(blockPosition(), 8, false, 1.12, threat);
            }
            return;
        }
        if (tickCount < guardUntil) { pose(State.GUARD); return; }
        if (tickCount < petUntil) { pose(State.PET); return; }
        if (isOrderedToSit() || tickCount < restUntil) { pose(State.REST); return; }

        LivingEntity owner = getOwner();
        boolean follow = owner != null && owner.isAlive() && !unableToMoveToOwner()
            && distanceToSqr(owner) > (following ? 9 : 36);
        if (follow != following) {
            following = follow;
            navigation.stop();
            nextMove = 0;
        }
        if (follow) {
            pose(State.PATROL);
            getLookControl().setLookAt(owner, 30, 30);
            if (tickCount >= nextMove) {
                nextMove = tickCount + 10;
                // Vanilla checks WALKABLE terrain and collision against the entity's bounding box.
                if (shouldTryTeleportToOwner()) tryToTeleportToOwner();
                if (distanceToSqr(owner) > 9) approach(owner, 1.03);
            }
            return;
        }
        Player previous = lure;
        if (isTame()) lure = null;
        else if (tickCount >= nextLureScan) {
            nextLureScan = tickCount + 10;
            lure = level().getNearestPlayer(getX(), getY(), getZ(), 10,
                e -> e instanceof Player p && interestedIn(p));
        } else if (lure != null && !interestedIn(lure)) lure = null;
        if (previous != lure) {
            navigation.stop();
            nextMove = 0;
        }
        if (lure != null) {
            pose(State.PATROL);
            getLookControl().setLookAt(lure, 30, 30);
            if (distanceToSqr(lure) < 4) navigation.stop();
            else if (tickCount >= nextMove) {
                nextMove = tickCount + 10;
                approach(lure, .87);
            }
            return;
        }
        if (tickCount >= nextScan) {
            nextScan = tickCount + 20;
            scanNearby((ServerLevel)level());
            if (tickCount < restUntil) return;
        }
        boolean exposed = level().isRainingAt(blockPosition());
        if (seekingCover != exposed) {
            seekingCover = exposed;
            navigation.stop();
            nextMove = 0;
        }
        if (exposed) {
            pose(State.PATROL);
            if (tickCount >= nextMove) {
                nextMove = tickCount + 30;
                flyNear(blockPosition(), 9, true, .95, null);
            }
        } else if (music) pose(State.DANCE);
        else if (level().isNight()) pose(State.NAP);
        else if (level().isRaining() && !level().canSeeSky(blockPosition())) pose(State.REST);
        else {
            pose(State.PATROL);
            if (tickCount < nextMove || navigation.isInProgress()) return;
            nextMove = tickCount + 24 + random.nextInt(24);
            var pig = level().getEntitiesOfClass(ReiPig.class, getBoundingBox().inflate(9), ReiPig::isAlive)
                .stream().min(Comparator.comparingDouble(p -> distanceToSqr(p))).orElse(null);
            BlockPos center = plush != null ? plush : pig == null ? null : pig.blockPosition();
            if (center == null || !flyNear(center, 2, false, .67, null))
                flyNear(blockPosition(), isTame() ? 4 : 7, false, .68, null);
        }
    }

    private boolean interestedIn(Player player) {
        return player.level() == level() && player.isAlive() && !player.isSpectator()
            && distanceToSqr(player) <= 100 && player.isHolding(SayoriContent.JUNIOR.get());
    }

    private void approach(LivingEntity target, double speed) {
        if (!navigation.moveTo(target.getX(), target.getY() + 1, target.getZ(), speed))
            navigation.moveTo(target, speed);
    }

    // Only inspect block entities in already loaded chunks; never load chunks for a patrol.
    private void scanNearby(ServerLevel world) {
        music = false;
        plush = null;
        double best = 81;
        int x = getBlockX(), z = getBlockZ();
        for (int cx = (x - 9) >> 4; cx <= (x + 9) >> 4; cx++) {
            for (int cz = (z - 9) >> 4; cz <= (z + 9) >> 4; cz++) {
                var chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values()) {
                    if (be.isRemoved()) continue;
                    double d = be.getBlockPos().distToCenterSqr(position());
                    if (d < best && be instanceof ReiPlushBlock.PlushEntity) {
                        best = d;
                        plush = be.getBlockPos();
                    } else if (d <= 64 && be instanceof JukeboxBlockEntity jukebox
                            && jukebox.getSongPlayer().isPlaying()) music = true;
                }
            }
        }
        if (plush != null && best <= 9 && !music && !world.isNight() && tickCount >= nextPlushHeart) {
            nextPlushHeart = tickCount + 300;
            restBriefly();
            world.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() + .1,
                getZ(), 2, .14, .08, .14, 0);
        }
    }

    private boolean flyNear(BlockPos center, int radius, boolean shelter, double speed, Vec3 away) {
        for (int n = 0; n < (shelter ? 32 : 12); n++) {
            BlockPos column = center.offset(random.nextIntBetweenInclusive(-radius, radius), 0,
                random.nextIntBetweenInclusive(-radius, radius));
            if (!level().hasChunkAt(column)) continue;
            if (away != null && column.distToCenterSqr(away) <= distanceToSqr(away) + 4) continue;
            for (int dy = 2; dy >= -6; dy--) {
                BlockPos floor = column.offset(0, dy, 0);
                if (!level().getBlockState(floor).isFaceSturdy(level(), floor, Direction.UP)) continue;
                BlockPos dest = floor.above(2);
                if (!level().isEmptyBlock(dest.below()) || !level().isEmptyBlock(dest)) continue;
                if (shelter && level().canSeeSky(dest)) continue;
                if (navigation.moveTo(dest.getX() + .5, dest.getY(), dest.getZ() + .5, speed)) return true;
                break;
            }
        }
        return false;
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (KuonReiMod.reserveCarryGesture(player)) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        if (stack.isEmpty()) {
            if (hand != InteractionHand.MAIN_HAND || player.getOffhandItem().is(ReiMeter.ITEM.get()))
                return InteractionResult.PASS;
            if (level() instanceof ServerLevel world) {
                if (player.isShiftKeyDown() && isOwnedBy(player)) {
                    setOrderedToSit(!isOrderedToSit());
                    petUntil = restUntil = 0;
                    if (!busyWriting()) pose(isOrderedToSit() ? State.REST : State.PATROL);
                } else {
                    world.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() + .1,
                        getZ(), 3, .18, .1, .18, 0);
                    petUntil = tickCount + 28;
                    if (!busyWriting() && tickCount >= scaredUntil) pose(State.PET);
                }
            }
        } else if (stack.is(Items.COOKIE)) {
            if (isTame() && getHealth() >= getMaxHealth()) return InteractionResult.PASS;
            if (!client) {
                stack.consume(1, player);
                if (isTame()) heal(4);
                else if (random.nextInt(5) == 0 && !EventHooks.onAnimalTame(this, player)) {
                    tame(player);
                    lure = null;
                    navigation.stop();
                    nextMove = 0;
                    give(player, new ItemStack(SayoriContent.JUNIOR.get()));
                    level().broadcastEntityEvent(this, (byte)7);
                } else level().broadcastEntityEvent(this, (byte)6);
            }
        } else if (stack.is(Items.HONEY_BOTTLE) && getHealth() < getMaxHealth()) {
            if (!client) {
                heal(8);
                if (!player.hasInfiniteMaterials()) {
                    stack.shrink(1);
                    ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                    if (stack.isEmpty()) player.setItemInHand(hand, bottle);
                    else give(player, bottle);
                }
            }
        } else if (stack.is(Items.PAPER)) {
            if (busyWriting() || paperCooldown > 0) return InteractionResult.FAIL;
            if (!client) {
                stack.consume(1, player);
                paperCooldown = 600;
                if (random.nextFloat() < .3f) give(player, new ItemStack(SayoriContent.MANUSCRIPT.get()));
                restBriefly();
            }
        } else if (stack.is(Items.WRITABLE_BOOK)) {
            var pages = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
            if (!isOwnedBy(player) || busyWriting() || pages == null || !pages.pages().isEmpty()
                    || stack.has(DataComponents.WRITTEN_BOOK_CONTENT)) return InteractionResult.FAIL;
            if (!client) {
                pendingBook = stack.split(1);
                writingTicks = 200;
                pose(State.WRITING);
            }
        } else return super.mobInteract(player, hand);
        return InteractionResult.sidedSuccess(client);
    }

    private static void give(Player player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        if (isPassenger()) navigation.stop();
        if (paperCooldown > 0) paperCooldown--;
        if (writingTicks > 0 && --writingTicks == 0) {
            pendingBook = ItemStack.EMPTY;
            ItemStack result = SayoriBook.create();
            if (getOwner() instanceof Player player && player.isAlive()) give(player, result);
            else spawnAtLocation(result);
            pose(isOrderedToSit() || isPassenger() ? State.REST : State.PATROL);
        }
    }

    @Override protected void dropAllDeathLoot(ServerLevel world, DamageSource source) {
        if (!pendingBook.isEmpty()) {
            spawnAtLocation(pendingBook);
            pendingBook = ItemStack.EMPTY;
            writingTicks = 0;
        }
        super.dropAllDeathLoot(world, source);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag); // TamableAnimal stores the owner's Sitting command separately.
        tag.putInt("PaperCooldown", paperCooldown);
        tag.putInt("WritingTicks", writingTicks);
        if (!pendingBook.isEmpty()) tag.put("PendingBook", pendingBook.saveOptional(registryAccess()));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        paperCooldown = Math.clamp(tag.getInt("PaperCooldown"), 0, 600);
        pendingBook = ItemStack.parseOptional(registryAccess(), tag.getCompound("PendingBook"));
        writingTicks = pendingBook.is(Items.WRITABLE_BOOK) ? Math.clamp(tag.getInt("WritingTicks"), 1, 200) : 0;
        if (writingTicks == 0) pendingBook = ItemStack.EMPTY;
        pose(busyWriting() ? State.WRITING : isOrderedToSit() ? State.REST : State.PATROL);
    }
}
