package dev.kuonrei;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

@EventBusSubscriber(modid=KuonReiMod.ID)
public final class MelonProgress {
    private MelonProgress() {}
    public static void award(ServerPlayer player,String key){ReiProgress.award(player,"melon/"+key);}
    @SubscribeEvent public static void drink(LivingEntityUseItemEvent.Finish event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        var item=event.getItem().getItem();
        if(item==MelonContent.SODA.get())award(p,"soda");
        if(item==MelonContent.SPECIAL.get())award(p,"special");
    }
}
