package dev.kuonrei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kuonrei.YakumoSayori;
import dev.kuonrei.YakumoSayori.State;
import dev.kuonrei.client.SayoriMesh.Bone;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

final class SayoriModel extends EntityModel<YakumoSayori> {
    private static final Bone[] BONES = Bone.values();
    private static final float UNIT = .9f / 44.24f;
    private final SayoriMesh mesh;
    private final Quaternionf rotation = new Quaternionf();
    private final WeakHashMap<YakumoSayori, Motion> motions = new WeakHashMap<>();
    private State from, to;
    private float blend, time, look, nod, stride, flight, dance, panic, blink;
    private boolean red, crown;

    private static final class Motion {
        State previous, target;
        float start, duration;
        Motion(State state) { previous=target=state; }
        float progress(float age) {
            if (previous==target) return 1;
            float f=Mth.clamp((age-start)/duration,0,1);
            return f*f*(3-2*f);
        }
    }

    SayoriModel(ResourceManager resources) {
        super(RenderType::entityTranslucentCull);
        mesh = new SayoriMesh(resources);
    }

    @Override public void setupAnim(YakumoSayori entity, float walk, float speed, float age, float yaw, float pitch) {
        State next=entity.poseState();
        Motion motion=motions.get(entity);
        if (motion==null) {
            motion=new Motion(next);
            motions.put(entity,motion);
        }
        if (next!=motion.target) {
            if (motion.progress(age)>=.5f) motion.previous=motion.target;
            motion.target=next;
            motion.start=age;
            motion.duration=next==State.SCARED ? 3 : next==State.NAP ? 10 : 7;
        }
        blend=motion.progress(age);
        if (blend>=1) motion.previous=next;
        from=motion.previous;
        to=next;
        time=age+(entity.getId()&255)*3.7f;
        flight=weight(State.PATROL)+weight(State.GUARD)+weight(State.DANCE)+weight(State.SCARED);
        dance=weight(State.DANCE);
        panic=weight(State.SCARED);
        float alert=1-weight(State.NAP)-weight(State.PET)-weight(State.WRITING);
        look=-Mth.clamp(yaw,-32,32)*Mth.DEG_TO_RAD*alert;
        nod=Mth.clamp(pitch,-19,19)*Mth.DEG_TO_RAD*alert;
        stride=Mth.sin(walk*.72f)*Math.min(speed,1)*flight;
        float cycle=time%97;
        blink=Mth.clamp(2-Math.abs(cycle-48),0,1);
        var name=entity.getCustomName();
        String text=name==null ? "" : name.getString();
        red="八云红".equals(text);
        crown="八云啥实力".equals(text) || "吧主大人".equals(text); // legacy name tags
    }

    private float weight(State state) {
        return (from==state ? 1-blend : 0)+(to==state ? blend : 0);
    }

    @Override public void renderToBuffer(PoseStack stack, VertexConsumer out, int light, int overlay, int tint) {
        stack.pushPose();
        // LivingEntityRenderer has already inverted X and Y. Rotate the source model
        // 180 degrees about X: source up is +Y and its face points toward +Z.
        stack.translate(0,1.501f,0);
        stack.scale(UNIT,-UNIT,-UNIT);
        float breath=Mth.sin(time*.12f);
        float beat=Mth.sin(time*.38f);
        float sway=Mth.sin(time*.19f);
        stack.translate(dance*1.5f*sway+panic*.24f*Mth.sin(time*2.4f),
                flight*(.58f+.5f*breath)+dance*(1+beat),0);
        stack.mulPose(rotation.rotationZYX(dance*.095f*sway, dance*.27f*beat, -.06f*panic));
        float flap=.055f*sway+flight*.27f*Mth.sin(time*.52f)+panic*.23f*Mth.sin(time*1.15f);
        float penX=.44f*Mth.sin(time*.65f)+.25f*Mth.sin(time*.21f);
        float penY=.09f*Mth.sin(time*1.27f);
        for (Bone bone : BONES) {
            if ((bone==Bone.CROWN && !crown) || (bone==Bone.LIDS && blink<.86f)
                    || (bone==Bone.EYES && blink>=.86f)) continue;
            var a=mesh.part(from,bone);
            var b=mesh.part(to,bone);
            if (a==null && b==null) continue;
            var p=a==null ? b : a;
            var q=b==null ? a : b;
            float x=Mth.lerp(blend,p.x(),q.x()), y=Mth.lerp(blend,p.y(),q.y()), z=Mth.lerp(blend,p.z(),q.z());
            stack.pushPose();
            float side=switch (bone) { case WINGL, HAIRL, ARML, LEGL -> -1; default -> 1; };
            boolean wing=bone==Bone.WINGL || bone==Bone.WINGR;
            switch (bone) {
                case HEAD, EYES, LIDS, CROWN -> {
                    stack.translate(0,.13f*breath,0);
                    float tilt=weight(State.PET)*.09f*Mth.sin(time*.28f)+dance*.075f*beat;
                    stack.rotateAround(rotation.rotationZYX(tilt,look,nod+.017f*breath),x,y,z);
                    if (bone==Bone.EYES && blink>0) {
                        stack.translate(x,y+4.4f,z);
                        stack.scale(1,1-.9f*blink,1);
                        stack.translate(-x,-y-4.4f,-z);
                    }
                }
                case WINGL, WINGR -> stack.rotateAround(rotation.rotationZYX(
                        side*(flap*.42f+.03f*breath),side*flap,0),x,y,z);
                case HAIRL, HAIRR -> stack.rotateAround(rotation.rotationZYX(
                        (.014f+flight*.043f)*Mth.sin(time*.17f+side*.35f-1),look*.22f,
                        .03f*breath+.065f*flight*Mth.sin(time*.21f-1)),x,y,z);
                case LEGL, LEGR -> stack.rotateAround(rotation.rotationX(side*(.25f*stride+.15f*dance*beat)),x,y,z);
                case ARML, ARMR -> {
                    if (bone==Bone.ARML) stack.translate(penX*weight(State.WRITING),penY*weight(State.WRITING),0);
                    stack.rotateAround(rotation.rotationZYX(side*(dance*.17f*beat+panic*.08f*Mth.sin(time*1.3f)),
                            0,-side*.16f*stride),x,y,z);
                }
                case PEN -> {
                    stack.translate(penX,penY,.13f*Mth.sin(time*.83f));
                    stack.rotateAround(rotation.rotationZ(.09f*Mth.sin(time*.74f)),x,y,z);
                }
                case BODY -> { }
            }
            mesh.draw(stack.last(),out,light,overlay,tint,a,b,blend,wing && red);
            stack.popPose();
        }
        stack.popPose();
    }
}
