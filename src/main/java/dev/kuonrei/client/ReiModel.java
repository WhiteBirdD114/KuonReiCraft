package dev.kuonrei.client;
import dev.kuonrei.ReiPig;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class ReiModel extends HierarchicalModel<ReiPig> {
    private final ModelPart root,head,tail;
    ReiModel(ModelPart root){this.root=root;head=root.getChild("head");tail=root.getChild("tail");}
    @Override public ModelPart root(){return root;}
    @Override public void setupAnim(ReiPig pig,float stride,float speed,float time,float yaw,float pitch){
        root.getAllParts().forEach(ModelPart::resetPose);
        if(pig.isBaby()){root.xScale=root.yScale=root.zScale=.5f;root.y=12;}
        float walk=Mth.cos(stride*.6662f)*1.1f*speed;
        root.getChild("fl").xRot=root.getChild("br").xRot=walk;
        root.getChild("fr").xRot=root.getChild("bl").xRot=-walk;
        head.yRot=Mth.clamp(yaw,-45,45)*Mth.DEG_TO_RAD;
        head.xRot=Mth.clamp(pitch,-28,28)*Mth.DEG_TO_RAD+.035f*Mth.sin(time*.12f);
        tail.yRot=.34f*Mth.sin(time*.24f);
        if(pig.dancing()){
            float beat=Mth.sin(time*.52f);
            root.y-=Math.abs(beat)*(pig.isBaby()?1:2);
            head.zRot=.28f*beat; tail.yRot=beat*.8f;
            root.getChild("fl").xRot=beat;root.getChild("fr").xRot=-beat;
        }
    }
}
