package dev.kuonrei;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.*;

public final class HajiMelon extends HorizontalDirectionalBlock {
    private static final MapCodec<HajiMelon> CODEC=simpleCodec(HajiMelon::new);
    public static final DeferredBlock<HajiMelon> BLOCK=KuonReiMod.BLOCKS.register("haji_melon",
        ()->new HajiMelon(BlockBehaviour.Properties.ofFullCopy(Blocks.MELON)));
    public static final DeferredItem<BlockItem> FRUIT=KuonReiMod.ITEMS.register("haji_melon",
        ()->new BlockItem(BLOCK.get(),new Item.Properties()));
    private static final DeferredRegister<ArmorMaterial> MATERIALS=DeferredRegister.create(Registries.ARMOR_MATERIAL,KuonReiMod.ID);
    private static final TagKey<Item> SLICES=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"muskmelon_slices"));
    private static final DeferredHolder<ArmorMaterial,ArmorMaterial> RIND=MATERIALS.register("haji_hood",id->
        new ArmorMaterial(Map.of(ArmorItem.Type.HELMET,1),8,SoundEvents.ARMOR_EQUIP_LEATHER,
            ()->Ingredient.of(SLICES),List.of(new ArmorMaterial.Layer(id)),0,0));
    public static final DeferredItem<ArmorItem> HOOD=KuonReiMod.ITEMS.register("haji_hood",
        ()->new ArmorItem(RIND,ArmorItem.Type.HELMET,new Item.Properties().durability(110)));
    static void register(IEventBus bus){
        MATERIALS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,HajiMelon::catalyse);
    }
    private HajiMelon(Properties p){super(p);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));}
    @Override protected MapCodec<HajiMelon> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.rotate(m.getRotation(s.getValue(FACING)));}
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random){
        if(random.nextInt(5)!=0)return;
        Direction face=state.getValue(FACING);
        level.addParticle(ParticleTypes.FALLING_WATER,pos.getX()+.5+face.getStepX()*.55,pos.getY()+.73,
            pos.getZ()+.5+face.getStepZ()*.55,0,0,0);
    }
    @Override public void playerDestroy(Level level,Player player,BlockPos pos,BlockState state,BlockEntity be,ItemStack tool){
        super.playerDestroy(level,player,pos,state,be,tool);
        if (!level.isClientSide && level.random.nextInt(8)==0)
            level.playSound(null,pos,KuonReiMod.PIG_HURT.get(),SoundSource.NEUTRAL,.55f,1f);
    }
    public static boolean tryNatural(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos))return false;
        BlockState state=level.getBlockState(pos);
        return state.is(MelonFarm.MUSKMELON.get()) && state.getValue(MelonFarm.WILD)
            && convert(level,pos,Direction.Plane.HORIZONTAL.getRandomDirection(level.random));
    }
    private static boolean convert(ServerLevel level,BlockPos pos,Direction face){
        if(!level.setBlockAndUpdate(pos,BLOCK.get().defaultBlockState().setValue(FACING,face)))return false;
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,12,.3,.22,.3,0);
        level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.7f,1f);
        return true;
    }
    private static void catalyse(PlayerInteractEvent.RightClickBlock event){
        ItemStack stack=event.getItemStack();
        if(!stack.is(KuonReiMod.AWKWARD_BALL.get()) || event.getUseBlock()==TriState.FALSE || event.getUseItem()==TriState.FALSE)return;
        Player p=event.getEntity();Level level=p.level();BlockPos pos=event.getPos();
        BlockState state=level.getBlockState(pos);
        if(!MelonFarm.isMelon(state) || state.hasBlockEntity() || p.isSpectator() || !p.mayBuild()
            || !level.mayInteract(p,pos) || !level.getWorldBorder().isWithinBounds(pos))return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if(!(level instanceof ServerLevel server) || !(p instanceof ServerPlayer sp) || sp.isFakePlayer()
            || p.getCooldowns().isOnCooldown(stack.getItem()))return;
        if(server.random.nextInt(4)==0){
            if(!convert(server,pos,p.getDirection().getOpposite()))return;
        }else server.sendParticles(ParticleTypes.SPLASH,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,6,.2,.15,.2,.01);
        p.getCooldowns().addCooldown(stack.getItem(),20);
        stack.consume(1,p);
    }
}
