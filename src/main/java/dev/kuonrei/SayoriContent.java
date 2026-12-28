package dev.kuonrei;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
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
            .<YakumoSayori>of(YakumoSayori::new, MobCategory.CREATURE).sized(.54f, .9f)
            .eyeHeight(.64f).clientTrackingRange(8).build(KuonReiMod.ID + ":yakumo_sayori"));
    public static final DeferredItem<DeferredSpawnEggItem> EGG = KuonReiMod.ITEMS.register("yakumo_sayori_spawn_egg",
        () -> new DeferredSpawnEggItem(SAYORI, 0xfff5ef, 0xad2547, new Item.Properties()));
    public static final DeferredItem<Item> MANUSCRIPT = KuonReiMod.ITEMS.registerSimpleItem("moderator_manuscript");
    public static final DeferredItem<Item> JUNIOR = KuonReiMod.ITEMS.registerSimpleItem("junior_moderator_badge",
        new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<SayoriGuard.Badge> BADGE = KuonReiMod.ITEMS.register("moderator_badge",
        () -> new SayoriGuard.Badge(new Item.Properties().durability(128).rarity(Rarity.RARE)));

    static void register(IEventBus bus) {
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(SAYORI.get(), YakumoSayori.createAttributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(SAYORI.get(),
            SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, world, reason, pos, random) -> world.getLevel().dimension() == Level.OVERWORLD
                && Animal.checkAnimalSpawnRules(type, world, reason, pos, random),
            RegisterSpawnPlacementsEvent.Operation.REPLACE));
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().location().toString().equals("minecraft:spawn_eggs")) e.accept(EGG.get());
        });
    }
}
