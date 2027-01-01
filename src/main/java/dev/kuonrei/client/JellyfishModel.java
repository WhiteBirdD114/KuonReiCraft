package dev.kuonrei.client;
import net.minecraft.client.model.geom.PartPose;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kuonrei.Jellyfish;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

/** A faceted bell with shared ring vertices. Coordinates are in model pixels. */
final class JellyfishModel extends HierarchicalModel<Jellyfish> {
    // Four broad faces, with short 45-degree chamfers at the corners.
    // Model Y=24 is the entity base. Fit the bell top to the longest arm into 0.8 blocks.
    private static final float BLOCKS_PER_UNIT=.8f/(23.5f-6.8f);
    private static final int N=8;
    private static final float[] X={-.68f,-1,-1,-.68f,.68f,1,1,.68f};
    private static final float[] Z={1,.68f,-.68f,-1,-1,-.68f,.68f,1};
    private static final int[] U={2,10,30,38,58,66,86,94,114};
    private static final float[] R={0,3.85f,5.4f,5.4f,6.05f,6.05f,0};
    private static final float[] Y={6.8f,6.8f,8.6f,12.9f,13.4f,14.5f,14.5f};
    private static final int[] V={0,3,7,15,17,20,23};
    private static final float[] WIDTH={.72f,.69f,.61f,.52f};
    private static class Point {
        float x,y,z;
        void set(float x,float y,float z){this.x=x;this.y=y;this.z=z;}
    }
    private final Point[][] ring=new Point[2][N];
    private final ModelPart root,crown;
    private float phase;
    JellyfishModel(ModelPart root){
        this.root=root;
        crown=root.getChild("crown");
        for(Point[] row:ring)for(int i=0;i<N;i++)row[i]=new Point();
    }
    static LayerDefinition layer(){
        MeshDefinition mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("crown",CubeListBuilder.create()
            // Open band and four stepped points; its bottom sits at the bell top.
            .texOffs(0,0).addBox(-3,-2,-3,6,2,1)
            .texOffs(0,0).addBox(-3,-2,2,6,2,1)
            .texOffs(16,0).addBox(-3,-2,-2,1,2,4)
            .texOffs(16,0).addBox(2,-2,-2,1,2,4)
            .texOffs(0,8).addBox(-1.5f,-3,-3,3,1,1)
            .texOffs(0,8).addBox(-1.5f,-3,2,3,1,1)
            .texOffs(8,8).addBox(-3,-3,-1.5f,1,1,3)
            .texOffs(8,8).addBox(2,-3,-1.5f,1,1,3)
            .texOffs(16,8).addBox(-.5f,-4,-3,1,1,1)
            .texOffs(16,8).addBox(-.5f,-4,2,1,1,1)
            .texOffs(16,8).addBox(-3,-4,-.5f,1,1,1)
            .texOffs(16,8).addBox(2,-4,-.5f,1,1,1),PartPose.ZERO);
        return LayerDefinition.create(mesh,32,16);
    }
    @Override public ModelPart root(){return root;}
    @Override public void setupAnim(Jellyfish entity,float walk,float speed,float age,float yaw,float pitch){
        phase=age*.14f+entity.getId();
    }
    void applyBellTopTransform(PoseStack stack){
        float pulse=Mth.sin(phase);
        stack.translate(0,modelY(bellY(Y[0],pulse)),0);
    }
    void renderCrown(PoseStack stack,VertexConsumer out,int light,int overlay){
        crown.render(stack,out,light,overlay);
    }
    private static float bellY(float y,float pulse){return 13+(y-13)*(1-.05f*pulse)-.48f*pulse;}
    private static float modelY(float y){return 1.5f+(y-23.5f)*BLOCKS_PER_UNIT;}
    @Override public void renderToBuffer(PoseStack stack,VertexConsumer out,int light,int overlay,int color){
        var pose=stack.last();
        float pulse=Mth.sin(phase),bob=-.48f*pulse;
        for(int j=0;j<R.length;j++) {
            Point[] row=ring[j%2],prev=ring[1-j%2];
            float r=R[j]*(1+.055f*pulse),y=bellY(Y[j],pulse);
            for(int i=0;i<N;i++) row[i].set(r*X[i],y,r*Z[i]);
            if(j>0)for(int i=0;i<N;i++){
                int k=(i+1)%N;
                quad(pose,out,light,overlay,color,prev[i],row[i],row[k],prev[k],U[i],U[i+1],V[j-1],V[j]);
            }
        }
        for(int arm=0;arm<8;arm++) {
            float a=(arm+.5f)*Mth.PI/4,sa=Mth.sin(a),ca=Mth.cos(a);
            float r=3.72f,side=0,len=(arm%2==0?3.36f:2.68f);
            for(int j=0;j<WIDTH.length;j++){
                Point[] row=ring[j%2],prev=ring[1-j%2];
                if(j>0){
                    r+=.4f+.68f*Mth.sin(phase-j*1.35f+.45f*sa);
                    side+=.46f*Mth.sin(phase-j*1.14f+a);
                }
                for(int i=0;i<4;i++){
                    float b=r+(i==1||i==2?1:-1)*WIDTH[j],s=side+(i<2?-1:1)*WIDTH[j];
                    row[i].set(b*sa+s*ca,13.42f+bob+j*len,-b*ca+s*sa);
                }
                if(j>0)for(int i=0;i<4;i++){
                    int k=(i+1)%4;
                    quad(pose,out,light,overlay,color,prev[i],row[i],row[k],prev[k],0,2,24+2*j,26+2*j);
                }
                if(j==WIDTH.length-1)quad(pose,out,light,overlay,color,row[0],row[3],row[2],row[1],0,2,31,32);
            }
        }
    }
    private static void quad(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color,
            Point a,Point b,Point c,Point d,int u0,int u1,int v0,int v1){
        float x=c.x-a.x,y=c.y-a.y,z=c.z-a.z,dx=d.x-b.x,dy=d.y-b.y,dz=d.z-b.z;
        float nx=y*dz-z*dy,ny=z*dx-x*dz,nz=x*dy-y*dx;
        float inv=1/Mth.sqrt(nx*nx+ny*ny+nz*nz);
        for(int i=0;i<4;i++){
            Point p=i==0?a:i==1?b:i==2?c:d;
            out.addVertex(pose,p.x*BLOCKS_PER_UNIT,modelY(p.y),p.z*BLOCKS_PER_UNIT).setColor(color)
                .setUv((i<2?u0:u1)/128f,(i==0||i==3?v0:v1)/32f)
                .setOverlay(overlay).setLight(light).setNormal(pose,nx*inv,ny*inv,nz*inv);
        }
    }
}
