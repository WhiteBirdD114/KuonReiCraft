package dev.kuonrei;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class BurgerItem extends Item {
    // Server thread only. The same burger in the other hand keeps the chorus going.
    private static final Map<ServerPlayer, Hands> HANDS = new WeakHashMap<>();
    private static final class Hands {
        boolean holding;
        long nextEnding;
    }
    public BurgerItem(Properties properties) { super(properties); }

    static void playQuote(LivingEntity speaker) { play(speaker, KuonReiMod.BURGER_VOICE.get()); }
    private static void play(LivingEntity speaker, SoundEvent sound) {
        if (!speaker.level().isClientSide && !speaker.isSilent()) {
            speaker.level().playSound(null, speaker.getX(), speaker.getY(), speaker.getZ(),
                sound, speaker.getSoundSource(), .85f, 1.0f);
        }
    }
    private static void ending(ServerPlayer player, Hands state) {
        long now = player.level().getGameTime();
        if (now < state.nextEnding) return;
        state.nextEnding = now + 60;
        play(player, KuonReiMod.BURGER_END.get());
    }
    static void trackHands(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isAlive() || player.isSpectator() || player.isRemoved()) {
            HANDS.remove(player);
            return;
        }
        if (player.isHolding(KuonReiMod.BURGER.get())) {
            HANDS.computeIfAbsent(player, key -> new Hands()).holding = true;
        } else {
            Hands state = HANDS.get(player);
            if (state == null) return;
            if (state.holding) ending(player, state);
            state.holding = false;
            if (player.level().getGameTime() >= state.nextEnding) HANDS.remove(player);
        }
    }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
        ItemStack result = super.finishUsingItem(stack, level, eater);
        if (eater instanceof ServerPlayer player) {
            Hands state = HANDS.computeIfAbsent(player, key -> new Hands());
            state.holding = false; // consuming the final burger must not also trigger a hand-change line
            ending(player, state);
        }
        return result;
    }
}
