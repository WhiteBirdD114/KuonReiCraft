package dev.kuonrei;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import static dev.kuonrei.KuonReiMod.*;

public final class MelonFarm {
    private MelonFarm() {}

    public static final BooleanProperty WILD = BooleanProperty.create("wild");

    private static final class FruitBlock extends Block {
        FruitBlock() {
            super(BlockBehaviour.Properties.ofFullCopy(Blocks.MELON));
            // Both StemBlock and BlockItem use this state. Only the wild feature opts in.
            registerDefaultState(defaultBlockState().setValue(WILD, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(WILD);
        }
    }

    static final DeferredBlock<Block> MUSKMELON = BLOCKS.register("muskmelon", FruitBlock::new);
    private static final DeferredBlock<StemBlock> STEM = BLOCKS.register("muskmelon_stem", MelonFarm::stem);
    private static final DeferredBlock<AttachedStemBlock> ATTACHED = BLOCKS.register("attached_muskmelon_stem", () ->
        new AttachedStemBlock(STEM.getKey(), MUSKMELON.getKey(), MelonFarm.SEEDS.getKey(),
            BlockBehaviour.Properties.ofFullCopy(Blocks.ATTACHED_MELON_STEM)));
    private static final DeferredItem<BlockItem> FRUIT = ITEMS.register("muskmelon", () ->
        new BlockItem(MUSKMELON.get(), new Item.Properties()));
    private static final DeferredItem<Item> SLICE = ITEMS.registerSimpleItem("muskmelon_slice", new Item.Properties()
        .food(new FoodProperties.Builder().nutrition(4).saturationModifier(.3f).build()));
    private static final DeferredItem<ItemNameBlockItem> SEEDS = ITEMS.register("muskmelon_seeds", () ->
        new ItemNameBlockItem(STEM.get(), new Item.Properties()));

    private static StemBlock stem() {
        return new StemBlock(MUSKMELON.getKey(), ATTACHED.getKey(), SEEDS.getKey(),
            BlockBehaviour.Properties.ofFullCopy(Blocks.MELON_STEM));
    }

    private static final TagKey<Block> MELONS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(ID, "muskmelons"));
    private static final TagKey<Item> FRUITS = TagKey.create(Registries.ITEM, MELONS.location());
    private static final TagKey<Item> SLICES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ID, "muskmelon_slices"));

    public static boolean isStem(BlockState state) { return state.is(STEM.get()) || state.is(ATTACHED.get()); }
    public static boolean isMelon(BlockState state) { return state.is(MELONS); }
    public static boolean isSlice(ItemStack stack) { return stack.is(SLICES); }
    public static boolean isFruit(ItemStack stack) { return stack.is(FRUITS); }

    // Worldgen conditions run before tags are bound. Check item IDs, not blocks or mod IDs.
    private static boolean completeSet(String fruit) {
        var items = BuiltInRegistries.ITEM;
        return items.containsKey(ResourceLocation.parse(fruit))
            && items.containsKey(ResourceLocation.parse(fruit + "_slice"))
            && items.containsKey(ResourceLocation.parse(fruit + "_seeds"));
    }

    private static boolean externalCrop() {
        return completeSet("fruitsdelight:hamimelon") || completeSet("delightful:cantaloupe");
    }

    public static boolean hidden(Item item) {
        return (item == FRUIT.get() || item == SLICE.get() || item == SEEDS.get()) && externalCrop();
    }

    private record LocalCrop() implements ICondition {
        private static final MapCodec<LocalCrop> CODEC = MapCodec.unit(new LocalCrop());
        @Override public boolean test(IContext context) { return !externalCrop(); }
        @Override public MapCodec<LocalCrop> codec() { return CODEC; }
    }

    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
        DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, ID);

    public static void register(IEventBus bus) {
        CONDITIONS.register("local_muskmelon", () -> LocalCrop.CODEC);
        CONDITIONS.register(bus);
    }
}
