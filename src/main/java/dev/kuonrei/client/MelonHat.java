package dev.kuonrei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kuonrei.KuonReiMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

final class MelonHat {
    private static final ResourceLocation MELON = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "muskmelon");

    private MelonHat() {}

    /** x/y/z are the bottom center in the entity's model space (Y points down). */
    static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                       float x, float y, float z, float size) {
        var state = BuiltInRegistries.BLOCK.get(MELON).defaultBlockState();
        if (state.isAir()) return;
        pose.pushPose();
        pose.translate(x, y, z);
        // Rotate 180 degrees about Z so the block's top remains on top in entity model space.
        pose.scale(-size, -size, size);
        pose.translate(-.5f, 0, -.5f);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, overlay);
        pose.popPose();
    }
}
