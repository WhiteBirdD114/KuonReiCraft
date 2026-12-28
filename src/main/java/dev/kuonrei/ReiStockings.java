package dev.kuonrei;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.joml.Vector3f;

/** Foot-slot utility armor. All effects and costs are decided on the server. */
public final class ReiStockings extends ArmorItem {
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
        DeferredRegister.create(Registries.ARMOR_MATERIAL, KuonReiMod.ID);
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> CLOTH = MATERIALS.register("rei_stockings", id ->
        new ArmorMaterial(Map.of(Type.BOOTS, 1), 10, SoundEvents.ARMOR_EQUIP_LEATHER,
            () -> Ingredient.of(KuonReiMod.FRAGMENT.get()), List.of(new ArmorMaterial.Layer(id)), 0f, 0f));
    public static final DeferredItem<ReiStockings> ITEM = KuonReiMod.ITEMS.register("rei_stockings", ReiStockings::new);
    private static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE,
        ResourceLocation.fromNamespaceAndPath("c", "bosses"));
    private static final DustParticleOptions MIST = new DustParticleOptions(new Vector3f(.59f,.88f,.47f),.82f);
    private static final int COOLDOWN = 12 * 20;
    private ReiStockings() { super(CLOTH, Type.BOOTS, new Properties().durability(191)); }

    static void register(IEventBus bus) {
        MATERIALS.register(bus);
        NeoForge.EVENT_BUS.addListener(ReiStockings::pulse);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ReiStockings::land);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
            List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.kuonreicraft.stockings.aura").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.kuonreicraft.stockings.stomp").withStyle(ChatFormatting.GRAY));
    }
    private static boolean wearing(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isFakePlayer()
            && player.getItemBySlot(EquipmentSlot.FEET).is(ITEM.get());
    }
    private static List<Mob> targets(ServerPlayer player, int limit) {
        return player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(4,2,4), mob ->
            mob instanceof Enemy && mob.isAlive() && !mob.isInvulnerable() && !mob.isAlliedTo(player)
            && !player.isAlliedTo(mob) && !mob.getType().is(BOSSES) && mob.getType()!=EntityType.WITHER
            && mob.getType()!=EntityType.ENDER_DRAGON && mob.getType()!=EntityType.WARDEN
            && player.distanceToSqr(mob)<=16 && player.hasLineOfSight(mob))
            .stream().sorted(Comparator.comparingDouble(mob -> player.distanceToSqr(mob))).limit(limit).toList();
    }
    private static void spend(ServerPlayer p,int cost) {
        if (!p.hasInfiniteMaterials()) p.getItemBySlot(EquipmentSlot.FEET).hurtAndBreak(cost,p,EquipmentSlot.FEET);
    }
    private static void pulse(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || (p.tickCount+p.getId())%100!=0 || !wearing(p))return;
        if (p.getCooldowns().isOnCooldown(ITEM.get()) || !p.onGround() || p.isInWaterOrBubble() || p.isInLava())return;
        boolean affected=false;
        for (Mob mob:targets(p,4)) {
            if (mob.hasEffect(MobEffects.WEAKNESS))continue;
            if (!mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,40,0),p))continue;
            affected=true;
            if (mob instanceof Zombie zombie && zombie.getTarget()==p && !zombie.isNoAi()
                    && p.getRandom().nextInt(5)==0) Retreat.request(zombie,p);
        }
        if (affected) {
            spend(p,1);
            p.serverLevel().sendParticles(MIST,p.getX(),p.getY()+.18,p.getZ(),6,.55,.10,.55,0);
        }
    }
    private static void land(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !wearing(p) || !p.isShiftKeyDown()
            || event.getDistance()<4 || event.getDamageMultiplier()<=0 || p.isFallFlying() || p.isPassenger()
            || p.isInWaterOrBubble() || p.isInLava() || p.getCooldowns().isOnCooldown(ITEM.get()))return;
        var victims=targets(p,8);
        if(victims.isEmpty())return;
        float damage=Math.min(6f,2f+(float)Math.floor(event.getDistance()-4f));
        ServerLevel world=p.serverLevel();
        int hits=0;
        for(Mob mob:victims){
            if(!mob.hurt(p.damageSources().playerAttack(p),damage))continue;
            hits++;
            if(!mob.isAlive()) { ReiProgress.award(p,"stomp_kill"); continue; }
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,80,0),p);
            mob.addEffect(new MobEffectInstance(MobEffects.CONFUSION,60,0),p);
            // Nausea is visual for players; short slowness gives mobs a visible reaction.
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,30,0),p);
        }
        if(hits==0)return;
        p.getCooldowns().addCooldown(ITEM.get(),COOLDOWN);
        spend(p,4);
        world.playSound(null,p.blockPosition(),SoundEvents.SLIME_BLOCK_FALL,SoundSource.PLAYERS,.6f,.72f);
        for(int i=0;i<24;i++){
            double a=i*Math.PI/12;
            world.sendParticles(MIST,p.getX()+Math.cos(a)*2.4,p.getY()+.16,p.getZ()+Math.sin(a)*2.4,1,.07,.09,.07,0);
        }
        // Do not cancel the event or reduce the wearer's fall damage.
    }
    /** Installed only on zombies selected for a retreat. No permanent per-tick player scan. */
    private static final class Retreat extends Goal {
        private final Zombie zombie;
        private Vec3 awayFrom;
        private int until;
        private Retreat(Zombie mob){zombie=mob;setFlags(EnumSet.of(Flag.MOVE));}
        static void request(Zombie mob, ServerPlayer player){
            Retreat goal=null;
            for(var entry:mob.goalSelector.getAvailableGoals())if(entry.getGoal() instanceof Retreat previous){goal=previous;break;}
            if(goal==null){goal=new Retreat(mob);mob.goalSelector.addGoal(1,goal);}
            goal.awayFrom=player.position();goal.until=mob.tickCount+30;
        }
        @Override public boolean canUse(){return awayFrom!=null && zombie.tickCount<until;}
        @Override public void start(){
            Vec3 away=DefaultRandomPos.getPosAway(zombie,7,3,awayFrom);
            if(away!=null)zombie.getNavigation().moveTo(away.x,away.y,away.z,1.15);
            else until=0;
        }
        @Override public boolean canContinueToUse(){return canUse() && !zombie.getNavigation().isDone();}
        @Override public void stop(){awayFrom=null;zombie.getNavigation().stop();}
    }
}
