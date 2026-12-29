package dev.kuonrei;

import com.mojang.serialization.MapCodec;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A single-use absorption pass per dry block, triggered by placement or incoming water. */
public final class DryJellyfishBlock extends Block {
    public static final MapCodec<DryJellyfishBlock> CODEC = simpleCodec(DryJellyfishBlock::new);
    private static final int REACH = 3;
    private static final int CAPACITY = 24;
    private static final Direction[] DIRECTIONS = Direction.values();

    public DryJellyfishBlock(Properties properties) { super(properties); }
    @Override public MapCodec<DryJellyfishBlock> codec() { return CODEC; }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && !old.is(this) && ReiBalance.dryBlockAbsorption()) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                              BlockPos neighbor, boolean moved) {
        super.neighborChanged(state, level, pos, block, neighbor, moved);
        // Defer to avoid recursively absorbing during adjacent block updates.
        if (level instanceof ServerLevel server && ReiBalance.dryBlockAbsorption()
                && accessible(server, neighbor)
                && server.getFluidState(neighbor).is(FluidTags.WATER)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!ReiBalance.dryBlockAbsorption() || !accessible(level, pos) || !loadedNeighbors(level, pos)
                || !level.getBlockState(pos).is(this)) return;
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos.immutable());
        visited.add(pos.immutable());
        int drained = 0;
        for (int depth = 0; depth < REACH && !queue.isEmpty() && drained < CAPACITY; depth++) {
            for (int n = queue.size(); n > 0 && drained < CAPACITY; n--) {
                BlockPos center = queue.removeFirst();
                for (Direction dir : DIRECTIONS) {
                    BlockPos next = center.relative(dir);
                    if (!visited.add(next) || !accessible(level, next)) continue;
                    if (!drain(level, next)) continue;
                    // Neighbor updates may have removed or replaced the absorber.
                    if (!level.getBlockState(pos).is(this)) return;
                    queue.addLast(next);
                    if (++drained == CAPACITY) break;
                }
            }
        }
        if (drained > 0 && level.setBlockAndUpdate(pos, KuonReiMod.WET_BLOCK.get().defaultBlockState())) {
            level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS, 1f, 1f);
        }
    }

    private static boolean accessible(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
            && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static boolean loadedNeighbors(ServerLevel level, BlockPos pos) {
        // State changes notify adjacent blocks; don't start those updates across an unloaded edge.
        var chunks = level.getChunkSource();
        int x = pos.getX(), z = pos.getZ();
        for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++) {
            for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++) {
                if ((cx != (x >> 4) || cz != (z >> 4)) && chunks.getChunkNow(cx, cz) == null) return false;
            }
        }
        return true;
    }

    private static boolean drain(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.hasBlockEntity() || !state.getFluidState().is(FluidTags.WATER) || !loadedNeighbors(level, pos)) return false;
        if (state.is(Blocks.WATER)) return level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        // Never replace plants, containers or decorative blocks with air.
        if (state.getBlock() instanceof SimpleWaterloggedBlock
                && state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            // Keep the block itself and don't run bucket pickup hooks.
            BlockState dry = state.setValue(BlockStateProperties.WATERLOGGED, false);
            return dry.getFluidState().isEmpty() && dry.canSurvive(level, pos) && level.setBlockAndUpdate(pos, dry);
        }
        return false;
    }
}
