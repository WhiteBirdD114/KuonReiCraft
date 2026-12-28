package dev.kuonrei.client;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

final class ReiPigRenderer extends MobRenderer<ReiPig, ReiModel> {
    private static final Map<ReiPig.Mood, ResourceLocation> SKINS = moodSkins();

    ReiPigRenderer(EntityRendererProvider.Context context) {
        super(context, new ReiModel(context.bakeLayer(Client.LAYER)), .48f);
        addLayer(new ReiPigAccessories(this, context.bakeLayer(ReiPigAccessories.LAYER)));
    }

    private static Map<ReiPig.Mood, ResourceLocation> moodSkins() {
        var skins = new EnumMap<ReiPig.Mood, ResourceLocation>(ReiPig.Mood.class);
        for (ReiPig.Mood mood : ReiPig.Mood.values()) {
            var texture = switch (mood) {
                case NORMAL -> Client.SKIN;
                case HAPPY, SWEATING, HURT, HUNGRY, ANGRY, SLEEPING, COLD, DANCING, SCARED, SURPRISED ->
                    ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,
                        "textures/entity/rei_pig_moods/" + mood.name().toLowerCase(Locale.ROOT) + ".png");
            };
            skins.put(mood, texture);
        }
        return Map.copyOf(skins);
    }

    @Override
    public ResourceLocation getTextureLocation(ReiPig pig) {
        return SKINS.get(pig.mood());
    }
}
