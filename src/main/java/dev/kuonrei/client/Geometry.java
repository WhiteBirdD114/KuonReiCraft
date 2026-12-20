package dev.kuonrei.client;
// Generated from tools/model.py. Edit the geometry there.
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
final class Geometry {
    static LayerDefinition layer(){
        MeshDefinition mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
            .texOffs(1,1).addBox(-6f,7f,-5f,12f,11f,16f)
            ,PartPose.offset(0f,0f,0f));
        mesh.getRoot().addOrReplaceChild("fl",CubeListBuilder.create()
            .texOffs(59,1).addBox(-2f,0f,-2f,4f,7f,4f)
            ,PartPose.offset(4f,17f,-3f));
        mesh.getRoot().addOrReplaceChild("fr",CubeListBuilder.create()
            .texOffs(77,1).addBox(-2f,0f,-2f,4f,7f,4f)
            ,PartPose.offset(-4f,17f,-3f));
        mesh.getRoot().addOrReplaceChild("bl",CubeListBuilder.create()
            .texOffs(95,1).addBox(-2f,0f,-2f,4f,7f,4f)
            ,PartPose.offset(4f,17f,8f));
        mesh.getRoot().addOrReplaceChild("br",CubeListBuilder.create()
            .texOffs(1,30).addBox(-2f,0f,-2f,4f,7f,4f)
            ,PartPose.offset(-4f,17f,8f));
        mesh.getRoot().addOrReplaceChild("tail",CubeListBuilder.create()
            .texOffs(19,30).addBox(-0.5f,-0.5f,0f,1f,1f,2f)
            .texOffs(27,30).addBox(-0.5f,-2.5f,1f,1f,2f,1f)
            .texOffs(33,30).addBox(-2.5f,-3.5f,1f,3f,1f,1f)
            .texOffs(43,30).addBox(-2.5f,-2.5f,1f,1f,2f,1f)
            .texOffs(49,30).addBox(-1.5f,-1.5f,1f,1f,1f,1f)
            ,PartPose.offset(0f,9f,11f));
        mesh.getRoot().addOrReplaceChild("head",CubeListBuilder.create()
            .texOffs(55,30).addBox(-5f,-2f,-6f,10f,8f,6f)
            .texOffs(89,30).addBox(-6f,-5f,-5f,12f,11f,6f)
            .texOffs(1,49).addBox(-5f,-6f,-5f,10f,1f,6f)
            .texOffs(35,49).addBox(-6f,-5f,-6.5f,12f,3f,2f)
            .texOffs(65,49).addBox(-7f,-3f,-6.5f,2f,10f,6f)
            .texOffs(83,49).addBox(-6f,1f,-7f,1f,7f,2f)
            .texOffs(91,49).addBox(-7f,-3f,-7.1f,6f,3f,1f)
            .texOffs(107,49).addBox(-5f,0f,-7f,2f,1f,1f)
            .texOffs(1,67).addBox(5f,-3f,-6.5f,2f,10f,6f)
            .texOffs(19,67).addBox(5f,1f,-7f,1f,7f,2f)
            .texOffs(27,67).addBox(1f,-3f,-7.1f,6f,3f,1f)
            .texOffs(43,67).addBox(3f,0f,-7f,2f,1f,1f)
            .texOffs(51,67).addBox(-1f,-3f,-7.25f,2f,5f,2f)
            ,PartPose.offset(0f,11f,-6f));
        return LayerDefinition.create(mesh,128,128);
    }
}
