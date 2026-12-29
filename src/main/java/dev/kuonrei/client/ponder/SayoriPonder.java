package dev.kuonrei.client.ponder;

import dev.kuonrei.KuonReiMod;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** This subscriber and its public signatures must link without Ponder, even during mod scanning. */
@EventBusSubscriber(modid = KuonReiMod.ID, value = Dist.CLIENT)
public final class SayoriPonder {
    private static volatile boolean installed;

    private SayoriPonder() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        if (!ModList.get().isLoaded("ponder")) return;
        event.enqueueWork(() -> {
            try {
                FieldGuide.install();
                installed = true;
            } catch (LinkageError | RuntimeException error) {
                disable(error);
            }
        });
    }

    /** Ask the live index, not a copy of the item list. False also covers early startup and servers. */
    public static boolean hasScene(ItemStack stack) {
        if (!installed || stack == null || stack.isEmpty()) return false;
        try {
            return FieldGuide.hasScene(stack);
        } catch (LinkageError | RuntimeException error) {
            disable(error);
            return false;
        }
    }

    private static void disable(Throwable error) {
        installed = false;
        System.getLogger(KuonReiMod.ID).log(System.Logger.Level.WARNING, "Incompatible Ponder API", error);
    }
}
