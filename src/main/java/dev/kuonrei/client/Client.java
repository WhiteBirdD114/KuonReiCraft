package dev.kuonrei.client;
import dev.kuonrei.*;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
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
    @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event){
        event.registerLayerDefinition(LAYER,Geometry::layer);
        event.registerLayerDefinition(ReiPigAccessories.LAYER,ReiPigAccessories::layer);
        event.registerLayerDefinition(JELLY_LAYER,JellyfishModel::layer);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){
        event.registerEntityRenderer(KuonReiMod.AWKWARD_PROJECTILE.get(),ThrownItemRenderer::new);
        event.registerEntityRenderer(KuonReiMod.JELLY.get(),ctx->new MobRenderer<Jellyfish,JellyfishModel>(ctx,new JellyfishModel(ctx.bakeLayer(JELLY_LAYER)),.215f){
            @Override public ResourceLocation getTextureLocation(Jellyfish jelly){return JELLY_SKIN;}
        });
        event.registerEntityRenderer(KuonReiMod.PIG.get(),ReiPigRenderer::new);
        event.registerEntityRenderer(SayoriContent.SAYORI.get(),SayoriRenderer::new);
    }
}
