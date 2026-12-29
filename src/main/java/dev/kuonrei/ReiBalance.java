package dev.kuonrei;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class ReiBalance {
    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue METER_RANGE;
    private static final ModConfigSpec.BooleanValue GIVE_SURVIVAL_GUIDE;
    private static final ModConfigSpec.BooleanValue PIG_SUPPLEMENT;
    private static final ModConfigSpec.BooleanValue SAYORI_SUPPLEMENT;
    private static final ModConfigSpec.BooleanValue DRY_BLOCK_ABSORPTION;

    static {
        var builder = new ModConfigSpec.Builder();
        GIVE_SURVIVAL_GUIDE = builder.comment("Give each real player a survival guide once per save. Crafting remains available when disabled.")
            .define("giveSurvivalGuide", true);
        METER_RANGE = builder.comment("Rei Meter radius in blocks; 0 searches all loaded entities in the dimension.")
            .defineInRange("meterRange", 0, 0, 1024);
        PIG_SUPPLEMENT = builder.comment("Allow occasional Rei Pig spawns in established areas; does not affect vanilla natural spawning.")
            .define("reiPigSupplement", true);
        SAYORI_SUPPLEMENT = builder.comment("Allow rare Yakumo Sayori spawns in established areas; does not affect vanilla natural spawning.")
            .define("sayoriSupplement", true);
        DRY_BLOCK_ABSORPTION = builder.comment("Let dry jellyfish blocks absorb nearby water. Disable if automatic block changes are unwanted.")
            .define("dryJellyfishAbsorption", true);
        SPEC = builder.build();
    }

    private ReiBalance() {}

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SPEC);
    }

    public static int meterRange() {
        return SPEC.isLoaded() ? METER_RANGE.getAsInt() : 0;
    }

    static boolean giveSurvivalGuide() { return SPEC.isLoaded() && GIVE_SURVIVAL_GUIDE.getAsBoolean(); }
    static boolean pigSupplement() { return !SPEC.isLoaded() || PIG_SUPPLEMENT.getAsBoolean(); }
    static boolean sayoriSupplement() { return !SPEC.isLoaded() || SAYORI_SUPPLEMENT.getAsBoolean(); }
    static boolean dryBlockAbsorption() { return !SPEC.isLoaded() || DRY_BLOCK_ABSORPTION.getAsBoolean(); }
}
