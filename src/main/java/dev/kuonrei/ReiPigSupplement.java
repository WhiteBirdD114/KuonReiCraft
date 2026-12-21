package dev.kuonrei;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Low-frequency fallback for established worlds whose passive mob cap stays full. */
final class ReiPigSupplement {
    private static final int PERIOD_SECONDS = 60;
    private static final int LOADED_LIMIT = 24;
    private static final int LOCAL_LIMIT = 2;
    private static final int MIN_DISTANCE = 32, MAX_DISTANCE = 80;
    private static final int COLUMNS = 12;
    private static final MobSpawnType REASON = MobSpawnType.NATURAL;

    private ReiPigSupplement() {}

    static void afterLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.players().isEmpty()) return;
        long now = level.getGameTime();
        if (now % 20 != 0 || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.getServer().isSpawningAnimals()) return;
        var dim = level.dimension();
        if (dim != Level.OVERWORLD && dim != Level.NETHER && dim != Level.END) return;

        // Stagger players across the minute. Count only on a successful roll and
        // stop looking at loaded entities as soon as the dimension is full.
        List<ReiPig> pigs = null;
        for (ServerPlayer player : level.players()) {
            if (Math.floorMod(now / 20 + player.getId(), PERIOD_SECONDS) != 0
                    || !player.isAlive() || player.isSpectator() || player.isFakePlayer()) continue;
            if (level.getRandom().nextInt(10) != 0) continue;
            if (pigs == null) {
                pigs = new ArrayList<>(LOADED_LIMIT);
                level.getEntities(KuonReiMod.PIG.get(), ReiPig::isAlive, pigs, LOADED_LIMIT);
            }
            if (pigs.size() >= LOADED_LIMIT) return;
            if (crowded(pigs, player.getX(), player.getY(), player.getZ())) continue;
            trySpawn(level, player, pigs);
        }
    }

    private static boolean crowded(List<ReiPig> pigs, double x, double y, double z) {
        int nearby = 0;
        for (ReiPig pig : pigs) {
            if (pig.distanceToSqr(x, y, z) <= MAX_DISTANCE * MAX_DISTANCE && ++nearby >= LOCAL_LIMIT) return true;
        }
        return false;
    }

    private static void trySpawn(ServerLevel level, ServerPlayer player, List<ReiPig> pigs) {
        var random = level.getRandom();
        for (int attempt = 0; attempt < COLUMNS; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(MIN_DISTANCE * MIN_DISTANCE + random.nextDouble()
                    * (MAX_DISTANCE * MAX_DISTANCE - MIN_DISTANCE * MIN_DISTANCE));
            int x = Mth.floor(player.getX() + radius * Math.cos(angle));
            int z = Mth.floor(player.getZ() + radius * Math.sin(angle));
            // Non-loading lookup. Leave a loaded buffer for biome sampling, light and collisions.
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null || !level.isNaturalSpawningAllowed(chunk.getPos())
                    || !level.hasChunksAt(x - 4, z - 4, x + 4, z + 4)) continue;
            if (level.dimension() != Level.NETHER) {
                int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
                if (place(level, player, pigs, new BlockPos(x, y, z))) return;
            } else {
                // A surface heightmap would choose the bedrock ceiling. Search nearby floors instead.
                int anchor = player.getBlockY();
                for (int i = 0; i <= 32; i++) {
                    int y = anchor + ((i & 1) == 0 ? i / 2 : -(i + 1) / 2);
                    if (y <= level.getMinBuildHeight() || y >= level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 1) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    if (chunk.getBlockState(pos).isAir() && !chunk.getBlockState(pos.below()).isAir()
                            && place(level, player, pigs, pos)) return;
                }
            }
        }
    }

    private static boolean place(ServerLevel level, ServerPlayer player, List<ReiPig> pigs, BlockPos pos) {
        double x = pos.getX() + .5, y = pos.getY(), z = pos.getZ() + .5;
        double distance = player.distanceToSqr(x, y, z);
        if (distance < MIN_DISTANCE * MIN_DISTANCE || distance > MAX_DISTANCE * MAX_DISTANCE
                || level.isOutsideBuildHeight(pos.below()) || level.isOutsideBuildHeight(pos.above())
                || !level.isPositionEntityTicking(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || crowded(pigs, x, y, z)) return false;
        for (ServerPlayer other : level.players()) {
            if (!other.isSpectator() && other.distanceToSqr(x, y, z) < MIN_DISTANCE * MIN_DISTANCE) return false;
        }
        var type = KuonReiMod.PIG.get();
        // Respect disabled/removed biome entries, including weight=0 in a data pack.
        if (level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap()
                .stream().noneMatch(entry -> entry.type == type && entry.getWeight().asInt() > 0)) return false;
        if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)
                || !SpawnPlacements.checkSpawnRules(type, level, REASON, pos, level.getRandom())
                || !level.noCollision(type.getSpawnAABB(x, y, z))) return false;
        ReiPig pig = type.create(level);
        if (pig == null) return false;
        pig.moveTo(x, y, z, level.getRandom().nextFloat() * 360f, 0f);
        if (!EventHooks.checkSpawnPosition(pig, level, REASON)) return false;
        EventHooks.finalizeMobSpawn(pig, level, level.getCurrentDifficultyAt(pos), REASON, null);
        if (pig.isSpawnCancelled() || !level.addFreshEntity(pig)) return false;
        pigs.add(pig);
        return true;
    }
}
