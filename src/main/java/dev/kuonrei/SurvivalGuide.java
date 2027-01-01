package dev.kuonrei;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.Commands;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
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

    private static final String REVISION=KuonReiMod.ID + ":guide_revision";

    // Update just our content, not the stack: preserve custom names, count, copy generation and other mods’ data.
    private static boolean refresh(ItemStack stack) {
        if (!stack.is(Items.WRITTEN_BOOK)) return false;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
        var old=stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (old==null || !matches(data,old)) return false;
        // A matching title and author alone are not grounds to overwrite a player's own book.
        if (!data.contains(MARKER) && (old.pages().isEmpty() || old.pages().getFirst().raw().getSiblings().stream()
            .noneMatch(line -> line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tr
                && tr.getKey().equals("book.kuonreicraft.survival_guide.contents")))) return false;
        ItemStack template=Template.STACK;
        int current=template.get(DataComponents.CUSTOM_DATA).copyTag().getInt(REVISION);
        // Do not downgrade a guide brought back from a future version.
        int existing=data.copyTag().getInt(REVISION);
        if (existing>current) return false;
        if (existing==current && old.pages().size()==template.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().size()) return false;
        var fresh=template.get(DataComponents.WRITTEN_BOOK_CONTENT);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(fresh.title(),fresh.author(),
            old.generation(),fresh.pages(),true));
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{tag.putBoolean(MARKER,true);tag.putInt(REVISION,current);});
        return true;
    }

    private static void refreshInventory(ServerPlayer player) {
        if (player.isFakePlayer() || player.isRemoved()) return;
        var inventory=player.getInventory();
        boolean changed=false;
        for (int i=0;i<inventory.getContainerSize();i++) changed|=refresh(inventory.getItem(i));
        if(changed){inventory.setChanged();player.containerMenu.broadcastChanges();}
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void beforeRead(PlayerInteractEvent.RightClickItem event) {
        if(event.getEntity() instanceof ServerPlayer player && refresh(event.getItemStack())) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void lectern(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isFakePlayer() || player.isSpectator()
                || event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE) return;
        var level=player.serverLevel();var pos=event.getPos();
        if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LECTERN)) return;
        if (level.getBlockEntity(pos) instanceof LecternBlockEntity stand && refresh(stand.getBook())) {
            stand.setBook(stand.getBook(),player); // rebuild cached page count; restart at the new index
            level.updateNeighbourForOutputSignal(pos,stand.getBlockState().getBlock());
        }
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("kuonreicraft")
            .then(Commands.literal("guide").executes(ctx -> deliver(ctx.getSource().getPlayerOrException(), true))));
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { refreshInventory(player); deliver(player, false); }
    }

    @SubscribeEvent public static void retry(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % 20 == 0) {
            refreshInventory(player);
            deliver(player, false);
        }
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
