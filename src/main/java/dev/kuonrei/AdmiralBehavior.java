package dev.kuonrei;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Server-side state belongs to the jellyfish, not to a player or a particular spelling of its name. */
final class AdmiralBehavior {
    private static final int DRY_MINUTE = 20 * 60;
    private long nextGift, nextDrink, nextMeal, nextVisit;
    private int dryTicks, focusTicks;
    private Entity focus;
    private double angle;

    void save(CompoundTag tag) {
        if (nextGift > 0) tag.putLong("AdmiralGiftAt", nextGift);
        if (nextDrink > 0) tag.putLong("AdmiralDrinkAt", nextDrink);
        if (nextMeal > 0) tag.putLong("AdmiralMealAt", nextMeal);
        if (nextVisit > 0) tag.putLong("AdmiralVisitAt", nextVisit);
        if (dryTicks > 0) tag.putInt("AdmiralDryTicks", dryTicks);
    }

    void load(CompoundTag tag) {
        stop();
        nextGift = tag.getLong("AdmiralGiftAt");
        nextDrink = tag.getLong("AdmiralDrinkAt");
        nextMeal = tag.getLong("AdmiralMealAt");
        nextVisit = tag.getLong("AdmiralVisitAt");
        dryTicks = Mth.clamp(tag.getInt("AdmiralDryTicks"), 0, DRY_MINUTE);
    }

    void stop() {
        focus = null;
        dryTicks = 0;
    }

    boolean drink(long now) {
        if (now < nextDrink) return false;
        nextDrink = now + 40;
        return true;
    }

    void gift(Jellyfish jelly, ServerPlayer player, ItemStack stack) {
        long now = jelly.level().getGameTime();
        if (now < nextGift) return;
        nextGift = now + 20 * 60;
        stack.consume(1, player);
        int roll = jelly.getRandom().nextInt(100);
        ItemStack gift = roll < 3 ? new ItemStack(MelonContent.BOX.get())
            : roll < 35 ? new ItemStack(KuonReiMod.BURGER.get())
            : new ItemStack(KuonReiMod.AWKWARD_BALL.get(), 1 + jelly.getRandom().nextInt(3));
        player.getInventory().placeItemBackInInventory(gift);
        jelly.playSound(SoundEvents.ITEM_PICKUP, .8f, 1.25f);
        sparkle(jelly, player.serverLevel(), 9);
        MelonProgress.award(player, "gift");
    }

    boolean watchMeal(Jellyfish jelly, ReiPig pig, ServerLevel world) {
        long now = world.getGameTime();
        if (now < nextMeal) return false;
        nextMeal = now + 100;
        focus = pig;
        focusTicks = 60;
        for (ServerPlayer player : world.players()) {
            if (sees(player, jelly) && sees(player, pig)) MelonProgress.award(player, "chewing");
        }
        return true;
    }

    private static boolean sees(ServerPlayer player, Entity target) {
        return player.isAlive() && !player.isSpectator() && !player.isFakePlayer()
            && player.distanceToSqr(target) <= 256 && !target.isInvisibleTo(player) && player.hasLineOfSight(target);
    }

    private static void sparkle(Jellyfish jelly, ServerLevel world, int count) {
        world.sendParticles(ParticleTypes.WAX_ON, jelly.getX(), jelly.getY(.9), jelly.getZ(), count, .26, .18, .26, .03);
        world.sendParticles(jelly.isDryAdmiral() ? ParticleTypes.BUBBLE_POP : ParticleTypes.BUBBLE,
            jelly.getX(), jelly.getY(.5), jelly.getZ(), count, .25, .25, .25, .025);
    }

    void tick(Jellyfish jelly, ServerLevel world) {
        dryTicks = jelly.isDryAdmiral() ? Math.min(DRY_MINUTE, dryTicks + 1) : 0;
        if (focus != null && (--focusTicks <= 0 || !focus.isAlive() || focus.level() != world
                || jelly.distanceToSqr(focus) > 100)) focus = null;
        int phase = jelly.tickCount + jelly.getId();
        if (phase % 12 == 0 && !jelly.isInvisible()) sparkle(jelly, world, 1);
        if (phase % 20 != 0) return;

        var area = jelly.getBoundingBox().inflate(8);
        var guests = world.getEntitiesOfClass(YakumoSayori.class, area,
            s -> s.isAlive() && jelly.distanceToSqr(s) <= 64 && jelly.hasLineOfSight(s));
        var pigs = guests.isEmpty() ? List.<ReiPig>of() : world.getEntitiesOfClass(ReiPig.class, area,
            p -> p.isAlive() && jelly.distanceToSqr(p) <= 64 && jelly.hasLineOfSight(p));
        for (ServerPlayer player : world.players()) {
            if (!sees(player, jelly)) continue;
            MelonProgress.award(player, "admiral");
            if (dryTicks == DRY_MINUTE) MelonProgress.award(player, "dry_minute");
            if (!pigs.isEmpty() && guests.stream().anyMatch(s -> sees(player, s))
                    && pigs.stream().anyMatch(p -> sees(player, p))) MelonProgress.award(player, "trio");
        }

        if (focus != null || jelly.isNoAi() || jelly.isPassenger()) return;
        long now = world.getGameTime();
        if (now >= nextVisit && !guests.isEmpty() && jelly.getRandom().nextInt(8) == 0) {
            for (YakumoSayori guest : guests) {
                if (guest.busyWriting() || guest.isPassenger() || guest.distanceToSqr(jelly) > 16) continue;
                var data = guest.getPersistentData();
                if (now < data.getLong("kuonreicraft:question_until")) continue;
                nextVisit = now + 600;
                data.putLong("kuonreicraft:question_until", now + 100);
                guest.restBriefly();
                SayoriFeedback.bubble(guest, "question");
                SayoriFeedback.bubble(jelly, "question");
                focus = guest;
                focusTicks = 60;
                angle = Math.atan2(jelly.getZ() - guest.getZ(), jelly.getX() - guest.getX());
                return;
            }
        }
        // A whole melon can lure the admiral without consuming the fruit.
        for (ServerPlayer player : world.players()) {
            if (player.distanceToSqr(jelly) <= 36 && player.isHolding(MelonFarm::isFruit) && sees(player, jelly)) {
                focus = player;
                focusTicks = 20;
                break;
            }
        }
    }

    Vec3 steer(Jellyfish jelly, Vec3 fallback) {
        if (focus == null || !focus.isAlive() || focus.level() != jelly.level()) return fallback;
        Vec3 target = focus.position().add(0, .7, 0);
        if (focus instanceof YakumoSayori) {
            angle += .105;
            target = target.add(1.25 * Math.cos(angle), 0, 1.25 * Math.sin(angle));
        } else if (jelly.distanceToSqr(focus) < 2.25) {
            jelly.getLookControl().setLookAt(focus, 30, 30);
            return Vec3.ZERO;
        }
        Vec3 delta = target.subtract(jelly.position());
        return delta.scale(Math.min(.35, .16 / Math.max(.01, delta.length())));
    }

    Vec3 hover(Jellyfish jelly) {
        // Probe the actual foot box (including stairs and slabs), not the world surface above a cave.
        double gap = -Entity.collideBoundingBox(jelly, new Vec3(0, -2, 0), jelly.getBoundingBox(),
            jelly.level(), List.of()).y;
        double phase = jelly.tickCount * .095 + jelly.getId();
        double lift = Mth.clamp((.72 + .13 * Math.sin(phase) - gap) * .24, -.13, .12);
        Vec3 drift = new Vec3(.016 * Math.cos(phase * .35), 0, .016 * Math.sin(phase * .35));
        Vec3 desired = steer(jelly, drift);
        return new Vec3(desired.x, lift, desired.z);
    }
}
