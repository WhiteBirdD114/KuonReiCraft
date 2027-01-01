package dev.kuonrei.client.ponder;

import dev.kuonrei.KuonReiMod;
import java.util.ArrayList;
import java.util.List;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

final class FieldGuide implements PonderPlugin {
    private static final ResourceLocation GUIDE = id("field_guide");
    private record Lesson(PonderStoryBoard scene, List<String> items) {}
    private final List<Lesson> lessons = new ArrayList<>();

    static void install() {
        PonderIndex.addPlugin(new FieldGuide());
    }

    static boolean hasScene(ItemStack stack) {
        return PonderIndex.getSceneAccess().doScenesExistForId(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, path);
    }

    private FieldGuide() {
        lesson(Scenes::feeding, "rei_pig_spawn_egg", "burger", "cooked_rei_pork", "rei_pig_fragment");
        lesson(Scenes::harvest, "awkward_ball", "rei_pig_spawn_egg");
        lesson(Scenes::launcher, "bean_launcher", "awkward_ball", "concentrated_bean");
        lesson(Scenes::brewing, "bean_block", "bean_bottle", "awkward_ball");
        lesson(Scenes::water, "jellyfish_spawn_egg", "wet_jellyfish", "dried_jellyfish_head",
                "wet_jellyfish_block", "dry_jellyfish_block");
        lesson(Scenes::plush, "rei_plush", "beret");
        lesson(Scenes::stockings, "rei_stockings");
        lesson(Scenes::meter, "rei_meter");
        lesson(Scenes::writing, "yakumo_sayori_spawn_egg", "yakumo_shashili_manuscript", "yakumo_shashili_junior_badge");
        lesson(Scenes::badge, "yakumo_shashili_junior_badge", "yakumo_shashili_badge", "yakumo_shashili_manuscript");
        if (!dev.kuonrei.MelonFarm.hidden(BuiltInRegistries.ITEM.get(id("muskmelon"))))
            lesson(Scenes::plant, "muskmelon", "muskmelon_seeds", "muskmelon_slice");
        lesson(Scenes::mutation, "haji_melon", "haji_hood", "haji_slush", "awkward_ball");
        lesson(Scenes::soda, "muskmelon_soda", "rei_melon_drink", "muskmelon_pie");
        if (ModList.get().isLoaded("create")) {
            lesson(Scenes::kitchen, "wet_jellyfish", "dried_jellyfish_head", "jellyfish_salad", "pao_pig_soup");
        }
    }

    private void lesson(PonderStoryBoard scene, String... items) {
        lessons.add(new Lesson(scene, List.of(items)));
    }

    @Override public String getModId() { return KuonReiMod.ID; }

    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        for (Lesson lesson : lessons) {
            for (String item : lesson.items()) helper.addStoryBoard(id(item), "garden", lesson.scene(), GUIDE);
        }
    }

    @Override public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(GUIDE).item(BuiltInRegistries.ITEM.get(id("rei_pig_fragment"))).addToIndex()
                .title("KuonReiCraft Field Guide")
                .description("Care for Rei Pigs, collect beans and meet Yakumo Sayori.").register();
        var group = helper.addToTag(GUIDE);
        lessons.stream().flatMap(lesson -> lesson.items().stream()).distinct().map(FieldGuide::id).forEach(group::add);
    }
}
