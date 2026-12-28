package dev.kuonrei;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = KuonReiMod.ID)
public final class SayoriProgress {
    private static final String MAID_MOD = "touhou_little_maid";
    private static final ResourceLocation MAID_TYPE = ResourceLocation.fromNamespaceAndPath(MAID_MOD, "maid");
    private static final String LILY_WHITE = MAID_MOD + ":lily_white";
    private static final double ENCOUNTER_RANGE = 16;
    private static final Map<ServerPlayer, BookUse> BOOK_USES = new WeakHashMap<>();

    // Touhou Little Maid 1.21's EntityMaid#getModelId, resolved only for its registered entity type.
    private static final ClassValue<Optional<Method>> MAID_MODEL_GETTER = new ClassValue<>() {
        @Override protected Optional<Method> computeValue(Class<?> type) {
            try {
                return Optional.of(type.getMethod("getModelId"));
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return Optional.empty();
            }
        }
    };

    private SayoriProgress() {}

    /** Grants a Sayori branch advancement by its short ID (for example, "meter"). */
    public static void grant(ServerPlayer player, String id) {
        if (eligible(player)) award(player, id);
    }

    private static boolean eligible(ServerPlayer player) {
        return !player.isFakePlayer() && !player.isSpectator();
    }

    private static AdvancementHolder advancement(ServerPlayer player, String id) {
        return player.server.getAdvancements().get(
            ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei/sayori/" + id));
    }

    private static boolean award(ServerPlayer player, String id) {
        var holder = advancement(player, id);
        return holder != null && player.getAdvancements().award(holder, "trigger");
    }

    private static boolean pending(ServerPlayer player, String id) {
        var holder = advancement(player, id);
        return holder != null && !player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    @SubscribeEvent
    public static void observe(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BOOK_USES.remove(player);
        if (!eligible(player) || !player.isAlive() || (player.tickCount + player.getId()) % 10 != 0) return;

        if (pending(player, "junior") && player.getInventory().contains(stack -> stack.is(SayoriContent.JUNIOR.get()))) {
            grant(player, "junior");
        }

        var level = player.serverLevel();
        var area = player.getBoundingBox().inflate(ENCOUNTER_RANGE);
        boolean meet = pending(player, "meet");
        boolean crossover = ModList.get().isLoaded(MAID_MOD) && pending(player, "maid");
        if (!meet && !crossover) return;
        var guests = level.getEntitiesOfClass(YakumoSayori.class, area, m -> canSee(player, m));
        if (guests.isEmpty()) return;
        if (meet) grant(player, "meet");
        if (!crossover) return;
        for (var maid : level.getEntitiesOfClass(TamableAnimal.class, area,
                mob -> MAID_TYPE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))
                    && canSee(player, mob) && isLilyWhite(mob))) {
            for (var guest : guests) {
                if (guest.distanceToSqr(maid)>36 || !guest.hasLineOfSight(maid)) continue;
                if (award(player, "maid")) {
                    long now=level.getGameTime();
                    String key="kuonreicraft:question_until";
                    if (now>=guest.getPersistentData().getLong(key)) {
                        guest.getPersistentData().putLong(key, now+60);
                        level.addFreshEntity(new QuestionMark(level, maid));
                        level.addFreshEntity(new QuestionMark(level, guest));
                    }
                }
                return;
            }
        }
    }

    private static boolean canSee(ServerPlayer player, TamableAnimal mob) {
        return mob.isAlive() && !mob.isInvisibleTo(player)
            && player.distanceToSqr(mob) <= ENCOUNTER_RANGE * ENCOUNTER_RANGE && player.hasLineOfSight(mob);
    }

    private static boolean isLilyWhite(TamableAnimal maid) {
        var getter = MAID_MODEL_GETTER.get(maid.getClass());
        if (getter.isEmpty()) return false;
        try {
            return LILY_WHITE.equals(getter.get().invoke(maid));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private record BookUse(InteractionHand hand, ItemStack stack) {}

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void trackHandBook(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BOOK_USES.remove(player);
        var stack = event.getItemStack();
        if (!event.isCanceled() && eligible(player) && readableArticle(stack) && pending(player, "read")) {
            BOOK_USES.put(player, new BookUse(event.getHand(), stack));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void handBookOpened(StatAwardEvent event) {
        // WrittenBookItem increments this only after openItemGui sends the open-book packet.
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getStat().getType() != Stats.ITEM_USED || event.getStat().getValue() != Items.WRITTEN_BOOK) return;
        var use = BOOK_USES.remove(player);
        if (use != null && player.getItemInHand(use.hand()) == use.stack() && readableArticle(use.stack())
                && event.getValue() > player.getStats().getValue(event.getStat())) {
            grant(player, "read");
        }
    }

    @SubscribeEvent
    public static void lecternOpened(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getContainer() instanceof LecternMenu menu
                && readableArticle(menu.getBook())) {
            grant(player, "read");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void lecternChanged(VanillaGameEvent event) {
        // LecternBlock emits this with the placing player after it stores the book and sets HAS_BOOK.
        // Opening a lectern, or a canceled/denied right-click, does not emit it.
        if (event.getVanillaEvent() != GameEvent.BLOCK_CHANGE || !(event.getCause() instanceof ServerPlayer player)
                || !(event.getLevel() instanceof ServerLevel level)) return;
        var affected = event.getContext().affectedState();
        if (affected == null || !affected.is(Blocks.LECTERN) || !affected.getValue(LecternBlock.HAS_BOOK)) return;
        var pos = BlockPos.containing(event.getEventPosition());
        var state = level.getBlockState(pos);
        if (state.is(Blocks.LECTERN) && state.getValue(LecternBlock.HAS_BOOK)
                && level.getBlockEntity(pos) instanceof LecternBlockEntity lectern
                && SayoriBook.isArticle(lectern.getBook())) {
            grant(player, "lectern");
        }
    }

    private static boolean readableArticle(ItemStack stack) {
        var content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return content != null && !content.pages().isEmpty() && SayoriBook.isArticle(stack);
    }

    /** A short-lived, vanilla-rendered question mark above the matching maid. */
    private static final class QuestionMark extends Display.TextDisplay {
        private final TamableAnimal maid;

        private QuestionMark(ServerLevel level, TamableAnimal maid) {
            super(EntityType.TEXT_DISPLAY, level);
            this.maid = maid;
            var style = new CompoundTag();
            style.putString("text", "{\"text\":\"?\",\"color\":\"gold\",\"bold\":true}");
            style.putString("alignment", "center");
            style.putString("billboard", "center");
            style.putBoolean("shadow", true);
            style.putInt("background", 0);
            readAdditionalSaveData(style);
            follow();
        }

        @Override public void tick() {
            super.tick();
            if (tickCount >= 32 || !maid.isAlive() || maid.level() != level()) discard();
            else follow();
        }

        private void follow() {
            setPos(maid.getX(), maid.getY() + maid.getBbHeight() + .26, maid.getZ());
        }

        @Override public boolean shouldBeSaved() { return false; }
    }
}
