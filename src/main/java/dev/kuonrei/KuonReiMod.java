package dev.kuonrei;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

@Mod(KuonReiMod.ID)
public final class KuonReiMod {
    public static final String ID="kuonrei";
    static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,ID);
    static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(ID);
    static final DeferredBlock<ReiPlushBlock> REI_PLUSH=BLOCKS.register("rei_plush",()->
        new ReiPlushBlock(BlockBehaviour.Properties.of().strength(.8f).sound(SoundType.WOOL).noOcclusion()));
    static final DeferredItem<BlockItem> REI_PLUSH_ITEM=ITEMS.register("rei_plush",()->
        new BlockItem(REI_PLUSH.get(),new Item.Properties()));
    public static final DeferredHolder<EntityType<?>,EntityType<ReiPig>> PIG=TYPES.register("rei_pig",()->
        EntityType.Builder.of(ReiPig::new,MobCategory.CREATURE).sized(1.05f,1.17f).eyeHeight(.68f).build("kuonrei:rei_pig"));
    static final DeferredItem<DeferredSpawnEggItem> EGG=ITEMS.register("rei_pig_spawn_egg",()->
        new DeferredSpawnEggItem(PIG,0x51a132,0xf1f8e8,new Item.Properties()));
    public static final DeferredHolder<EntityType<?>,EntityType<AwkwardBall>> AWKWARD_PROJECTILE=
        TYPES.register("awkward_ball",()->EntityType.Builder.<AwkwardBall>of(AwkwardBall::new,MobCategory.MISC)
            .sized(.25f,.25f).clientTrackingRange(4).updateInterval(10).build("kuonrei:awkward_ball"));
    static final DeferredItem<AwkwardBallItem> AWKWARD_BALL=ITEMS.register("awkward_ball",()->
        new AwkwardBallItem(new Item.Properties().stacksTo(16)));
    static final DeferredItem<Item> FRAGMENT=ITEMS.registerSimpleItem("rei_pig_fragment");
    static final DeferredItem<Item> COOKED_REI=ITEMS.registerSimpleItem("cooked_rei_pork",new Item.Properties()
        .food(new FoodProperties.Builder().nutrition(8).saturationModifier(.8f).build()));
    static final DeferredItem<Item> SOUP=ITEMS.registerSimpleItem("pao_pig_soup",new Item.Properties().stacksTo(1)
        .food(new FoodProperties.Builder().nutrition(10).saturationModifier(.8f).usingConvertsTo(Items.BOWL).build()));
    public static final DeferredHolder<EntityType<?>,EntityType<Jellyfish>> JELLY=TYPES.register("jellyfish",()->
        EntityType.Builder.of(Jellyfish::new,MobCategory.WATER_CREATURE).sized(.58f,.8f).eyeHeight(.60f).build("kuonrei:jellyfish"));
    static final DeferredItem<DeferredSpawnEggItem> JELLY_EGG=ITEMS.register("jellyfish_spawn_egg",()->
        new DeferredSpawnEggItem(JELLY,0x88dcde,0xa78ddb,new Item.Properties()));
    static final DeferredItem<Item> WET=ITEMS.registerSimpleItem("wet_jellyfish");
    static final DeferredItem<Item> DRIED=ITEMS.registerSimpleItem("dried_jellyfish_head",new Item.Properties()
        .food(new FoodProperties.Builder().nutrition(5).saturationModifier(.6f).build()));
    public KuonReiMod(IEventBus bus){
        TYPES.register(bus); BLOCKS.register(bus); ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->e.put(PIG.get(),Pig.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e)->e.register(PIG.get(),
            SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,world,reason,pos,random)->world.getLevel().dimension()==Level.OVERWORLD
                && Animal.checkAnimalSpawnRules(type,world,reason,pos,random),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((EntityAttributeCreationEvent e)->e.put(JELLY.get(),Squid.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e)->e.register(JELLY.get(),
            SpawnPlacementTypes.IN_WATER, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,world,reason,pos,random)->world.getLevel().dimension()==Level.OVERWORLD
                && WaterAnimal.checkSurfaceWaterAnimalSpawnRules(type,world,reason,pos,random),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey().location().toString().equals("minecraft:combat"))e.accept(AWKWARD_BALL.get());
            if(e.getTabKey().location().toString().equals("minecraft:ingredients"))e.accept(FRAGMENT.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks"))e.accept(COOKED_REI.get());
            if(e.getTabKey().location().toString().equals("minecraft:functional_blocks"))e.accept(REI_PLUSH_ITEM.get());
            if(e.getTabKey().location().toString().equals("minecraft:spawn_eggs"))e.accept(JELLY_EGG.get());
            if(e.getTabKey().location().toString().equals("minecraft:ingredients"))e.accept(WET.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks"))e.accept(DRIED.get());
            if(e.getTabKey().location().toString().equals("minecraft:spawn_eggs"))e.accept(EGG.get());
            if(e.getTabKey().location().toString().equals("minecraft:food_and_drinks"))e.accept(SOUP.get());
        });
    }
}
