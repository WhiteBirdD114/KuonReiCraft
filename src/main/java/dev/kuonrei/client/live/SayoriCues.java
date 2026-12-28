package dev.kuonrei.client.live;

import dev.kuonrei.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Purely local cues. Neither room status nor player preferences leave the client. */
@EventBusSubscriber(modid=KuonReiMod.ID,value=Dist.CLIENT)
public final class SayoriCues {
    private static boolean nearby(YakumoSayori mob) {
        var player=Minecraft.getInstance().player;
        return player!=null && mob.distanceToSqr(player)<144 && !mob.isInvisibleTo(player);
    }
    private static String alias(YakumoSayori mob) {
        var custom=mob.getCustomName();
        return custom==null ? "" : custom.getString();
    }
    @SubscribeEvent public static void caption(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof YakumoSayori mob) || !nearby(mob) || Minecraft.getInstance().options.hideGui) return;
        var player=Minecraft.getInstance().player;
        int phase=Math.floorMod(mob.tickCount+mob.getId()*37,600);
        boolean burger=phase%160<32 && player.isHolding(BurgerItem::isBurger) && mob.distanceToSqr(player)<36;
        boolean live=phase<55 && LiveReminders.sayoriLive();
        if ((burger || live) && player.hasLineOfSight(mob)) {
            event.setContent((burger ? Component.literal("？") : Component.translatable("message.kuonreicraft.sayori.live"))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
            event.setCanRender(TriState.TRUE);
        } else if ("八云啥实力".equals(alias(mob))) {
            event.setContent(Component.literal("八云啥实力").withStyle(ChatFormatting.GOLD));
        }
    }
    @SubscribeEvent public static void clouds(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof YakumoSayori mob) || !mob.level().isClientSide || mob.tickCount%20!=0 || !nearby(mob)) return;
        String name=alias(mob);
        if (!("八云".equals(name) && mob.tickCount%180==0) && !("八云啥实力".equals(name) && mob.poseState()==YakumoSayori.State.GUARD)) return;
        for (int i=0;i<8;i++) {
            double angle=i*Math.PI/4, x=Math.cos(angle),z=Math.sin(angle);
            mob.level().addParticle(ParticleTypes.CLOUD,mob.getX()+x*.4,mob.getY()+.5,mob.getZ()+z*.4,x*.02,.018,z*.02);
        }
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        ItemStack item=event.getItemStack();
        if (BeanContent.isEightShot(item) && !event.getToolTip().isEmpty()) {
            event.getToolTip().set(0,Component.literal("八云啥实力").withStyle(ChatFormatting.GOLD));
        }
        String key=item.is(SayoriContent.MANUSCRIPT.get())?"paper":item.is(SayoriContent.JUNIOR.get())?"junior":
            item.is(SayoriContent.BADGE.get())?"badge":SayoriBook.isArticle(item)?"book":null;
        if (key!=null) event.getToolTip().add(Component.translatable("tooltip.kuonreicraft.sayori."+key).withStyle(ChatFormatting.GRAY,ChatFormatting.ITALIC));
    }
}
