package dev.kuonrei.client;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.YakumoSayori;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

final class SayoriRenderer extends MobRenderer<YakumoSayori, SayoriModel> {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(
            KuonReiMod.ID, "textures/entity/sayori.png");

    SayoriRenderer(EntityRendererProvider.Context context) {
        super(context, new SayoriModel(context.getResourceManager()), .345f);
    }

    @Override public ResourceLocation getTextureLocation(YakumoSayori entity) { return WHITE; }
}
