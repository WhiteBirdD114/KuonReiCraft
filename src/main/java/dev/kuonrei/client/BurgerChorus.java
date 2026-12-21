package dev.kuonrei.client;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** The clients already know players' held stacks. No server scans or repeated sound packets. */
@EventBusSubscriber(modid=KuonReiMod.ID, value=Dist.CLIENT)
public final class BurgerChorus {
    private static final int MAX_VOICES=8;
    private static final Map<ReiPig, Voice> singers=new HashMap<>();
    private static int ticks, pauseTicks;
    static void pauseForEnding() {
        pauseTicks=60;
        clear();
    }
    private BurgerChorus() {}

    private static boolean holding(Player player) {
        return player.isAlive() && !player.isSpectator() && player.isHolding(KuonReiMod.BURGER.get());
    }
    private static boolean wantsBurger(ClientLevel level, ReiPig pig) {
        if (!pig.isAlive() || pig.isRemoved() || pig.isSilent() || pig.level()!=level) return false;
        for (Player player : level.players()) {
            if (player.distanceToSqr(pig)<=10*10 && holding(player)) return true;
        }
        return false;
    }
    private static void clear() {
        singers.values().forEach(Voice::silence);
        singers.clear();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){pauseTicks=0;clear();}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        ClientLevel level=mc.level;
        var listener=mc.player;
        if(level==null || listener==null || ReiSoundControl.burgerGain()==0
                || mc.options.getSoundSourceVolume(SoundSource.NEUTRAL)<=0
                || mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0){clear();return;}
        if(mc.isPaused())return;
        if(pauseTicks>0){pauseTicks--;return;}
        var manager=mc.getSoundManager();
        singers.entrySet().removeIf(e->{
            ReiPig pig=e.getKey(); Voice voice=e.getValue();
            if(voice.isStopped() || !manager.isActive(voice) || listener.distanceToSqr(pig)>16*16 || !wantsBurger(level,pig)){
                voice.silence();return true;
            }
            return false;
        });
        if(++ticks%4!=0 || singers.size()>=MAX_VOICES)return;
        boolean bait=false;
        for(Player p:level.players())if(listener.distanceToSqr(p)<=26*26 && holding(p)){bait=true;break;}
        if(!bait)return;
        var pigs=level.getEntitiesOfClass(ReiPig.class,listener.getBoundingBox().inflate(16),
            pig->!singers.containsKey(pig) && listener.distanceToSqr(pig)<=16*16 && wantsBurger(level,pig));

        // One new voice every 200 ms: deliberate overlapping, not eight identical waveforms.
        if(!pigs.isEmpty()){
            ReiPig pig=java.util.Collections.min(pigs, Comparator.comparingDouble(p->listener.distanceToSqr(p)));
            Voice voice=new Voice(pig);
            singers.put(pig,voice);
            manager.play(voice);
        }
    }
    static final class Voice extends AbstractTickableSoundInstance {
        private final ReiPig pig;
        Voice(ReiPig pig){
            super(KuonReiMod.BURGER_VOICE.get(),SoundSource.NEUTRAL,SoundInstance.createUnseededRandom());
            this.pig=pig;
            looping=true;delay=0;
            // Keep all ages within about 17 cents of the original recording.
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
