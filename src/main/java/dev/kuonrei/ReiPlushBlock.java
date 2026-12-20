package dev.kuonrei;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ReiPlushBlock extends HorizontalDirectionalBlock implements EntityBlock {
    // Carry On's default settings recognise block entities. No ticking or stored inventory.
    public static final class PlushEntity extends BlockEntity {
        public PlushEntity(BlockPos pos, BlockState state) { super(KuonReiMod.PLUSH_ENTITY.get(),pos,state); }
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlushEntity(pos,state);
    }
    public static final MapCodec<ReiPlushBlock> CODEC=simpleCodec(ReiPlushBlock::new);
    @Override public MapCodec<ReiPlushBlock> codec(){return CODEC;}
    private static final VoxelShape SHAPE=Block.box(2,0,2,14,15,14);
    // Server-thread-only; weak keys do not retain disconnected players.
    private static final Map<Player,Integer> LAST_PET_TICK=new WeakHashMap<>();
    private static final int PET_COOLDOWN_TICKS=20;

    public ReiPlushBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.SOUTH));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
        // useWithoutItem may also be reached as a fallback for an item interaction.
        if (!player.getMainHandItem().isEmpty() || KuonReiMod.reserveCarryGesture(player)) return InteractionResult.PASS;
        if (world instanceof ServerLevel serverWorld) {
            int now=serverWorld.getServer().getTickCount();
            Integer last=LAST_PET_TICK.get(player);
            if (last==null || now-last>=PET_COOLDOWN_TICKS) {
                LAST_PET_TICK.put(player,now);
                serverWorld.sendParticles(ParticleTypes.HEART,pos.getX()+0.5,pos.getY()+0.9,pos.getZ()+0.5,3,0.2,0.1,0.2,0.0);
                serverWorld.playSound(null,pos,SoundEvents.WOOL_HIT,SoundSource.BLOCKS,0.35f,1.2f);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected BlockState rotate(BlockState state,Rotation rotation) {
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state,Mirror mirror) {
        return rotate(state,mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context) {
        return SHAPE;
    }
}
