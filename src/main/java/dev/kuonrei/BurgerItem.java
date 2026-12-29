package dev.kuonrei;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class BurgerItem extends Item {
    public static final TagKey<Item> BURGERS = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "burgers"));
    public static boolean isBurger(ItemStack stack) { return stack.is(BURGERS); }
    public BurgerItem(Properties properties) { super(properties); }

    // One session for both hands. Finished audio never re-arms a session.
    private static final Map<ServerPlayer, Hands> HANDS = new WeakHashMap<>();
    private static final int MAX_SINGERS = 8;
    private static final int JOIN_INTERVAL = 4, MAX_RETRY = 40;
    private static final class Hands {
        final ArrayList<ReiPig> singers = new ArrayList<>(MAX_SINGERS);
        final Set<UUID> heard = new HashSet<>();
        boolean finished;
        int nextJoin;
        int retry = JOIN_INTERVAL;
    }
    private static boolean nearby(ServerPlayer player, ReiPig pig) {
        return player.level()==pig.level() && pig.isAlive() && !pig.isRemoved()
            && !pig.isSilent() && player.distanceToSqr(pig)<=100;
    }
    private static void finish(ServerPlayer player, Hands hands, boolean speak) {
        if (hands.finished) return;
        hands.finished=true;
        for (ReiPig pig : hands.singers) {
            pig.leaveChorus(player.getUUID(),speak && nearby(player,pig));
        }
        hands.singers.clear();
        hands.heard.clear();
    }
    static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Hands old=HANDS.remove(player);
            if(old!=null)finish(player,old,false);
        }
    }
    static void trackHands(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isFakePlayer())return;
        boolean active=player.isAlive() && !player.isSpectator() && !player.isRemoved();
        if (!active || !player.isHolding(BurgerItem::isBurger)) {
            Hands old=HANDS.remove(player);
            if(old!=null){
                if(active && !old.finished)ReiProgress.putAway(player);
                finish(player,old,active);
            }
            return;
        }
        Hands hands=HANDS.computeIfAbsent(player, key -> new Hands());
        if(hands.finished)return;
        for(Iterator<ReiPig> it=hands.singers.iterator();it.hasNext();){
            ReiPig pig=it.next();
            if(!nearby(player,pig)){
                it.remove();
                pig.leaveChorus(player.getUUID(),false);
            }
        }
        if(hands.singers.size()>=MAX_SINGERS || player.tickCount<hands.nextJoin)return;
        // Stagger joins; back off when there is no eligible pig. The UUID history
        // outlives active slots, including when a pig unloads and returns.
        ReiPig pig=player.serverLevel().getEntitiesOfClass(ReiPig.class,player.getBoundingBox().inflate(10),
            candidate->nearby(player,candidate) && !hands.heard.contains(candidate.getUUID())).stream()
            .min(Comparator.comparingDouble(candidate->player.distanceToSqr(candidate))).orElse(null);
        if(pig==null){
            hands.retry=Math.min(MAX_RETRY,hands.retry*2);
            hands.nextJoin=player.tickCount+hands.retry;
            return;
        }
        hands.retry=JOIN_INTERVAL;
        hands.nextJoin=player.tickCount+JOIN_INTERVAL;
        hands.heard.add(pig.getUUID());
        hands.singers.add(pig);
        pig.joinChorus(player.getUUID());
        if(hands.singers.size()==MAX_SINGERS)ReiProgress.award(player,"chorus");
    }
    // A stack with burgers left stays disarmed until both hands have actually switched away.
    static void eaten(ServerPlayer player) {
        finish(player,HANDS.computeIfAbsent(player,key->new Hands()),true);
    }
}
