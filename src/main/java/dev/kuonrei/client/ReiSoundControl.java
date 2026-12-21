package dev.kuonrei.client;

import com.mojang.logging.LogUtils;
import dev.kuonrei.KuonReiMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.client.event.sound.SoundEvent.SoundSourceEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.slf4j.Logger;

@EventBusSubscriber(modid = KuonReiMod.ID, value = Dist.CLIENT)
public final class ReiSoundControl {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String LABEL = "options.kuonreicraft.sao_volume";
    private static final ResourceLocation ENDING = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "item.burger.end");
    private static final ResourceLocation BURGER = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "item.burger.voice");
    private static final ResourceLocation HURT = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "entity.rei_pig.hurt");
    private static final ResourceLocation DEATH = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "entity.rei_pig.death");

    private ReiSoundControl() {}

    static float burgerGain() { return Settings.percent / 100f; }

    @SubscribeEvent
    public static void addSlider(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof SoundOptionsScreen)) return;
        for (var listener : event.getListenersList()) {
            if (listener instanceof OptionsList list) {
                if (list.findOption(VolumeOption.SLIDER) == null) list.addBig(VolumeOption.SLIDER);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void closeOptions(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof SoundOptionsScreen) Settings.save();
    }

    @SubscribeEvent
    public static void shutdown(GameShuttingDownEvent event) {
        Settings.save();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void playSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        // Moving chorus instances apply the slider live and must retain their identity.
        if (sound instanceof BurgerChorus.Voice) return;
        if (sound == null) return;
        ResourceLocation id = sound.getLocation();
        if (!HURT.equals(id) && !DEATH.equals(id) && !BURGER.equals(id) && !ENDING.equals(id)) return;
        if (ENDING.equals(id)) {
            var mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.distanceToSqr(sound.getX(),sound.getY(),sound.getZ()) <= 16*16) {
                BurgerChorus.pauseForEnding();
                mc.getSoundManager().stop(BURGER, null);
            }
        }
        int percent = Settings.percent;
        if (percent == 0) {
            event.setSound(null);
            return;
        }
        // Manually looped sounds may re-enter PlaySoundEvent with our previous wrapper.
        if (sound instanceof VolumeSound wrapped) sound = wrapped.original;
        if (percent == 100) {
            event.setSound(sound);
        } else {
            float multiplier = percent / 100.0F;
            event.setSound(sound instanceof TickableSoundInstance tickable
                    ? new TickableVolumeSound(tickable, multiplier) : new VolumeSound(sound, multiplier));
        }
    }

    @SubscribeEvent
    public static void staticChannel(PlaySoundSourceEvent event) {
        applyInitialGain(event);
    }

    @SubscribeEvent
    public static void streamingChannel(PlayStreamingSourceEvent event) {
        applyInitialGain(event);
    }

    private static void applyInitialGain(SoundSourceEvent event) {
        if (!(event.getSound() instanceof VolumeSound sound)) return;
        if (Settings.percent == 0) {
            event.getChannel().stop();
            return;
        }
        SoundSource source = sound.getSource();
        float category = source == null || source == SoundSource.MASTER ? 1.0F
                : Minecraft.getInstance().options.getSoundSourceVolume(source);
        event.getChannel().setVolume(Mth.clamp(sound.initialVolume * sound.multiplier * category, 0.0F, 1.0F));
    }

    // Lazily created on the first visit to sound options, after config paths are ready.
    private static final class VolumeOption {
        static final OptionInstance<Integer> SLIDER = new OptionInstance<>(LABEL,
            OptionInstance.noTooltip(), (label, value) -> Component.translatable("options.percent_value", label, value),
            new OptionInstance.IntRange(0, 100), Settings.percent, next -> {
                Settings.percent = next;
                if (next == 0) {
                    SoundManager manager = Minecraft.getInstance().getSoundManager();
                    manager.stop(HURT, null);
                    manager.stop(DEATH, null);
                    manager.stop(BURGER, null);
                    manager.stop(ENDING, null);
                }
            });
    }

    private static final class Settings {
        private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("kuonreicraft-rei-volume.txt");
        private static volatile int percent = load();
        private static int savedPercent = percent;

        private static int load() {
            try {
                int value = Integer.parseInt(Files.readString(FILE).trim());
                if (value >= 0 && value <= 100) return value;
                LOGGER.warn("Out-of-range Rei sound volume in {}; using 100%", FILE);
            } catch (NoSuchFileException ignored) {
                // First run.
            } catch (IOException | NumberFormatException ex) {
                LOGGER.warn("Could not read Rei sound volume from {}; using 100%", FILE, ex);
            }
            return 100;
        }

        private static synchronized void save() {
            int value = percent;
            if (value == savedPercent) return;
            Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            try {
                Files.createDirectories(FILE.getParent());
                Files.writeString(temporary, value + "\n");
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
                savedPercent = value;
            } catch (IOException ex) {
                LOGGER.warn("Could not save Rei sound volume to {}", FILE, ex);
            }
        }
    }

    private static class VolumeSound implements SoundInstance {
        private final SoundInstance original;
        private final float multiplier;
        private boolean firstVolumeQuery = true;
        private volatile float initialVolume;

        private VolumeSound(SoundInstance original, float multiplier) {
            this.original = original;
            this.multiplier = multiplier;
        }

        @Override
        public float getVolume() {
            float volume = original.getVolume();
            if (firstVolumeQuery) {
                // SoundEngine also uses the first sample to compute its attenuation radius.
                firstVolumeQuery = false;
                initialVolume = volume;
                return volume;
            }
            return volume * multiplier;
        }

        @Override public ResourceLocation getLocation() { return original.getLocation(); }
        @Override public WeighedSoundEvents resolve(SoundManager manager) { return original.resolve(manager); }
        @Override public Sound getSound() { return original.getSound(); }
        @Override public SoundSource getSource() { return original.getSource(); }
        @Override public boolean isLooping() { return original.isLooping(); }
        @Override public boolean isRelative() { return original.isRelative(); }
        @Override public int getDelay() { return original.getDelay(); }
        @Override public float getPitch() { return original.getPitch(); }
        @Override public double getX() { return original.getX(); }
        @Override public double getY() { return original.getY(); }
        @Override public double getZ() { return original.getZ(); }
        @Override public Attenuation getAttenuation() { return original.getAttenuation(); }
        @Override public boolean canStartSilent() { return original.canStartSilent(); }
        @Override public boolean canPlaySound() { return original.canPlaySound(); }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop) {
            return original.getStream(library, sound, loop);
        }
    }

    private static final class TickableVolumeSound extends VolumeSound implements TickableSoundInstance {
        private final TickableSoundInstance tickable;

        private TickableVolumeSound(TickableSoundInstance tickable, float multiplier) {
            super(tickable, multiplier);
            this.tickable = tickable;
        }

        @Override public void tick() { tickable.tick(); }
        @Override public boolean isStopped() { return tickable.isStopped(); }
    }
}
