package dev.kuonrei;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

public final class BeanContent {
    public static final DeferredItem<AwkwardBallItem> CONCENTRATED_BEAN = KuonReiMod.ITEMS.register(
        "concentrated_bean", () -> new AwkwardBallItem(new Item.Properties().stacksTo(32)));
    public static final DeferredBlock<Block> BEAN_BLOCK = KuonReiMod.BLOCKS.register(
        "bean_block", () -> new BeanBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.6f).sound(SoundType.WET_SPONGE)));
    public static final DeferredItem<BlockItem> BEAN_BLOCK_ITEM = KuonReiMod.ITEMS.register(
        "bean_block", () -> new BlockItem(BEAN_BLOCK.get(), new Item.Properties()));
    public static final DeferredItem<Item> BEAN_BOTTLE = KuonReiMod.ITEMS.register(
        "bean_bottle", () -> new Item(new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE)));
    public static final DeferredItem<Item> BEAN_LAUNCHER = KuonReiMod.ITEMS.register(
        "bean_launcher", () -> new BeanLauncher(new Item.Properties().durability(384)));

    private BeanContent() {}

    /** Call before the shared deferred registers are attached by KuonReiMod. */
    public static void register(IEventBus bus) {
        // These are game-bus events; KuonReiMod attaches the shared registers to the mod bus.
        NeoForge.EVENT_BUS.addListener(BeanContent::registerBrewing);
        NeoForge.EVENT_BUS.addListener(BeanContent::refreshStandingPlayer);
    }

    private static void registerBrewing(RegisterBrewingRecipesEvent event) {
        event.getBuilder().addMix(Potions.WATER, BEAN_BOTTLE.get(), Potions.WEAKNESS);
    }

    private static void refreshStandingPlayer(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        // A stationary player need not generate movement that calls Block.stepOn.
        if (!player.level().isClientSide && player.onGround() && player.tickCount % 5 == 0
                && player.isAlive() && !player.isSpectator() && player.getBlockStateOn().is(BEAN_BLOCK.get())) {
            applyContactWeakness(player);
        }
    }

    private static void applyContactWeakness(LivingEntity living) {
        MobEffectInstance weakness = living.getEffect(MobEffects.WEAKNESS);
        // Refresh near expiry rather than broadcasting a new effect packet every step.
        if (weakness == null || (weakness.getAmplifier() == 0 && weakness.endsWithin(10))) {
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, true, false, true));
        }
    }

    private static final class BeanBlock extends Block {
        private BeanBlock(Properties properties) { super(properties); }

        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
            super.stepOn(level, pos, state, entity);
            if (level.isClientSide || !(entity instanceof LivingEntity living)
                    || !living.isAlive() || living.isSpectator()) return;
            applyContactWeakness(living);
        }
    }

    public static boolean isEightShot(ItemStack stack) {
        if (!stack.is(BEAN_LAUNCHER.get())) return false;
        Component name=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        return name!=null && "八云啥实力".equals(name.getString());
    }

    private static final class BeanLauncher extends Item {
        private static final int USE_TICKS = 72_000;
        private static final int SHOT_INTERVAL = 4;
        // The rate limit belongs to the player, not a stack or a press/release cycle.
        private final java.util.Map<Player,Long> nextShot = new java.util.WeakHashMap<>();

        private BeanLauncher(Properties properties) { super(properties); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack launcher = player.getItemInHand(hand);
            if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(launcher);
            if (isEightShot(launcher)) return volley(level,player,hand,launcher);
            if (!player.hasInfiniteMaterials() && findAmmo(player).isEmpty()) {
                SayoriFeedback.action(player,"empty");
                return InteractionResultHolder.fail(launcher);
            }
            player.startUsingItem(hand);
            // Fire on the press, not when the button is released. Respect canceled use events.
            if (level instanceof ServerLevel server && player.isUsingItem() && player.getUsedItemHand()==hand)
                fire(server,player,launcher);
            return InteractionResultHolder.consume(launcher);
        }

        @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return USE_TICKS; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }


        @Override public void onUseTick(Level level, LivingEntity user, ItemStack launcher, int remaining) {
            if (!(level instanceof ServerLevel server) || !(user instanceof Player player) || player.isSpectator()) return;
            fire(server,player,launcher);
        }

        private void fire(ServerLevel server, Player player, ItemStack launcher) {
            long now=server.getGameTime();
            if (now<nextShot.getOrDefault(player,Long.MIN_VALUE) || player.getCooldowns().isOnCooldown(this)) return;

            boolean infinite = player.hasInfiniteMaterials();
            ItemStack ammo = findAmmo(player);
            if (ammo.isEmpty()) {
                if (!infinite) {
                    player.stopUsingItem();
                    return;
                }
                ammo = KuonReiMod.AWKWARD_BALL.get().getDefaultInstance();
            }

            AwkwardBall ball = new AwkwardBall(server, player);
            ball.setItem(ammo);
            ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.75f, 1);
            if (!server.addFreshEntity(ball)) return;
            nextShot.put(player,now+SHOT_INTERVAL);

            server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS, 0.45f, 0.82f + server.getRandom().nextFloat() * 0.18f);
            player.awardStat(Stats.ITEM_USED.get(this));
            if (!infinite) {
                ammo.shrink(1);
                player.getInventory().setChanged();
                launcher.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
                if (launcher.isEmpty()) player.stopUsingItem();
            }
        }

        private InteractionResultHolder<ItemStack> volley(Level level,Player player,InteractionHand hand,ItemStack launcher) {
            if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(launcher);
            boolean creative=player.hasInfiniteMaterials();
            // Keep references to each real slot once. Offhand ammunition is used first.
            var slots=new java.util.ArrayList<ItemStack>();
            if (isAmmo(player.getOffhandItem())) slots.add(player.getOffhandItem());
            for (ItemStack ammo:player.getInventory().items) if (isAmmo(ammo)) slots.add(ammo);
            if (!creative) {
                if (launcher.getMaxDamage()-launcher.getDamageValue()<8) {
                    if (!level.isClientSide) SayoriFeedback.action(player,"durability");
                    return InteractionResultHolder.fail(launcher);
                }
                int ammoCount=slots.stream().mapToInt(ItemStack::getCount).sum();
                if (ammoCount<8) {
                    if (!level.isClientSide) SayoriFeedback.action(player,"ammo",ammoCount);
                    return InteractionResultHolder.fail(launcher);
                }
            }
            if (level instanceof ServerLevel server) {
                if (slots.isEmpty()) slots.add(KuonReiMod.AWKWARD_BALL.get().getDefaultInstance());
                int slot=0, fired=0;
                for (int i=0;i<8;i++) {
                    ItemStack ammo=slots.get(slot);
                    AwkwardBall ball=new AwkwardBall(server,player);
                    ball.setItem(ammo.copyWithCount(1));
                    ball.shootFromRotation(player,player.getXRot(),player.getYRot()+(i-3.5f)*6f,0,1.75f,.45f);
                    if (!server.addFreshEntity(ball)) continue;
                    fired++;
                    if (!creative) {
                        ammo.shrink(1);
                        if (ammo.isEmpty()) slot++;
                    }
                }
                if (fired==0) return InteractionResultHolder.fail(launcher);
                if (!creative) {
                    launcher.hurtAndBreak(fired,player,LivingEntity.getSlotForHand(hand));
                    player.getInventory().setChanged();
                }
                var muzzle=player.getEyePosition().add(player.getLookAngle().scale(.75));
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,muzzle.x,muzzle.y,muzzle.z,8,.18,.12,.18,.04);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES,muzzle.x,muzzle.y,muzzle.z,6,.22,.13,.22,.05);
                server.playSound(null,player.blockPosition(),SoundEvents.SNOWBALL_THROW,SoundSource.PLAYERS,.7f,.8f);
                player.awardStat(Stats.ITEM_USED.get(this));
                player.getCooldowns().addCooldown(this,40);
            }
            return InteractionResultHolder.sidedSuccess(launcher,level.isClientSide);
        }

        private static ItemStack findAmmo(Player player) {
            ItemStack offhand = player.getOffhandItem();
            if (isAmmo(offhand)) return offhand;
            ItemStack mainHand = player.getMainHandItem();
            if (isAmmo(mainHand)) return mainHand;
            Inventory inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); ++i) {
                ItemStack stack = inventory.getItem(i);
                if (isAmmo(stack)) return stack;
            }
            return ItemStack.EMPTY;
        }

        private static boolean isAmmo(ItemStack stack) {
            return stack.is(KuonReiMod.AWKWARD_BALL.get()) || stack.is(CONCENTRATED_BEAN.get());
        }
    }
}
