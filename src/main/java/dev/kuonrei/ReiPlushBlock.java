package dev.kuonrei;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.RenderShape;
import static dev.kuonrei.PlushContent.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;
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
    // The low byte keeps the legacy beret flag, low pose bits and dye id + 1.
    // Cosmetic hats are independent of beret ownership; neither hats nor props hold items.
    // Zero (old saves and crafted items) always means the original, fully dressed plush.
    public static final class PlushEntity extends BlockEntity {
        int outfit;
        Component name;
        long lastPet = -100;

        public PlushEntity(BlockPos pos, BlockState state) { super(KuonReiMod.PLUSH_ENTITY.get(),pos,state); }
        boolean bare() { return (outfit & 1) != 0; }
        int pose() { return PlushContent.pose(outfit); }
        int hat() { return PlushContent.hat(outfit); }
        int dye() { return ((outfit & DYE_MASK) >> 3) - 1; }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("Outfit", outfit);
            if (name != null) tag.putString("CustomName", Component.Serializer.toJson(name, registries));
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            outfit = normalize(tag.getInt("Outfit"));
            name = tag.contains("CustomName") ? parseCustomNameSafe(tag.getString("CustomName"), registries) : null;
        }
        @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
            super.collectImplicitComponents(builder);
            if (outfit != 0) builder.set(PlushContent.OUTFIT.get(), outfit);
            if (name != null) builder.set(DataComponents.CUSTOM_NAME, name);
        }
        @Override protected void applyImplicitComponents(DataComponentInput input) {
            super.applyImplicitComponents(input);
            outfit = normalize(input.getOrDefault(PlushContent.OUTFIT.get(), 0));
            name = input.get(DataComponents.CUSTOM_NAME);
        }
        @Override public void removeComponentsFromTag(CompoundTag tag) {
            super.removeComponentsFromTag(tag);
            tag.remove("Outfit");
            tag.remove("CustomName");
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithoutMetadata(registries);
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlushEntity(pos,state);
    }
    public static final MapCodec<ReiPlushBlock> CODEC=simpleCodec(ReiPlushBlock::new);
    @Override public MapCodec<ReiPlushBlock> codec(){return CODEC;}
    private static final VoxelShape SHAPE=Block.box(2,0,2,14,15,14);
    public ReiPlushBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.SOUTH).setValue(POWERED,false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite())
            .setValue(POWERED,context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                               BlockPos source, boolean moving) {
        if (!level.isClientSide && state.getValue(POWERED) != level.hasNeighborSignal(pos))
            level.setBlock(pos, state.cycle(POWERED), UPDATE_CLIENTS);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                           java.util.List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if ((stack.getOrDefault(PlushContent.OUTFIT.get(), 0) & 1) != 0)
            lines.add(Component.translatable("tooltip.kuonreicraft.plush.no_beret").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static int prop(ItemStack stack) {
        if (BurgerItem.isBurger(stack)) return BURGER;
        if (stack.is(Items.MELON_SLICE)) return WATERMELON_SLICE;
        if (stack.is(MelonContent.SODA.get())) return SODA;
        if (MelonFarm.isFruit(stack)) return MUSKMELON;
        if (MelonFarm.isSlice(stack)) return MUSKMELON_SLICE;
        return stack.is(Items.BOOK) || stack.is(Items.WRITABLE_BOOK) || stack.is(Items.WRITTEN_BOOK)
            || stack.is(Items.ENCHANTED_BOOK) ? BOOK : EMPTY;
    }
    private static int cosmeticHat(ItemStack stack) {
        if (stack.is(HajiMelon.FRUIT.get())) return HAJI_HAT;
        if (stack.is(MelonContent.BOX.get())) return JELLYFISH_HAT;
        return ORIGINAL_HAT;
    }
    private static boolean accessory(ItemStack stack) {
        return stack.is(Items.SHEARS) || stack.is(PlushContent.BERET.get()) || stack.getItem() instanceof DyeItem
            || (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME))
            || cosmeticHat(stack) != ORIGINAL_HAT || prop(stack) != EMPTY;
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PlushEntity plush) || !player.mayBuild())
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        boolean shear = stack.is(Items.SHEARS);
        boolean removeBeret = false;
        boolean consume = false;
        int hat = cosmeticHat(stack);
        int next = plush.outfit;
        Component name = plush.name;
        if (shear) {
            if (plush.hat() != ORIGINAL_HAT) next = withHat(next, ORIGINAL_HAT);
            else if (!plush.bare()) {
                next |= 1;
                removeBeret = true;
            }
        } else if (stack.is(PlushContent.BERET.get())) {
            next = withHat(next, ORIGINAL_HAT) & ~1;
            consume = plush.bare();
        } else if (hat != ORIGINAL_HAT) {
            next = withHat(next, hat == plush.hat() ? ORIGINAL_HAT : hat);
        } else if (stack.getItem() instanceof DyeItem dye) {
            next = (next & ~DYE_MASK) | ((dye.getDyeColor().getId() + 1) << 3);
            consume = true;
        } else if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            name = stack.get(DataComponents.CUSTOM_NAME);
            consume = true;
        } else {
            // Props are visual only; neither accept nor produce a real stack.
            int pose = prop(stack);
            if (pose == EMPTY) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            next = withPose(next, pose == plush.pose() ? EMPTY : pose);
        }
        if (!level.isClientSide && (next != plush.outfit || !java.util.Objects.equals(name, plush.name))) {
            plush.outfit = next;
            plush.name = name;
            plush.setChanged();
            level.sendBlockUpdated(pos, state, state, UPDATE_CLIENTS);
            if (removeBeret) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                player.getInventory().placeItemBackInInventory(new ItemStack(PlushContent.BERET.get()));
            } else if (consume) stack.consume(1, player);
            level.playSound(null, pos, removeBeret ? SoundEvents.SHEEP_SHEAR : SoundEvents.WOOL_HIT,
                SoundSource.BLOCKS, .5f, 1.15f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int value) {
        if (id != 1) return super.triggerEvent(state, level, pos, id, value);
        if (level.getBlockEntity(pos) instanceof PlushEntity plush) plush.lastPet = level.getGameTime();
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
        // useWithoutItem may also be reached as a fallback for an item interaction.
        if (!player.getMainHandItem().isEmpty() || KuonReiMod.reserveCarryGesture(player)
                || (player.mayBuild() && accessory(player.getOffhandItem()))) return InteractionResult.PASS;
        if (world instanceof ServerLevel serverWorld) {
            serverWorld.blockEvent(pos,this,1,0);
            serverWorld.sendParticles(ParticleTypes.HEART,pos.getX()+0.5,pos.getY()+0.9,pos.getZ()+0.5,3,0.2,0.1,0.2,0.0);
            serverWorld.playSound(null,pos,SoundEvents.WOOL_HIT,SoundSource.BLOCKS,0.35f,1.2f);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,POWERED);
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
