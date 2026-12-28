package dev.kuonrei.client;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiStockings;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid=KuonReiMod.ID,value=Dist.CLIENT)
public final class StockingModel implements IClientItemExtensions {
    private HumanoidModel<LivingEntity> model;
    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event){
        event.registerItem(new StockingModel(),ReiStockings.ITEM.get());
    }
    @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
            EquipmentSlot slot, HumanoidModel<?> original){
        if(slot!=EquipmentSlot.FEET)return original;
        if(model==null){
            var mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0);
            for(boolean left:new boolean[]{false,true}){
                var leg=CubeListBuilder.create().mirror(left)
                    .texOffs(0,0).addBox(-2,2,-2,4,10,4,new CubeDeformation(.30f,.03f,.30f))
                    .texOffs(16,0).addBox(-2,2,-2,4,1,4,new CubeDeformation(.36f,.05f,.36f))
                    .texOffs(16,6).addBox(-2,10,-2,4,2,4,new CubeDeformation(.34f,.08f,.34f));
                mesh.getRoot().addOrReplaceChild(left?"left_leg":"right_leg",leg,PartPose.offset(left?1.9f:-1.9f,12,0));
            }
            model=new HumanoidModel<>(LayerDefinition.create(mesh,64,32).bakeRoot());
        }
        return model;
    }
}
