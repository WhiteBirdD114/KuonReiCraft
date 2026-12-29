package dev.kuonrei.client;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Entity cues are edges, not a request to loop while a burger is visible. */
@EventBusSubscriber(modid=KuonReiMod.ID, value=Dist.CLIENT)
public final class BurgerChorus {
    private static final int MAX_VOICES=8;
    private static final Map<ReiPig, Voice> singers=new HashMap<>();
    private BurgerChorus() {}

    @SubscribeEvent public static void cue(EntityTickEvent.Post event){
        if(!(event.getEntity() instanceof ReiPig pig) || !pig.level().isClientSide)return;
        int cue=pig.takeBurgerCue();
        if(cue==0)return;
        var mc=Minecraft.getInstance();
        var manager=mc.getSoundManager();
        Voice previous=singers.remove(pig);
        if(previous!=null){previous.silence();manager.stop(previous);}
        if(cue==3 || mc.player==null || mc.level!=pig.level() || pig.isSilent() || !pig.isAlive()
                || mc.player.distanceToSqr(pig)>256 || ReiSoundControl.burgerGain()==0
                || mc.options.getSoundSourceVolume(SoundSource.NEUTRAL)<=0
                || mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0)return;
        prune(mc);
        if(singers.size()>=MAX_VOICES){
            // Entity cues carry no holder ID. Prefer voices nearest this listener,
            // regardless of the order in which nearby players' cues arrived.
            double farthest=mc.player.distanceToSqr(pig);
            ReiPig victim=null;
            for(ReiPig singer:singers.keySet()){
                double distance=mc.player.distanceToSqr(singer);
                if(distance>farthest){farthest=distance;victim=singer;}
            }
            if(victim==null)return;
            Voice displaced=singers.remove(victim);
            displaced.silence();manager.stop(displaced);
        }
        Voice voice=new Voice(pig,cue==2);
        singers.put(pig,voice);
        manager.play(voice);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){
        singers.values().forEach(Voice::silence);
        singers.clear();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(singers.isEmpty())return;
        var mc=Minecraft.getInstance();
        if(!mc.isPaused())prune(mc);
    }
    private static void prune(Minecraft mc){
        var manager=mc.getSoundManager();
        singers.entrySet().removeIf(e->{
            Voice voice=e.getValue();
            ReiPig pig=e.getKey();
            if(voice.isStopped() || mc.player==null || mc.level!=pig.level()
                    || !pig.isAlive() || pig.isRemoved() || pig.isSilent()
                    || mc.player.distanceToSqr(pig)>256 || !manager.isActive(voice)){
                voice.silence();manager.stop(voice);return true;
            }
            return false;
        });
    }
    static final class Voice extends AbstractTickableSoundInstance {
        private final ReiPig pig;
        Voice(ReiPig pig,boolean ending){
            super(ending?KuonReiMod.BURGER_END.get():pig.isBaby()?KuonReiMod.BABY_BURGER.get():KuonReiMod.BURGER_VOICE.get(),
                SoundSource.NEUTRAL,SoundInstance.createUnseededRandom());
            this.pig=pig;
            looping=false;delay=0;
            pitch=1.0f+(Math.floorMod(pig.getUUID().hashCode(),9)-4)*.0025f;
            tick();
        }
        void silence(){stop();}
        @Override public void tick(){
            if(!pig.isAlive() || pig.isRemoved() || pig.isSilent() || ReiSoundControl.burgerGain()==0){stop();return;}
            x=pig.getX();y=pig.getEyeY();z=pig.getZ();
            volume=.8f*ReiSoundControl.burgerGain()/(float)Math.sqrt(Math.max(1,singers.size()));
        }
    }
}
