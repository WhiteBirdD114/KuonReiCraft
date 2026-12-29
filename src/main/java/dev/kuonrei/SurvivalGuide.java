package dev.kuonrei;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.WeakHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** A vanilla written book; only the bundled guide's stack has these components. */
@EventBusSubscriber(modid = KuonReiMod.ID)
public final class SurvivalGuide {
    private static final String RECEIVED = KuonReiMod.ID + ":survival_guide_received";
    private static final String RECIPE = "/data/kuonreicraft/recipe/survival_guide.json";

    private static final String MARKER = KuonReiMod.ID + ":survival_guide";
    private static final String NEXT = KuonReiMod.ID + ":guide_reissue_after";
    private static final int REISSUE_DELAY = 60 * 20;
    private static final WeakHashMap<ServerPlayer, Boolean> NOTIFIED = new WeakHashMap<>();
    private SurvivalGuide() {}

    // Also recognise copies made by vanilla book cloning, which may omit custom_data.
    public static boolean matches(CustomData data, WrittenBookContent book) {
        if (data != null && data.contains(MARKER)) return true;
        return book != null && "KuonReiCraft".equals(book.author()) && "澪拒离生存指南".equals(book.title().raw());
    }

    private static boolean isGuide(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && matches(stack.get(DataComponents.CUSTOM_DATA),
            stack.get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("kuonreicraft")
            .then(Commands.literal("guide").executes(ctx -> deliver(ctx.getSource().getPlayerOrException(), true))));
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) deliver(player, false);
    }

    @SubscribeEvent public static void retry(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % 20 == 0)
            deliver(player, false);
    }

    private static int notice(ServerPlayer player,String key,Object... args) {
        player.displayClientMessage(Component.translatable("guide.kuonreicraft." + key, args), true);
        return 0;
    }

    private static int deliver(ServerPlayer player, boolean manual) {
        if (player.isFakePlayer() || player.isRemoved() || (!manual && !ReiBalance.giveSurvivalGuide())) return 0;
        if (player.isSpectator() || !player.isAlive()) return manual ? notice(player,"unavailable") : 0;
        var data = player.getPersistentData();
        var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!manual && persisted.getBoolean(RECEIVED)) return 0;
        var inventory = player.getInventory();
        if (inventory.contains(SurvivalGuide::isGuide) || isGuide(player.containerMenu.getCarried())) {
            persisted.putBoolean(RECEIVED, true);
            data.put(Player.PERSISTED_NBT_TAG, persisted);
            NOTIFIED.remove(player);
            return manual ? notice(player,"already") : 0;
        }
        long now = player.serverLevel().getServer().overworld().getGameTime();
        long wait = persisted.getLong(NEXT) - now;
        if (manual && wait > 0) return notice(player, "cooldown", (wait+19)/20);
        int slot = inventory.getFreeSlot();
        if (slot < 0) {
            if (manual) return notice(player,"full");
            if (NOTIFIED.put(player, true) == null) notice(player,"pending");
            return 0;
        }
        inventory.setItem(slot, create());
        inventory.setChanged();
        persisted.putBoolean(RECEIVED, true);
        if (manual) persisted.putLong(NEXT, now + REISSUE_DELAY);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        NOTIFIED.remove(player);
        if (manual) notice(player,"issued");
        return 1;
    }

    /** Returns a fresh original of the bundled guide. Call after Minecraft item bootstrap. */
    public static ItemStack create() {
        return Template.STACK.copy();
    }

    private static ItemStack readBundledResult() {
        // Share the exact component payload with the recipe without consulting the active datapack set.
        try (var stream = SurvivalGuide.class.getResourceAsStream(RECIPE)) {
            if (stream == null) throw new IOException("Missing resource " + RECIPE);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            var result = JsonParser.parseReader(reader).getAsJsonObject().get("result");
            var ops = RegistryOps.create(JsonOps.INSTANCE,
                    RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            return ItemStack.CODEC.parse(ops, result).getOrThrow();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Cannot load the bundled survival guide: " + RECIPE, exception);
        }
    }

    private static final class Template {
        private static final ItemStack STACK = readBundledResult();
    }
}
