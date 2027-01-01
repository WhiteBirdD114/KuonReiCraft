package dev.kuonrei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class ReiPigAccessories extends RenderLayer<ReiPig, ReiModel> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_pig"), "accessories");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        KuonReiMod.ID, "textures/entity/rei_pig_accessories.png");
    private final ModelPart hat, infinity;

    ReiPigAccessories(ReiPigRenderer renderer, ModelPart root) {
        super(renderer);
        hat = root.getChild("hat");
        infinity = root.getChild("infinity");
    }

    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("hat", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-3.5f, -7.85f, -3.5f, 7, 2, 7)
            .texOffs(28, 0).addBox(-3, -9.85f, -3, 6, 2, 6)
            .texOffs(0, 10).addBox(-2, -11.85f, -2, 4, 2, 4)
            .texOffs(16, 10).addBox(-1, -13.85f, -1, 2, 2, 2)
            .texOffs(24, 10).addBox(-1.5f, -15.85f, -1.5f, 3, 2, 3),
            PartPose.offset(0, 0, -1.5f));
        // Both sides have the same cutout artwork; the other faces have zero area.
        mesh.getRoot().addOrReplaceChild("infinity", CubeListBuilder.create()
            .texOffs(0, 18).addBox(-4, -2, 0, 8, 4, 0), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, ReiPig pig,
                       float stride, float speed, float partialTick, float time, float yaw, float pitch) {
        if (pig.isInvisible()) return;
        boolean birthday = pig.birthday();
        boolean melon = pig.melonActive();
        var name = pig.getCustomName();
        boolean named00 = name != null && name.getString().equals("00");
        if (!birthday && !named00 && !melon) return;

        int overlay = LivingEntityRenderer.getOverlayCoords(pig, 0);
        pose.pushPose();
        getParentModel().applyHeadTransform(pose);
        if (birthday) hat.render(pose, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, overlay);
        float melonSize = 4.25f;
        if (melon) {
            // Keep the entire birthday hat and place the melon just above its pompom.
            MelonHat.render(pose, buffers, light, overlay, 0, (birthday ? -15.9f : -6.05f) / 16f,
                -1.5f / 16f, melonSize / 16f);
        }
        if (named00) {
            // Preserve the original hover range, raised by one melon when present.
            float hover = (birthday ? -19.1f : -10.1f) - (melon ? melonSize : 0) + .55f * Mth.sin(time * .19f);
            pose.translate(0, hover / 16f, -1.5f / 16f);
            pose.mulPose(Axis.YP.rotation(.29f * Mth.sin(time * .14f)));
            infinity.render(pose, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, overlay);
        }
        pose.popPose();
    }
}
