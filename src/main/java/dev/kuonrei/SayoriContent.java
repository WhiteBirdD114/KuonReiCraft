package dev.kuonrei;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SayoriContent {
    private SayoriContent() {}
    public static final DeferredHolder<EntityType<?>, EntityType<YakumoSayori>> SAYORI =
        KuonReiMod.TYPES.register("yakumo_sayori", () -> EntityType.Builder
            .<YakumoSayori>of(YakumoSayori::new, MobCategory.CREATURE).sized(YakumoSayori.BODY_WIDTH, YakumoSayori.MODEL_HEIGHT)
            .eyeHeight(YakumoSayori.EYE_HEIGHT).clientTrackingRange(8).build(KuonReiMod.ID + ":yakumo_sayori"));
    public static final DeferredItem<DeferredSpawnEggItem> EGG = KuonReiMod.ITEMS.register("yakumo_sayori_spawn_egg",
        () -> new DeferredSpawnEggItem(SAYORI, 0xfff5ef, 0xad2547, new Item.Properties()));
    public static final DeferredItem<Item> MANUSCRIPT = KuonReiMod.ITEMS.registerSimpleItem("yakumo_shashili_manuscript");
    public static final DeferredItem<Item> JUNIOR = KuonReiMod.ITEMS.registerSimpleItem("yakumo_shashili_junior_badge",
        new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<SayoriGuard.Badge> BADGE = KuonReiMod.ITEMS.register("yakumo_shashili_badge",
        () -> new SayoriGuard.Badge(new Item.Properties().durability(128).rarity(Rarity.RARE)));

    // Keep items from worlds created with 0.10.0; do not register duplicate items.
    private static void migrate(String oldPath, String newPath) {
        KuonReiMod.ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, oldPath),
            ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, newPath));
    }

    static boolean habitat(Holder<Biome> biome) {
        return biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS)
            || biome.is(Biomes.FLOWER_FOREST) || biome.is(Biomes.CHERRY_GROVE);
    }

    private static boolean naturalHabitat(ServerLevelAccessor world, MobSpawnType reason, BlockPos pos) {
        var level = world.getLevel();
        if (level.dimension() != Level.OVERWORLD) return false;
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        return level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
            && level.getServer().isSpawningAnimals() && habitat(world.getBiome(pos));
    }

    static void register(IEventBus bus) {
        migrate("junior_moderator_badge", "yakumo_shashili_junior_badge");
        migrate("moderator_manuscript", "yakumo_shashili_manuscript");
        migrate("moderator_badge", "yakumo_shashili_badge");
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(SAYORI.get(), YakumoSayori.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(SAYORI.get(),
            SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, world, reason, pos, random) -> naturalHabitat(world, reason, pos)
                && Animal.checkAnimalSpawnRules(type, world, reason, pos, random),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().location().toString().equals("minecraft:spawn_eggs")) e.accept(EGG.get());
        });
    }
}
