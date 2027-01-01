package dev.kuonrei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kuonrei.KuonReiMod;
import dev.kuonrei.YakumoSayori.State;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Baked once per renderer reload. The eight corners are shared by all six faces. */
final class SayoriMesh {
    enum Bone {
        BODY, LEGL, LEGR, ARML, ARMR, PEN, HAIRL, HAIRR, HEAD, EYES, LIDS, CROWN, WINGL, WINGR
    }
    private record Box(int id, int color, float[] points) {}
    record Part(float x, float y, float z, Box[] boxes) {}
    private static final int[][] FACES = {
        {0,4,7,3}, {1,2,6,5}, {0,1,5,4}, {3,7,6,2}, {0,3,2,1}, {4,5,6,7}
    };
    private final EnumMap<State, Part[]> poses = new EnumMap<>(State.class);
    private final Vector3f[] scratch = new Vector3f[11]; // 8 corners + 3 positive normals

    SayoriMesh(ResourceManager resources) {
        for (int i=0; i<scratch.length; i++) scratch[i] = new Vector3f();
        var file = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "models/entity/sayori.bin");
        try (var in = new DataInputStream(new BufferedInputStream(resources.open(file)))) {
            if (in.readInt() != 0x53415931) throw new IOException("Invalid Sayori model signature");
            for (int n=in.readUnsignedByte(); n>0; n--) {
                State state = State.valueOf(in.readUTF());
                Part[] parts = new Part[Bone.values().length];
                for (int j=in.readUnsignedByte(); j>0; j--) {
                    Bone bone = Bone.valueOf(in.readUTF());
                    float x=in.readFloat(), y=in.readFloat(), z=in.readFloat();
                    Box[] boxes = new Box[in.readUnsignedShort()];
                    for (int k=0; k<boxes.length; k++) {
                        int id=in.readUnsignedShort(), color=in.readInt();
                        float[] points = new float[33];
                        for (int i=0; i<points.length; i++) points[i] = in.readFloat();
                        boxes[k] = new Box(id, color, points);
                    }
                    parts[bone.ordinal()] = new Part(x,y,z,boxes);
                }
                // A shut eye has no visible iris but still needs a moving pivot.
                Part head=parts[Bone.HEAD.ordinal()];
                for (Bone layer : new Bone[]{Bone.EYES,Bone.LIDS}) {
                    if (parts[layer.ordinal()]==null)
                        parts[layer.ordinal()]=new Part(head.x,head.y,head.z,new Box[0]);
                }
                poses.put(state,parts);
            }
            if (poses.size()!=State.values().length) throw new IOException("Missing Sayori pose");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Part part(State state, Bone bone) { return poses.get(state)[bone.ordinal()]; }

    // Only interrupted transitions need a snapshot. Normal playback uses the baked poses directly.
    Part freeze(Part from, Part to, float t) {
        if (from==to || t<=0) return from;
        if (t>=1) return to;
        var boxes=new java.util.ArrayList<Box>();
        int i=0,j=0;
        while ((from!=null && i<from.boxes.length) || (to!=null && j<to.boxes.length)) {
            Box a=from!=null && i<from.boxes.length ? from.boxes[i] : null;
            Box b=to!=null && j<to.boxes.length ? to.boxes[j] : null;
            if (b==null || (a!=null && a.id<b.id)) {
                fade(boxes,a,1-t,from,to);i++;
            } else if (a==null || b.id<a.id) {
                fade(boxes,b,t,to,from);j++;
            } else {
                float[] points=new float[33];
                for (int k=0;k<points.length;k++) points[k]=Mth.lerp(t,a.points[k],b.points[k]);
                for (int k=24;k<33;k+=3) {
                    Vector3f normal=scratch[8].set(points[k],points[k+1],points[k+2]);
                    if (normal.lengthSquared()<1e-6f) normal.set(b.points[k],b.points[k+1],b.points[k+2]);
                    else normal.normalize();
                    points[k]=normal.x;points[k+1]=normal.y;points[k+2]=normal.z;
                }
                boxes.add(new Box(a.id,ARGB32.lerp(t,a.color,b.color),points));i++;j++;
            }
        }
        Part p=from==null ? to : from, q=to==null ? from : to;
        return new Part(Mth.lerp(t,p.x,q.x),Mth.lerp(t,p.y,q.y),Mth.lerp(t,p.z,q.z),boxes.toArray(Box[]::new));
    }

    private static void fade(java.util.List<Box> boxes,Box box,float amount,Part origin,Part destination) {
        int color=ARGB32.multiply(box.color,ARGB32.color((int)(255*amount),0xffffff));
        if (ARGB32.alpha(color)==0) return;
        float[] points=box.points;
        if (destination!=null) {
            points=points.clone();
            for(int k=0;k<24;k+=3) {
                points[k]+=(destination.x-origin.x)*(1-amount);
                points[k+1]+=(destination.y-origin.y)*(1-amount);
                points[k+2]+=(destination.z-origin.z)*(1-amount);
            }
        }
        boxes.add(new Box(box.id,color,points));
    }

    // Merge sorted semantic box IDs only during transitions. Unique costume pieces fade
    // in/out rather than stretching unrelated geometry between two different rigs.
    void draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int tint,
              Part from, Part to, float t, boolean redWing) {
        if (from==to) {
            for (Box box : to.boxes) emit(pose,out,light,overlay,tint,box,box,1,redWing,0,0,0);
            return;
        }
        int i=0, j=0;
        int fadeOut=ARGB32.multiply(tint,ARGB32.color((int)(255*(1-t)),0xffffff));
        int fadeIn=ARGB32.multiply(tint,ARGB32.color((int)(255*t),0xffffff));
        // Unmatched details (e.g. closed eyes) travel with their bone while fading.
        float dx=from==null || to==null ? 0 : to.x-from.x;
        float dy=from==null || to==null ? 0 : to.y-from.y;
        float dz=from==null || to==null ? 0 : to.z-from.z;
        while ((from!=null && i<from.boxes.length) || (to!=null && j<to.boxes.length)) {
            Box a = from!=null && i<from.boxes.length ? from.boxes[i] : null;
            Box b = to!=null && j<to.boxes.length ? to.boxes[j] : null;
            if (b==null || (a!=null && a.id<b.id)) {
                emit(pose,out,light,overlay,fadeOut,a,a,1,redWing,dx*t,dy*t,dz*t);
                i++;
            } else if (a==null || b.id<a.id) {
                emit(pose,out,light,overlay,fadeIn,b,b,1,redWing,dx*(t-1),dy*(t-1),dz*(t-1));
                j++;
            } else {
                emit(pose,out,light,overlay,tint,a,b,t,redWing,0,0,0);
                i++; j++;
            }
        }
    }

    private void emit(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int tint,
                      Box a, Box b, float t, boolean redWing,float dx,float dy,float dz) {
        int color = a==b ? a.color : ARGB32.lerp(t,a.color,b.color);
        if (redWing) color = ARGB32.lerp(.64f,color,ARGB32.color(ARGB32.alpha(color),0xff8791));
        if (tint!=-1) color = ARGB32.multiply(tint,color);
        if (ARGB32.alpha(color)==0) return;
        float[] p=a.points, q=b.points;
        for (int i=0, k=0; i<11; i++, k+=3) {
            Vector3f v = scratch[i].set(p[k],p[k+1],p[k+2]);
            if (a!=b) {
                v.set(Mth.lerp(t,v.x,q[k]), Mth.lerp(t,v.y,q[k+1]), Mth.lerp(t,v.z,q[k+2]));
                if (i>=8) {
                    if (v.lengthSquared()<1e-6f) v.set(q[k],q[k+1],q[k+2]);
                    else v.normalize();
                }
            }
            if (i<8) v.add(dx,dy,dz).mulPosition(pose.pose());
            else pose.transformNormal(v,v);
        }
        for (int face=0; face<6; face++) {
            Vector3f n = scratch[8+face/2];
            float sign = (face&1)==0 ? -1 : 1;
            for (int corner : FACES[face]) {
                Vector3f v = scratch[corner];
                out.addVertex(v.x,v.y,v.z,color,.5f,.5f,overlay,light,sign*n.x,sign*n.y,sign*n.z);
            }
        }
    }
}
