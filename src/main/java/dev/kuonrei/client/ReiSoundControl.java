package dev.kuonrei.client;

import com.mojang.logging.LogUtils;
import dev.kuonrei.KuonReiMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;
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
    private static final String CHATTER_LABEL = "options.kuonreicraft.rei_chatter_volume";
    private static final String BURGER_LABEL = "options.kuonreicraft.burger_volume";
    private static final ResourceLocation ENDING = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "item.burger.end");
    private static final ResourceLocation BABY = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "item.burger.baby");
    private static final ResourceLocation BURGER = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "item.burger.voice");
    private static final ResourceLocation HURT = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "entity.rei_pig.hurt");
    private static final ResourceLocation DEATH = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "entity.rei_pig.death");
    private static final ResourceLocation CHATTER = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "entity.rei_pig.ambient");

    private ReiSoundControl() {}

    static float burgerGain() { return Settings.percent / 100f * (Settings.burger / 100f); }

    private static float gain(ResourceLocation id) {
        if (HURT.equals(id) || DEATH.equals(id)) return Settings.percent / 100f;
        if (BURGER.equals(id) || ENDING.equals(id) || BABY.equals(id)) return burgerGain();
        if (CHATTER.equals(id)) return Settings.chatter / 100f;
        return -1f;
    }

    @SubscribeEvent
    public static void addSlider(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof SoundOptionsScreen)) return;
        for (var listener : event.getListenersList()) {
            if (listener instanceof OptionsList list) {
                for (var slider : new OptionInstance<?>[]{VolumeOption.MAIN, VolumeOption.CHATTER_SLIDER, VolumeOption.BURGER_SLIDER}) {
                    if (list.findOption(slider) == null) list.addBig(slider);
                }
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
        float multiplier = gain(sound.getLocation());
        if (multiplier < 0) return;
        if (multiplier == 0) {
            event.setSound(null);
            return;
        }
        // Manually looped sounds may re-enter PlaySoundEvent with our previous wrapper.
        if (sound instanceof VolumeSound wrapped) sound = wrapped.original;
        if (multiplier == 1f) {
            event.setSound(sound);
        } else {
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
        if (gain(sound.getLocation()) == 0) {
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
        static final OptionInstance<Integer> MAIN = slider(LABEL, Settings.percent, next -> {
            Settings.percent = next;
            if (next == 0) stop(HURT, DEATH, BURGER, ENDING, BABY);
        });
        static final OptionInstance<Integer> CHATTER_SLIDER = slider(CHATTER_LABEL, Settings.chatter, next -> {
            Settings.chatter = next;
            if (next == 0) stop(CHATTER);
        });
        static final OptionInstance<Integer> BURGER_SLIDER = slider(BURGER_LABEL, Settings.burger, next -> {
            Settings.burger = next;
            if (next == 0) stop(BURGER, ENDING, BABY);
        });

        private static OptionInstance<Integer> slider(String key, int value, IntConsumer changed) {
            return new OptionInstance<>(key, OptionInstance.noTooltip(),
                (label, percent) -> Component.translatable("options.percent_value", label, percent),
                new OptionInstance.IntRange(0, 100), value, changed::accept);
        }

        private static void stop(ResourceLocation... ids) {
            SoundManager manager = Minecraft.getInstance().getSoundManager();
            for (ResourceLocation id : ids) manager.stop(id, null);
        }
    }

    private static final class Settings {
        private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("kuonreicraft-rei-volume.txt");
        private record Volumes(int percent, int chatter, int burger) {}
        private static final Volumes DEFAULTS = new Volumes(100, 100, 100);
        private static Volumes saved = load();
        private static volatile int percent = saved.percent(), chatter = saved.chatter(), burger = saved.burger();

        private static int percent(String value) {
            int percent = Integer.parseInt(value);
            if (percent < 0 || percent > 100) throw new NumberFormatException("Volume out of range");
            return percent;
        }

        private static Volumes load() {
            try {
                String[] values = Files.readString(FILE).trim().split("\\s+");
                if (values.length == 1) return new Volumes(percent(values[0]), 100, 100);
                if (values.length == 3) return new Volumes(percent(values[0]), percent(values[1]), percent(values[2]));
                throw new NumberFormatException("Expected one or three percentages");
            } catch (NoSuchFileException ignored) {
                // First run.
            } catch (IOException | NumberFormatException ex) {
                LOGGER.warn("Could not read Rei sound volume from {}; using 100%", FILE, ex);
            }
            return DEFAULTS;
        }

        private static synchronized void save() {
            Volumes value = new Volumes(percent, chatter, burger);
            if (value.equals(saved)) return;
            Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            try {
                Files.createDirectories(FILE.getParent());
                Files.writeString(temporary, value.percent()+"\n"+value.chatter()+"\n"+value.burger()+"\n");
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
                saved = value;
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
