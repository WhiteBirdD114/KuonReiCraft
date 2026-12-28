package dev.kuonrei;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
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
    private static final class Hands {
        final ArrayList<ReiPig> singers = new ArrayList<>(MAX_SINGERS);
        boolean finished;
        int nextJoin;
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
        for(ReiPig pig:hands.singers)if(!nearby(player,pig))pig.leaveChorus(player.getUUID(),false);
        if(hands.singers.size()>=MAX_SINGERS || player.tickCount<hands.nextJoin)return;
        // First pig immediately, then stagger additional voices. Never loop a completed line.
        hands.nextJoin=player.tickCount+4;
        player.serverLevel().getEntitiesOfClass(ReiPig.class,player.getBoundingBox().inflate(10),
            pig->nearby(player,pig) && !hands.singers.contains(pig)).stream()
            .min(Comparator.comparingDouble(pig->player.distanceToSqr(pig))).ifPresent(pig->{
                hands.singers.add(pig);
                pig.joinChorus(player.getUUID());
            });
    }
    // A stack with burgers left stays disarmed until both hands have actually switched away.
    static void eaten(ServerPlayer player) {
        finish(player,HANDS.computeIfAbsent(player,key->new Hands()),true);
    }
}
