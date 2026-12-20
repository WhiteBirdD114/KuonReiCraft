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
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                              BlockPos neighbor, boolean moved) {
        super.neighborChanged(state, level, pos, block, neighbor, moved);
        // Defer to avoid recursively absorbing during adjacent block updates.
        if (!level.isClientSide && level.getFluidState(neighbor).is(FluidTags.WATER)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockState(pos).is(this)) return;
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
                    if (!visited.add(next) || !level.hasChunkAt(next)) continue;
                    if (!drain(level, next)) continue;
                    queue.addLast(next);
                    if (++drained == CAPACITY) break;
                }
            }
        }
        if (drained > 0 && level.getBlockState(pos).is(this)) {
            level.setBlockAndUpdate(pos, KuonReiMod.WET_BLOCK.get().defaultBlockState());
            level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS, 1f, 1f);
        }
    }

    private static boolean drain(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.WATER)) return level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        // Never replace plants, containers or decorative blocks with air.
        if (state.getBlock() instanceof SimpleWaterloggedBlock block
                && state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            if (!state.setValue(BlockStateProperties.WATERLOGGED, false).canSurvive(level, pos)) return false;
            return !block.pickupBlock(null, level, pos, state).isEmpty();
        }
        return false;
    }
}
