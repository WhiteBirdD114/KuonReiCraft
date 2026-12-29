package dev.kuonrei;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Low-frequency fallback for established worlds whose passive mob cap stays full. */
final class ReiPigSupplement {
    private static final int MIN_DISTANCE = 32, MAX_DISTANCE = 80;
    private static final int MIN_DISTANCE_SQR = MIN_DISTANCE * MIN_DISTANCE;
    private static final int MAX_DISTANCE_SQR = MAX_DISTANCE * MAX_DISTANCE;
    private static final int PIG_LOADED_LIMIT = 48;
    private static final int SAYORI_LOADED_LIMIT = 4;
    private static final MobSpawnType REASON = MobSpawnType.NATURAL;
    private static final String SUPPLEMENT_PIG = "kuonreicraft:supplement_pig";

    private ReiPigSupplement() {}

    static void afterLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.players().isEmpty()) return;
        long now = level.getGameTime();
        if (now % 20 != 0 || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.getServer().isSpawningAnimals()) return;
        var dim = level.dimension();
        if (dim != Level.OVERWORLD && dim != Level.NETHER && dim != Level.END) return;

        if (ReiBalance.pigSupplement()) {
            // Source is saved with the entity and is never inherited by offspring. Unknown
            // legacy spawns and breeding stock still count locally, not against this budget.
            // Even two dozen originally supplemented pigs won't by themselves fill it.
            supplement(level, KuonReiMod.PIG.get(), now / 20, 60, 10, 12, 2, PIG_LOADED_LIMIT,
                pig -> pig.getPersistentData().getBoolean(SUPPLEMENT_PIG), false);
        }
        if (dim == Level.OVERWORLD && ReiBalance.sayoriSupplement()) {
            supplement(level, SayoriContent.SAYORI.get(), now / 20, 180, 20, 8, 1, SAYORI_LOADED_LIMIT,
                sayori -> true, true);
        }
    }

    private static <T extends Mob> void supplement(ServerLevel level, EntityType<T> type, long seconds,
            int period, int odds, int columns, int localLimit, int loadedLimit, Predicate<T> budgeted, boolean sayori) {
        List<T> local = null;
        boolean checkedBudget = false;
        for (ServerPlayer player : level.players()) {
            if (Math.floorMod(seconds + player.getId(), period) != 0 || !eligible(player)
                    || level.getRandom().nextInt(odds) != 0) continue;
            if (local == null) local = new ArrayList<>(localLimit);
            if (crowded(level, type, local, localLimit, player.getX(), player.getY(), player.getZ())) continue;
            if (!checkedBudget) {
                // Only pay for the dimension scan on a winning roll in an uncrowded area.
                List<T> counted = new ArrayList<>(loadedLimit);
                level.getEntities(type, mob -> mob.isAlive() && budgeted.test(mob), counted, loadedLimit);
                if (counted.size() >= loadedLimit) return;
                checkedBudget = true;
            }
            if (trySpawn(level, player, type, local, localLimit, columns, sayori)) return;
        }
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isFakePlayer();
    }

    private static <T extends Mob> boolean crowded(ServerLevel level, EntityType<T> type, List<T> found,
            int limit, double x, double y, double z) {
        found.clear();
        var box = new AABB(x - MAX_DISTANCE, y - MAX_DISTANCE, z - MAX_DISTANCE,
            x + MAX_DISTANCE, y + MAX_DISTANCE, z + MAX_DISTANCE);
        level.getEntities(type, box, mob -> mob.isAlive() && mob.distanceToSqr(x, y, z) <= MAX_DISTANCE_SQR,
            found, limit);
        return found.size() >= limit;
    }

    private static <T extends Mob> boolean trySpawn(ServerLevel level, ServerPlayer player, EntityType<T> type,
            List<T> local, int limit, int columns, boolean sayori) {
        var random = level.getRandom();
        for (int attempt = 0; attempt < columns; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(MIN_DISTANCE_SQR + random.nextDouble() * (MAX_DISTANCE_SQR - MIN_DISTANCE_SQR));
            int x = Mth.floor(player.getX() + radius * Math.cos(angle));
            int z = Mth.floor(player.getZ() + radius * Math.sin(angle));
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null || !level.isNaturalSpawningAllowed(chunk.getPos()) || !loadedBuffer(level, x, z)) continue;
            if (level.dimension() != Level.NETHER) {
                int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
                if (place(level, player, type, local, limit, new BlockPos(x, y, z), sayori)) return true;
            } else {
                // The heightmap would choose the bedrock ceiling; check nearby floors instead.
                int anchor = player.getBlockY();
                for (int i = 0; i <= 32; i++) {
                    int y = anchor + ((i & 1) == 0 ? i / 2 : -(i + 1) / 2);
                    if (y <= level.getMinBuildHeight() || y >= level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 1) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    if (chunk.getBlockState(pos).isAir() && !chunk.getBlockState(pos.below()).isAir()
                            && place(level, player, type, local, limit, pos, sayori)) return true;
                }
            }
        }
        return false;
    }

    private static boolean loadedBuffer(ServerLevel level, int x, int z) {
        // Non-loading lookups for the blocks used by biome sampling, light and collisions.
        for (int cx = (x - 4) >> 4; cx <= (x + 4) >> 4; cx++) {
            for (int cz = (z - 4) >> 4; cz <= (z + 4) >> 4; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) return false;
            }
        }
        return true;
    }

    private static <T extends Mob> boolean place(ServerLevel level, ServerPlayer player, EntityType<T> type,
            List<T> local, int limit, BlockPos pos, boolean sayori) {
        double x = pos.getX() + .5, y = pos.getY(), z = pos.getZ() + .5;
        double distance = player.distanceToSqr(x, y, z);
        if (distance < MIN_DISTANCE_SQR || distance > MAX_DISTANCE_SQR
                || !level.isInWorldBounds(pos.below()) || level.isOutsideBuildHeight(pos.above())
                || !level.isPositionEntityTicking(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || level.getLevelData().getSpawnPos().distToCenterSqr(x, y, z) <= 24 * 24
                || !type.isEnabled(level.enabledFeatures())) return false;
        for (ServerPlayer other : level.players()) {
            if (eligible(other) && other.distanceToSqr(x, y, z) < MIN_DISTANCE_SQR) return false;
        }

        var biome = level.getBiome(pos);
        if (sayori && !SayoriContent.habitat(biome)) return false;
        var settings = biome.value().getMobSettings();
        var entries = settings.getMobs(MobCategory.CREATURE);
        // This path bypasses the vanilla passive-mob budget, not biome lists or
        // custom biome density rules. Defer to vanilla if a data pack defines a cost.
        if (settings.getMobSpawnCost(type) != null || entries.unwrap().stream()
                .noneMatch(entry -> entry.type == type && entry.getWeight().asInt() > 0)) return false;
        var effective = EventHooks.getPotentialSpawns(level, MobCategory.CREATURE, pos, entries);
        if (effective.unwrap().stream().noneMatch(entry -> entry.type == type && entry.getWeight().asInt() > 0)) return false;

        var state = level.getBlockState(pos);
        var bounds = type.getSpawnAABB(x, y, z);
        if (!level.getWorldBorder().isWithinBounds(bounds)
                || !NaturalSpawner.isValidEmptySpawnBlock(level, pos, state, state.getFluidState(), type)
                || !SpawnPlacements.isSpawnPositionOk(type, level, pos)
                || !SpawnPlacements.checkSpawnRules(type, level, REASON, pos, level.getRandom())
                || !level.noCollision(bounds) || crowded(level, type, local, limit, x, y, z)) return false;
        T mob = type.create(level);
        if (mob == null) return false;
        mob.moveTo(x, y, z, level.getRandom().nextFloat() * 360f, 0f);
        if (!EventHooks.checkSpawnPosition(mob, level, REASON)) return false;
        if (!sayori) mob.getPersistentData().putBoolean(SUPPLEMENT_PIG, true);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), REASON, null);
        return !mob.isSpawnCancelled() && level.addFreshEntity(mob);
    }
}
