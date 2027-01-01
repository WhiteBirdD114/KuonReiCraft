package dev.kuonrei.client;

import com.mojang.math.Axis;
import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiMeter;
import dev.kuonrei.ReiPig;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Rotate locally, not by polling the server when the camera turns. */
@EventBusSubscriber(modid=KuonReiMod.ID,value=Dist.CLIENT)
public final class MeterArrow {
    private static final String[] LABEL={"front","fr","right","br","back","bl","left","fl"};
    private static final String KEY="meter.kuonreicraft.";
    private static ReiMeter.Fix fix;
    private static int expires;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private static String lastKey;
    private static Component text;
    private static int lastHeight,lastDistance;
    static void reset(){fix=null;dimension=null;}
    static void accept(ReiMeter.Fix sample){
        var mc=Minecraft.getInstance();var settings=HintSettingsScreen.settings();
        if(sample.passive() && (!settings.meter || settings.immersive)) {
            if(fix==null || fix.passive() || mc.gui.getGuiTicks()>=expires)return;
            if(sample.id()<0){reset();return;}
            fix=new ReiMeter.Fix(sample.id(),sample.x(),sample.y(),sample.z(),false);
            return;
        }
        if(sample.id()<0 || mc.level==null){reset();return;}
        fix=sample;dimension=mc.level.dimension();expires=mc.gui.getGuiTicks()+(sample.passive()?40:80);
    }
    private static double gap(double minA,double maxA,double minB,double maxB){
        return Math.max(0,Math.max(minA-maxB,minB-maxA));
    }
    @SubscribeEvent public static void draw(RenderGuiEvent.Post event){
        if(fix==null)return;
        var mc=Minecraft.getInstance();var p=mc.player;var prefs=HintSettingsScreen.settings();
        int now=mc.gui.getGuiTicks();
        if(p==null || mc.level==null || mc.level.dimension()!=dimension || now>=expires || !p.isAlive()
                || p.isSpectator() || !p.isHolding(ReiMeter.ITEM.get()) || (fix.passive() && (!prefs.meter || prefs.immersive))){reset();return;}
        if(mc.options.hideGui || mc.screen!=null || GameplayHints.busy(now))return;
        var entity=mc.level.getEntity(fix.id());
        if(entity!=null && (!(entity instanceof ReiPig) || !entity.isAlive())){reset();return;}
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var origin=p.getPosition(partial);
        var target=entity==null ? new net.minecraft.world.phys.Vec3(fix.x(),fix.y(),fix.z()) : entity.getPosition(partial);
        AABB a=p.getBoundingBox().move(origin.subtract(p.position()));
        AABB b=entity==null ? KuonReiMod.PIG.get().getSpawnAABB(target.x,target.y,target.z)
            : entity.getBoundingBox().move(target.subtract(entity.position()));
        double gx=gap(a.minX,a.maxX,b.minX,b.maxX),gy=gap(a.minY,a.maxY,b.minY,b.maxY),gz=gap(a.minZ,a.maxZ,b.minZ,b.maxZ);
        double distance=Math.sqrt(gx*gx+gy*gy+gz*gz),dx=target.x-origin.x,dz=target.z-origin.z;
        float bearing=Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-dx,dz))-mc.gameRenderer.getMainCamera().getYRot());
        boolean here=distance==0,vertical=gx==0 && gz==0;
        int height=here?0:(int)Math.round(target.y-origin.y);
        String key=here?"here":vertical?(height>0?"above":"below"):LABEL[Math.floorMod(Math.round(bearing/45f),8)];
        int tenth=(int)Math.round(distance*10);
        if(!key.equals(lastKey) || lastDistance!=tenth || lastHeight!=height){
            var line=Component.translatable(KEY+key);
            if(!here)line.append(Component.translatable(KEY+"distance",String.format(Locale.ROOT,"%.1f",tenth/10.0)));
            if(Math.abs(height)>=2 && !vertical)line.append(Component.translatable(KEY+(height>0?"higher":"lower"),Math.abs(height)));
            text=line;lastKey=key;lastDistance=tenth;lastHeight=height;
        }
        var g=event.getGuiGraphics();int w=mc.font.width(text),cx=g.guiWidth()/2,cy=g.guiHeight()-73;
        int color=distance<8?0xff8ef1ac:distance<32?0xffffd77b:0xff8adfff;
        int left=cx-(w+20)/2;
        g.fill(left-5,cy-9,left+w+24,cy+9,0xbb111722);
        g.drawString(mc.font,text,left+19,cy-4,0xfff8f5e9,true);
        var pose=g.pose();pose.pushPose();pose.translate(left+7,cy,0);
        if(here){g.fill(-4,-4,4,4,color);g.fill(-2,-2,2,2,0xff254035);}
        else {
            pose.mulPose(Axis.ZP.rotationDegrees(vertical?(height>0?0:180):bearing));
            g.fill(-1,-2,1,6,color);
            for(int i=0;i<5;i++)g.fill(-i-1,i-6,i+1,i-5,color);
        }
        pose.popPose();
    }
}
