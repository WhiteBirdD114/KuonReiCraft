package dev.kuonrei;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.ModList;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

@Mod(KuonReiMod.ID)
public final class KuonReiMod {
    public static final String ID="kuonreicraft";
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> BABY_BURGER =
        SOUNDS.register("item.burger.baby", SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<SoundEvent, SoundEvent> BURGER_END =
        SOUNDS.register("item.burger.end", SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<SoundEvent, SoundEvent> BURGER_VOICE =
        SOUNDS.register("item.burger.voice", SoundEvent::createVariableRangeEvent);
    static final DeferredHolder<SoundEvent, SoundEvent> PIG_AMBIENT =
        SOUNDS.register("entity.rei_pig.ambient", SoundEvent::createVariableRangeEvent);
    static final DeferredHolder<SoundEvent, SoundEvent> PIG_HURT =
        SOUNDS.register("entity.rei_pig.hurt", SoundEvent::createVariableRangeEvent);
    static final DeferredHolder<SoundEvent, SoundEvent> PIG_DEATH =
        SOUNDS.register("entity.rei_pig.death", SoundEvent::createVariableRangeEvent);
    static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,ID);
    static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(ID);
    static final DeferredBlock<Block> WET_BLOCK=BLOCKS.register("wet_jellyfish_block",()->
        new Block(BlockBehaviour.Properties.of().strength(.6f).sound(SoundType.WET_SPONGE)));
    static final DeferredBlock<DryJellyfishBlock> DRY_BLOCK=BLOCKS.register("dry_jellyfish_block",()->
        new DryJellyfishBlock(BlockBehaviour.Properties.of().strength(.6f).sound(SoundType.SPONGE)));
    static final DeferredItem<BlockItem> WET_BLOCK_ITEM=ITEMS.register("wet_jellyfish_block",()->
        new BlockItem(WET_BLOCK.get(),new Item.Properties()));
    static final DeferredItem<BlockItem> DRY_BLOCK_ITEM=ITEMS.register("dry_jellyfish_block",()->
        new BlockItem(DRY_BLOCK.get(),new Item.Properties()));
    static final DeferredBlock<ReiPlushBlock> REI_PLUSH=BLOCKS.register("rei_plush",()->
        new ReiPlushBlock(BlockBehaviour.Properties.of().strength(.8f).sound(SoundType.WOOL).noOcclusion()));
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ReiPlushBlock.PlushEntity>> PLUSH_ENTITY =
        BLOCK_ENTITIES.register("rei_plush", () -> BlockEntityType.Builder.of(ReiPlushBlock.PlushEntity::new, REI_PLUSH.get()).build(null));
    static final DeferredItem<BlockItem> REI_PLUSH_ITEM=ITEMS.register("rei_plush",()->
        new BlockItem(REI_PLUSH.get(),new Item.Properties()));
    public static final DeferredHolder<EntityType<?>,EntityType<ReiPig>> PIG=TYPES.register("rei_pig",()->
        EntityType.Builder.of(ReiPig::new,MobCategory.CREATURE).sized(1.05f,1.17f).eyeHeight(.68f).build(ID+":rei_pig"));
    static final DeferredItem<DeferredSpawnEggItem> EGG=ITEMS.register("rei_pig_spawn_egg",()->
        new DeferredSpawnEggItem(PIG,0x51a132,0xf1f8e8,new Item.Properties()));
    public static final DeferredHolder<EntityType<?>,EntityType<AwkwardBall>> AWKWARD_PROJECTILE=
        TYPES.register("awkward_ball",()->EntityType.Builder.<AwkwardBall>of(AwkwardBall::new,MobCategory.MISC)
            .sized(.25f,.25f).clientTrackingRange(4).updateInterval(10).build(ID+":awkward_ball"));
    static final DeferredItem<AwkwardBallItem> AWKWARD_BALL=ITEMS.register("awkward_ball",()->
        new AwkwardBallItem(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<BurgerItem> BURGER = ITEMS.register("burger", () ->
        new BurgerItem(new Item.Properties().stacksTo(16).food(new FoodProperties.Builder()
            .nutrition(12).saturationModifier(.75f).build())));
    static final DeferredItem<Item> FRAGMENT=ITEMS.registerSimpleItem("rei_pig_fragment");
    static final DeferredItem<Item> COOKED_REI=ITEMS.registerSimpleItem("cooked_rei_pork",new Item.Properties()
        .food(new FoodProperties.Builder().nutrition(8).saturationModifier(.8f).build()));
    static final DeferredItem<Item> SOUP=bowl("pao_pig_soup",12,.8f,
        new MobEffectInstance(MobEffects.REGENERATION,100));
    public static final DeferredHolder<EntityType<?>,EntityType<Jellyfish>> JELLY=TYPES.register("jellyfish",()->
        EntityType.Builder.of(Jellyfish::new,MobCategory.WATER_CREATURE).sized(.58f,.8f).eyeHeight(.60f).build(ID+":jellyfish"));
    static final DeferredItem<DeferredSpawnEggItem> JELLY_EGG=ITEMS.register("jellyfish_spawn_egg",()->
        new DeferredSpawnEggItem(JELLY,0x88dcde,0xa78ddb,new Item.Properties()));
    static final DeferredItem<Item> WET=ITEMS.registerSimpleItem("wet_jellyfish");
    static final DeferredItem<Item> DRIED=ITEMS.registerSimpleItem("dried_jellyfish_head",new Item.Properties()
        .food(new FoodProperties.Builder().nutrition(5).saturationModifier(.6f).build()));
    private static DeferredItem<Item> bowl(String name,int nutrition,float saturation,MobEffectInstance... effects) {
        FoodProperties.Builder food=new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation);
        for (MobEffectInstance effect : effects) food.effect(() -> new MobEffectInstance(effect),1f);
        // Player.eat already returns one bowl, putting it in inventory (or dropping it) if food remains.
        return ITEMS.registerSimpleItem(name,new Item.Properties().stacksTo(8).food(food.usingConvertsTo(Items.BOWL).build()));
    }
    static final DeferredItem<Item> SALAD=bowl("jellyfish_salad",9,.6f);
    static final DeferredItem<Item> MUSHROOM_SOUP=bowl("jellyfish_mushroom_soup",10,.7f,
        new MobEffectInstance(MobEffects.WATER_BREATHING,300));
    static final DeferredItem<Item> STIR_FRY=bowl("stir_fried_jellyfish",10,.8f,
        new MobEffectInstance(MobEffects.MOVEMENT_SPEED,300));
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    static final DeferredHolder<CreativeModeTab,CreativeModeTab> MAIN_TAB = TABS.register("main", () ->
        CreativeModeTab.builder().title(Component.translatable("itemGroup.kuonreicraft.main"))
            .icon(() -> FRAGMENT.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                ITEMS.getEntries().stream().filter(item -> !MelonFarm.hidden(item.get()))
                    .forEach(item -> output.accept(item.get()));
                output.accept(SayoriBook.create());
                output.accept(SurvivalGuide.create());
            })
            .build());

    // Registry aliases are for existing worlds, not duplicate item registrations.
    private static void aliasLegacyIds(DeferredRegister<?> registry, String... paths) {
        for (String path : paths) {
            registry.addAlias(ResourceLocation.fromNamespaceAndPath("kuonrei",path),
                              ResourceLocation.fromNamespaceAndPath(ID,path));
        }
    }
    static boolean reserveCarryGesture(net.minecraft.world.entity.player.Player player) {
        return player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && player.getOffhandItem().isEmpty() && ModList.get().isLoaded("carryon");
    }
    static final DeferredHolder<SoundEvent, SoundEvent> COLD = SOUNDS.register("entity.rei_pig.cold",SoundEvent::createVariableRangeEvent);
    static final DeferredHolder<SoundEvent, SoundEvent> SCARED = SOUNDS.register("entity.rei_pig.scared",SoundEvent::createVariableRangeEvent);
    static final DeferredHolder<SoundEvent, SoundEvent> EMBARRASSED = SOUNDS.register("entity.rei_pig.awkward",SoundEvent::createVariableRangeEvent);
    public KuonReiMod(IEventBus bus, net.neoforged.fml.ModContainer container){
        ReiBalance.register(container);
        MelonFarm.register(bus);
        MelonContent.register(bus);
        HajiMelon.register(bus);
        SayoriFeedback.register(bus);
        BeanContent.register(bus);
        SayoriContent.register(bus);
        ReiStockings.register(bus);
        ReiMeter.register(bus);
        PlushContent.register(bus);
        ReiProgress.register(bus);
        aliasLegacyIds(BLOCKS, "rei_plush");
        aliasLegacyIds(BLOCK_ENTITIES, "rei_plush");
        aliasLegacyIds(TYPES, "rei_pig", "jellyfish", "awkward_ball");
        aliasLegacyIds(ITEMS, "rei_plush", "rei_pig_spawn_egg", "awkward_ball", "rei_pig_fragment",
            "cooked_rei_pork", "pao_pig_soup", "jellyfish_spawn_egg", "wet_jellyfish", "dried_jellyfish_head");
        ReiPigSpawns.SERIALIZERS.register(bus);
        NeoForge.EVENT_BUS.addListener(ReiPigSupplement::afterLevelTick);
        NeoForge.EVENT_BUS.addListener(BurgerItem::trackHands);
        NeoForge.EVENT_BUS.addListener(BurgerItem::logout);
        SOUNDS.register(bus);
        TABS.register(bus);
        TYPES.register(bus); BLOCKS.register(bus); BLOCK_ENTITIES.register(bus); ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->e.put(PIG.get(),Pig.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e)->e.register(PIG.get(),
            SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,world,reason,pos,random)->ReiPig.canSpawnAt(world,pos,reason),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((EntityAttributeCreationEvent e)->e.put(JELLY.get(),Jellyfish.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e)->e.register(JELLY.get(),
            SpawnPlacementTypes.IN_WATER, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,world,reason,pos,random)->world.getLevel().dimension()==Level.OVERWORLD
                && WaterAnimal.checkSurfaceWaterAnimalSpawnRules(type,world,reason,pos,random),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey().location().toString().equals("minecraft:building_blocks")) {
                e.accept(DRY_BLOCK_ITEM.get()); e.accept(WET_BLOCK_ITEM.get());
            }
            if(e.getTabKey().location().toString().equals("minecraft:combat"))e.accept(AWKWARD_BALL.get());
            if(e.getTabKey().location().toString().equals("minecraft:combat"))e.accept(ReiStockings.ITEM.get());
            if(e.getTabKey().location().toString().equals("minecraft:ingredients"))e.accept(FRAGMENT.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks"))e.accept(COOKED_REI.get());
            if(e.getTabKey().location().toString().equals("minecraft:functional_blocks"))e.accept(REI_PLUSH_ITEM.get());
            if(e.getTabKey().location().toString().equals("minecraft:spawn_eggs"))e.accept(JELLY_EGG.get());
            if(e.getTabKey().location().toString().equals("minecraft:ingredients"))e.accept(WET.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks"))e.accept(DRIED.get());
            if(e.getTabKey().location().toString().equals("minecraft:spawn_eggs"))e.accept(EGG.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks")) {
                e.accept(BURGER.get()); e.accept(SOUP.get()); e.accept(SALAD.get()); e.accept(MUSHROOM_SOUP.get()); e.accept(STIR_FRY.get());
            }
        });
    }
}
