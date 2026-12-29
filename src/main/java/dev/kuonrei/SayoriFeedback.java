package dev.kuonrei;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One-way, temporary cues. No client preferences or live status are sent to the server. */
public final class SayoriFeedback {
    public static final int PASSIVE=0, ACTIVE=1, STATUS=2, ERROR=3, CAPTION=4, FLAVOR=5;
    private record Stamp(String key,long tick) {}
    private static final Map<ServerPlayer,Stamp> LAST=new WeakHashMap<>();
    private static Consumer<Cue> receiver=cue->{};
    public static void listen(Consumer<Cue> handler) { receiver=handler; }
    public record Cue(int kind, int entity, Component text) implements CustomPacketPayload {
        static final Type<Cue> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"feedback"));
        static final StreamCodec<RegistryFriendlyByteBuf,Cue> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Cue::kind,ByteBufCodecs.VAR_INT,Cue::entity,
            ComponentSerialization.STREAM_CODEC,Cue::text,Cue::new);
        @Override public Type<Cue> type(){return TYPE;}
    }
    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e)->e.registrar("1").optional().playToClient(
            Cue.TYPE,Cue.CODEC,(cue,ctx)->receiver.accept(cue)));
    }
    private static void send(ServerPlayer p,Cue cue) {
        if (!p.isFakePlayer() && p.connection!=null && p.connection.hasChannel(Cue.TYPE))
            PacketDistributor.sendToPlayer(p,cue);
    }
    static void reading(ServerPlayer p,Component text,boolean passive) {
        send(p,new Cue(passive?PASSIVE:ACTIVE,0,text));
    }
    public static void action(Player player,String key,Object... args) {
        if (!(player instanceof ServerPlayer p) || p.isFakePlayer() || p.isSpectator()) return;
        long now=p.level().getGameTime();
        Stamp last=LAST.get(p);
        if(last!=null && key.equals(last.key) && now>=last.tick && now-last.tick<20)return;
        LAST.put(p,new Stamp(key,now));
        boolean ok=key.equals("sit") || key.equals("follow");
        send(p,new Cue(ok?STATUS:ERROR,0,Component.translatable("hint.kuonreicraft.action."+key,args)
            .withStyle(ok?ChatFormatting.GREEN:ChatFormatting.RED)));
    }
    public static void bubble(Entity target,String key) {
        if (!(target.level() instanceof ServerLevel level)) return;
        boolean quip=key.startsWith("pet");
        Cue cue=new Cue(quip?FLAVOR:CAPTION,target.getId(),Component.translatable(quip ?
            "message.kuonreicraft.pet."+key.substring(3) : "hint.kuonreicraft.bubble."+key)
            .withStyle(ChatFormatting.GOLD));
        for(ServerPlayer p:level.players()) if (p.distanceToSqr(target)<256 && !target.isInvisibleTo(p)) send(p,cue);
    }
}
