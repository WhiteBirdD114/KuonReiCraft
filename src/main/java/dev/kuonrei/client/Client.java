package dev.kuonrei.client;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kuonrei.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid=KuonReiMod.ID,value=Dist.CLIENT)
public final class Client {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"rei_pig"),"main");
    static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"textures/entity/rei_pig.png");
    static final ModelLayerLocation JELLY_LAYER=new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"jellyfish"),"main");
    static final ResourceLocation JELLY_SKIN=ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"textures/entity/jellyfish.png");
    private static final ResourceLocation DRY_ADMIRAL_SKIN=ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"textures/entity/admiral_dry.png");
    private static final ResourceLocation ADMIRAL_CROWN=ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"textures/entity/admiral_crown.png");
    @SubscribeEvent public static void launcherPose(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(
                    net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.InteractionHand hand,
                    net.minecraft.world.item.ItemStack item) {
                if (holder.isUsingItem() && holder.getUsedItemHand()==hand && holder.getUseItem()==item)
                    return net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD;
                return null;
            }
        }, BeanContent.BEAN_LAUNCHER.get());
    }
    @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event){
        event.registerLayerDefinition(LAYER,Geometry::layer);
        event.registerLayerDefinition(ReiPigAccessories.LAYER,ReiPigAccessories::layer);
        event.registerLayerDefinition(JELLY_LAYER,JellyfishModel::layer);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){
        event.registerEntityRenderer(KuonReiMod.AWKWARD_PROJECTILE.get(),ThrownItemRenderer::new);
        event.registerEntityRenderer(KuonReiMod.JELLY.get(),JellyRenderer::new);
        event.registerEntityRenderer(KuonReiMod.PIG.get(),ReiPigRenderer::new);
        event.registerEntityRenderer(SayoriContent.SAYORI.get(),SayoriRenderer::new);
    }

    private static final class JellyRenderer extends MobRenderer<Jellyfish,JellyfishModel> {
        JellyRenderer(EntityRendererProvider.Context context) {
            super(context,new JellyfishModel(context.bakeLayer(JELLY_LAYER)),.215f);
            addLayer(new JellyHeadwear(this));
        }

        @Override public ResourceLocation getTextureLocation(Jellyfish jelly) {
            return jelly.isDryAdmiral()?DRY_ADMIRAL_SKIN:JELLY_SKIN;
        }

        @Override protected RenderType getRenderType(Jellyfish jelly,boolean visible,boolean translucent,boolean glowing) {
            if (visible && jelly.isDryAdmiral()) return RenderType.entityTranslucentCull(DRY_ADMIRAL_SKIN);
            return super.getRenderType(jelly,visible,translucent,glowing);
        }
    }

    private static final class JellyHeadwear extends RenderLayer<Jellyfish,JellyfishModel> {
        JellyHeadwear(JellyRenderer renderer) { super(renderer); }

        @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,Jellyfish jelly,
                                     float stride,float speed,float partialTick,float time,float yaw,float pitch) {
            if (jelly.isInvisible()) return;
            boolean admiral=jelly.isAdmiral();
            if (!admiral && !jelly.hasMelonHat()) return;
            int overlay=LivingEntityRenderer.getOverlayCoords(jelly,0);
            pose.pushPose();
            getParentModel().applyBellTopTransform(pose);
            if (admiral) {
                getParentModel().renderCrown(pose,buffers.getBuffer(RenderType.entityCutout(ADMIRAL_CROWN)),light,overlay);
            } else {
                MelonHat.render(pose,buffers,light,overlay,0,0,0,4f/16f);
            }
            pose.popPose();
        }
    }
}
