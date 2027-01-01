package dev.kuonrei;

import java.util.Comparator;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Milestones are cosmetic; only server-side observations can unlock gameplay milestones. */
public final class ReiProgress {
    private static final TagKey<Item> REI_ITEMS = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_kill_items"));
    private ReiProgress() {}
    static void register(IEventBus modBus) {
        modBus.addListener(ReiProgress::packets);
        var events=NeoForge.EVENT_BUS;
        events.addListener(ReiProgress::observe);
        events.addListener(ReiProgress::crafted);
        events.addListener(ReiProgress::hit);
        events.addListener(EventPriority.NORMAL,true,ReiProgress::knockback);
        events.addListener(ReiProgress::meal);
        events.addListener(EventPriority.LOWEST, ReiProgress::death);
    }
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"rei/"+path);
    }
    static void award(ServerPlayer player,String key) {
        if(player.isFakePlayer() || player.isSpectator())return;
        var holder=player.server.getAdvancements().get(id(key));
        if(holder!=null && !player.getAdvancements().getOrStartProgress(holder).isDone())
            player.getAdvancements().award(holder,"trigger");
    }
    private static boolean missing(ServerPlayer p,String key){
        var holder=p.server.getAdvancements().get(id(key));
        return holder!=null && !p.getAdvancements().getOrStartProgress(holder).isDone();
    }
    private static void observe(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator() || !p.isAlive() || p.isFakePlayer())return;
        if((p.tickCount+p.getId())%10!=0)return;
        boolean first=missing(p,"root"), baby=missing(p,"baby");
        if(!first && !baby)return;
        for(var pig:p.serverLevel().getEntitiesOfClass(ReiPig.class,p.getBoundingBox().inflate(16),ReiPig::isAlive)){
            if((first || (baby && pig.isBaby())) && p.distanceToSqr(pig)<=256 && p.hasLineOfSight(pig)){
                if(first){award(p,"root");first=false;}
                if(baby && pig.isBaby()){award(p,"baby");baby=false;}
            }
            if(!first && !baby)break;
        }
    }
    static void putAway(ServerPlayer p){
        if(!missing(p,"no_burger"))return;
        if(!p.serverLevel().getEntitiesOfClass(ReiPig.class,p.getBoundingBox().inflate(10),
            pig->pig.isAlive() && pig.distanceToSqr(p)<=100 && pig.hasLineOfSight(p)).isEmpty())award(p,"no_burger");
    }
    private static void crafted(PlayerEvent.ItemCraftedEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player) || !BurgerItem.isBurger(event.getCrafting()))return;
        award(player,"burger");
        if(player.level().dimension()!=Level.NETHER)return;
        var grid=event.getInventory();
        for(int i=0;i<grid.getContainerSize();i++)if(grid.getItem(i).is(KuonReiMod.COOKED_REI.get())){
            award(player,"hell_joke");break;
        }
    }
    private static void hit(LivingDamageEvent.Post event){
        if(event.getSource().getDirectEntity() instanceof ReiPig pig)pig.recordChargeDamage(event);
        if(event.getEntity() instanceof ServerPlayer player && event.getNewDamage()>0
            && event.getSource().getDirectEntity() instanceof AwkwardBall)award(player,"sweating");
    }
    private static void knockback(LivingKnockBackEvent event){
        if(event.getEntity() instanceof ServerPlayer player
            && player.getLastHurtByMob() instanceof ReiPig pig)pig.adjustChargeKnockback(event);
    }
    private static void meal(LivingEntityUseItemEvent.Finish event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(BurgerItem.isBurger(event.getItem())) BurgerItem.eaten(player);
        if(!event.getItem().is(KuonReiMod.COOKED_REI.get()))return;
        for(ReiPig pig:player.serverLevel().getEntitiesOfClass(ReiPig.class,player.getBoundingBox().inflate(10),
            pig->pig.isAlive() && pig.distanceToSqr(player)<=100 && pig.hasLineOfSight(player)))pig.surprised();
    }
    private static void death(LivingDeathEvent event){
        var victim=event.getEntity();
        if(!(victim.level() instanceof ServerLevel world))return;
        // Keep the original advancement ID. Stomps are credited separately by ReiStockings.
        var source=event.getSource();
        if(source.getEntity() instanceof ServerPlayer attacker && attacker!=victim && !(victim instanceof ArmorStand)){
            boolean melee=source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity()==attacker
                && attacker.getMainHandItem().is(REI_ITEMS);
            boolean bean=source.getDirectEntity() instanceof AwkwardBall projectile && projectile.getItem().is(REI_ITEMS);
            if(melee || bean)award(attacker,"stomp_kill");
        }
        if(victim instanceof ReiPig && source.getEntity() instanceof ServerPlayer killer
                && world.getDifficulty()!=Difficulty.PEACEFUL
                && !killer.isCreative() && !killer.isSpectator() && !killer.isFakePlayer()){
            var witnesses=world.getEntitiesOfClass(ReiPig.class,victim.getBoundingBox().inflate(10),
                pig->pig!=victim && pig.isAlive() && !pig.isBaby() && !pig.isNoAi() && pig.distanceToSqr(victim)<=100
                    && pig.distanceToSqr(killer)<400 && pig.hasLineOfSight(victim) && pig.hasLineOfSight(killer));
            boolean assignedCharge=false;
            for(ReiPig pig:witnesses.stream().sorted(Comparator.comparingDouble(p->p.distanceToSqr(killer))).limit(3).toList()){
                boolean charge=!assignedCharge && pig.chargeReady() && !pig.isAlliedTo(killer);
                pig.witnessedKill(killer,charge);
                assignedCharge|=charge;
            }
        }else if(victim instanceof ServerPlayer player && !player.isFakePlayer() && world.getRandom().nextInt(4)==0){
            world.getEntitiesOfClass(ReiPig.class,player.getBoundingBox().inflate(10),
                pig->pig.isAlive() && !pig.isSilent() && pig.distanceToSqr(player)<=100)
                .stream().min(Comparator.comparingDouble(pig->pig.distanceToSqr(player))).ifPresent(ReiPig::awkwardDeath);
        }
    }
    // Optional, reward-free self report. No streamer, URL, title, chat text or ID in the payload.
    public record LiveBadge() implements CustomPacketPayload {
        public static final Type<LiveBadge> TYPE=new Type<>(id("live"));
        @Override public Type<LiveBadge> type(){return TYPE;}
    }
    private static void packets(RegisterPayloadHandlersEvent event){
        event.registrar("1").optional().playToServer(LiveBadge.TYPE, StreamCodec.unit(new LiveBadge()),
            (payload,ctx)->{if(ctx.player() instanceof ServerPlayer p)award(p,"live");});
    }
}
