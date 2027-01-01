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
    private static final float UNIT = YakumoSayori.MODEL_HEIGHT / 44.24f;
    private final SayoriMesh mesh;
    private final Quaternionf rotation = new Quaternionf();
    private final WeakHashMap<YakumoSayori, Motion> motions = new WeakHashMap<>();
    private Motion active;
    private float progress, settle;
    private float blend, time, look, nod, stride, flight, dance, panic, blink;
    private boolean red, crown;

    private static boolean seated(State state) {
        return state==State.REST || state==State.NAP || state==State.WRITING || state==State.PET;
    }

    private static float ease(float t) {
        t=Mth.clamp(t,0,1);
        return t*t*t*(10+t*(-15+6*t));
    }

    private static final class Motion {
        State previous,target;
        SayoriMesh.Part[] captured;
        final float[] weights=new float[State.values().length];
        float start,duration,seatDelta,carry;
        Motion(State state){previous=target=state;weights[state.ordinal()]=1;}
        float phase(float age){return duration==0 ? 1 : Mth.clamp((age-start)/duration,0,1);}
        float weight(State state,float t){return Mth.lerp(t,weights[state.ordinal()],target==state?1f:0f);}
        float bone(Bone bone,float t){
            if (t<=0 || t>=1 || seatDelta==0) return ease(t);
            // Fold legs before landing, open wings before takeoff. Keep face layers in sync.
            float shift=switch(bone){
                case LEGL,LEGR -> -.10f;
                case WINGL,WINGR -> .115f;
                case ARML,ARMR,PEN -> .04f;
                case HEAD,EYES,LIDS,CROWN -> .025f;
                case HAIRL,HAIRR -> .065f;
                default -> 0f;
            };
            return ease(t-shift*seatDelta*4*t*(1-t));
        }
        float rock(float t){
            // A small forward lean as the knees tuck, then a restrained follow-through.
            return carry*(1-ease(t))+seatDelta*16*t*t*(1-t)*(1-t)*(1.25f-1.7f*t);
        }
        SayoriMesh.Part source(SayoriMesh mesh,Bone bone){
            return captured==null ? mesh.part(previous,bone) : captured[bone.ordinal()];
        }
        void change(SayoriMesh mesh,State next,float age){
            float t=phase(age),mix=ease(t);
            if (t<1) {
                var parts=new SayoriMesh.Part[BONES.length];
                for(Bone bone:BONES) parts[bone.ordinal()]=mesh.freeze(source(mesh,bone),mesh.part(target,bone),bone(bone,t));
                captured=parts;
            } else captured=null;
            carry=rock(t);
            float sitting=0;
            for(State s:State.values()){
                weights[s.ordinal()]=weight(s,mix);
                if(seated(s))sitting+=weights[s.ordinal()];
            }
            seatDelta=(seated(next)?1f:0f)-sitting;
            previous=target;target=next;start=age;
            duration=switch(next){
                case SCARED -> 4f;
                case GUARD -> 5f;
                case NAP -> 18f;
                case REST,WRITING -> 10f+6*Math.abs(seatDelta);
                case PET -> 9f+3*Math.abs(seatDelta);
                default -> 9f+5*Math.abs(seatDelta);
            };
            duration*=1-.6f*Mth.clamp(weights[next.ordinal()],0,1);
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
        if (next!=motion.target) motion.change(mesh,next,age);
        active=motion;
        progress=motion.phase(age);
        blend=ease(progress);
        settle=motion.rock(progress);
        if (progress>=1) {motion.previous=next;motion.captured=null;}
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
        return active.weight(state,blend);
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
            float t=active.bone(bone,progress);
            var a=active.source(mesh,bone);
            var b=mesh.part(active.target,bone);
            if (a==null && b==null) continue;
            var p=a==null ? b : a;
            var q=b==null ? a : b;
            float x=Mth.lerp(t,p.x(),q.x()), y=Mth.lerp(t,p.y(),q.y()), z=Mth.lerp(t,p.z(),q.z());
            stack.pushPose();
            float side=switch (bone) { case WINGL, HAIRL, ARML, LEGL -> -1; default -> 1; };
            boolean wing=bone==Bone.WINGL || bone==Bone.WINGR;
            switch (bone) {
                case HEAD, EYES, LIDS, CROWN -> {
                    stack.translate(0,.13f*breath,0);
                    float tilt=weight(State.PET)*.09f*Mth.sin(time*.28f)+dance*.075f*beat;
                    stack.rotateAround(rotation.rotationZYX(tilt,look,nod+.017f*breath+.11f*settle),x,y,z);
                    if (bone==Bone.EYES && blink>0) {
                        stack.translate(x,y+4.4f,z);
                        stack.scale(1,1-.9f*blink,1);
                        stack.translate(-x,-y-4.4f,-z);
                    }
                }
                case WINGL, WINGR -> stack.rotateAround(rotation.rotationZYX(
                        side*(flap*.42f+.03f*breath),side*(flap+.22f*settle),0),x,y,z);
                case HAIRL, HAIRR -> stack.rotateAround(rotation.rotationZYX(
                        (.014f+flight*.043f)*Mth.sin(time*.17f+side*.35f-1),look*.22f,
                        -.105f*settle+.03f*breath+.065f*flight*Mth.sin(time*.21f-1)),x,y,z);
                case LEGL, LEGR -> {
                    stack.translate(0,1.45f*Math.abs(settle),1.75f*Math.abs(settle));
                    stack.rotateAround(rotation.rotationX(side*(.25f*stride+.15f*dance*beat)-.12f*Math.abs(settle)),x,y,z);
                }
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
            mesh.draw(stack.last(),out,light,overlay,tint,a,b,t,wing && red);
            stack.popPose();
        }
        stack.popPose();
    }
}
