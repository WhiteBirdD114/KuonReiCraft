package dev.kuonrei;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** All biomes are eligible. The placement predicate limits spawns to the three vanilla dimensions. */
public record ReiPigSpawns(int weight) implements BiomeModifier {
    static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
        DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, KuonReiMod.ID);
    private static final MapCodec<ReiPigSpawns> CODEC = Codec.intRange(0, 100)
        .fieldOf("weight").xmap(ReiPigSpawns::new, ReiPigSpawns::weight);
    static {
        SERIALIZERS.register("rei_pig_all_biomes", () -> CODEC);
    }

    @Override public MapCodec<ReiPigSpawns> codec() { return CODEC; }

    @Override public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || weight == 0) return;
        var settings = builder.getMobSpawnSettings();
        var entries = settings.getSpawner(MobCategory.CREATURE);
        var rei = KuonReiMod.PIG.get();
        // Target two Rei Pigs per vanilla pig, by individuals rather than packs.
        // Accumulate twice the expected vanilla headcount to include ranged pack sizes.
        double twicePigCount = 0;
        if (entries != null) {
            for (SpawnerData entry : entries) {
                if (entry.type == rei) return;
                if (entry.type == EntityType.PIG) {
                    twicePigCount += entry.getWeight().asInt() * ((double) entry.minCount + entry.maxCount);
                }
            }
        }
        // Weight is the fallback for biomes without pigs. Keep single spawns everywhere.
        int reiWeight = twicePigCount > 0 ? Math.max(1, (int) Math.round(twicePigCount)) : weight;
        settings.addSpawn(MobCategory.CREATURE, new SpawnerData(rei, reiWeight, 1, 1));
    }
}
