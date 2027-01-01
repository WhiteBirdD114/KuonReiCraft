package dev.kuonrei;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;

public final class MelonContent {
    public static final DeferredItem<Item> SODA = drink("muskmelon_soda", 5, .4f,
        MobEffects.MOVEMENT_SPEED, 30, ParticleTypes.BUBBLE_POP);
    public static final DeferredItem<Item> PIE = KuonReiMod.ITEMS.registerSimpleItem("muskmelon_pie",
        new Item.Properties().food(food(8, .6f).build()));
    public static final DeferredItem<Item> SPECIAL = drink("rei_melon_drink", 6, .6f,
        MobEffects.REGENERATION, 5, ParticleTypes.HAPPY_VILLAGER);
    public static final DeferredItem<Item> SLUSH = drink("haji_slush", 6, .5f,
        MobEffects.FIRE_RESISTANCE, 30, ParticleTypes.SNOWFLAKE);
    public static final DeferredItem<Item> SALAD = bowl("melon_jellyfish_salad", 8, .65f);
    public static final DeferredItem<Item> JELLY = bowl("melon_jellyfish_jelly", 6, .5f);
    public static final DeferredItem<Item> BOX = KuonReiMod.ITEMS.register("jellyfish_box",
        () -> new JellyfishBox(new Item.Properties()));

    private MelonContent() {}

    /** Initialize the entries before KuonReiMod attaches the shared ITEMS register. */
    public static void register(IEventBus bus) {
        // Invoking this method initializes the static entries. ITEMS belongs to KuonReiMod.
    }

    private static FoodProperties.Builder food(int nutrition, float saturation) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation);
    }

    private static DeferredItem<Item> drink(String id, int nutrition, float saturation,
            Holder<MobEffect> effect, int seconds, ParticleOptions particles) {
        return KuonReiMod.ITEMS.register(id, () -> new DrinkItem(new Item.Properties().stacksTo(16)
            .food(food(nutrition, saturation).alwaysEdible()
                .effect(() -> new MobEffectInstance(effect, seconds * 20, 0), 1f)
                .usingConvertsTo(Items.GLASS_BOTTLE).build()), particles));
    }

    private static DeferredItem<Item> bowl(String id, int nutrition, float saturation) {
        // Player.eat already returns exactly one empty container outside creative mode.
        return KuonReiMod.ITEMS.register(id, () -> new Item(new Item.Properties().stacksTo(8)
            .food(food(nutrition, saturation).usingConvertsTo(Items.BOWL).build())));
    }

    private static final class DrinkItem extends Item {
        private final ParticleOptions particles;

        private DrinkItem(Properties properties, ParticleOptions particles) {
            super(properties);
            this.particles = particles;
        }

        @Override public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.DRINK;
        }

        @Override public SoundEvent getDrinkingSound() {
            return SoundEvents.GENERIC_DRINK;
        }

        @Override public SoundEvent getEatingSound() {
            return getDrinkingSound();
        }

        @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
            if (level instanceof ServerLevel server && remaining > 0 && remaining <= 20 && remaining % 5 == 0) {
                Vec3 mouth = user.getEyePosition().add(user.getLookAngle().scale(.35)).add(0, -.15, 0);
                server.sendParticles(particles, mouth.x, mouth.y, mouth.z, 3, .11, .08, .11, .02);
            }
        }
    }

    private static final class JellyfishBox extends Item {
        private JellyfishBox(Properties properties) {
            super(properties);
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack box = player.getItemInHand(hand);
            if (player.isSpectator() || box.isEmpty()) return InteractionResultHolder.fail(box);
            if (player instanceof ServerPlayer serverPlayer) {
                ItemStack gift = switch (level.getRandom().nextInt(6)) {
                    case 0 -> new ItemStack(Items.MELON_SLICE, 2);
                    case 1 -> new ItemStack(Items.SUGAR, 2);
                    case 2 -> new ItemStack(Items.KELP, 3);
                    case 3 -> new ItemStack(Items.GLOW_INK_SAC);
                    case 4 -> new ItemStack(Items.COOKIE, 2);
                    default -> new ItemStack(KuonReiMod.WET.get());
                };
                // One box is spent per roll, including in creative mode.
                box.shrink(1);
                if (!serverPlayer.getInventory().add(gift)) serverPlayer.drop(gift, false);
                serverPlayer.awardStat(Stats.ITEM_USED.get(this));
                MelonProgress.award(serverPlayer, "box");
            }
            return InteractionResultHolder.sidedSuccess(box, level.isClientSide);
        }
    }
}
