package dev.kuonrei.compat;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import dev.kuonrei.MelonFarm;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class ReiJadePlugin implements IWailaPlugin {
    @Override public void registerClient(IWailaClientRegistration registration) {
        registration.registerEntityComponent(Harvest.INSTANCE, ReiPig.class);
        registration.registerBlockComponent(Melon.INSTANCE, Block.class);
    }

    private enum Melon implements IBlockComponentProvider {
        INSTANCE;
        private static final ResourceLocation UID=ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"melon");
        @Override public ResourceLocation getUid(){return UID;}
        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor accessor,IPluginConfig config){
            var state=accessor.getBlockState();
            if (MelonFarm.isMelon(state)) tooltip.add(Component.translatable("jade.kuonreicraft.catalyst").withStyle(ChatFormatting.AQUA));
            else if (MelonFarm.isStem(state)) {
                int age=state.hasProperty(StemBlock.AGE) ? state.getValue(StemBlock.AGE) : 7;
                tooltip.add(Component.translatable("jade.kuonreicraft.growth",age*100/7).withStyle(ChatFormatting.GREEN));
            }
        }
    }
    private enum Harvest implements IEntityComponentProvider {
        INSTANCE;
        private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"bean_harvest");
        @Override public ResourceLocation getUid(){return UID;}
        @Override public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            if (!(accessor.getEntity() instanceof ReiPig pig) || pig.isNoAi() || !pig.isAlive()) return;
            if(pig.melonActive()) {
                long seconds=pig.melonSeconds();
                tooltip.add((seconds>0 ? Component.translatable("jade.kuonreicraft.melon_timer",seconds)
                    : Component.translatable("jade.kuonreicraft.melon_hat")).withStyle(ChatFormatting.GREEN));
            }
            long remaining = pig.beanCooldownSeconds();
            if (pig.isBaby()) tooltip.add(Component.translatable("jade.kuonreicraft.bean_baby").withStyle(ChatFormatting.GRAY));
            else if (remaining>0) tooltip.add(Component.translatable("jade.kuonreicraft.bean_wait", remaining).withStyle(ChatFormatting.GOLD));
            else if (pig.readyToCollect()) tooltip.add(Component.translatable("jade.kuonreicraft.bean_collect").withStyle(ChatFormatting.GREEN));
            else tooltip.add(Component.translatable("jade.kuonreicraft.bean_idle").withStyle(ChatFormatting.AQUA));
        }
    }
}
