package dev.kuonrei.compat;

import dev.kuonrei.SurvivalGuide;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.components.DataComponentProcessor;
import moze_intel.projecte.api.components.IDataComponentProcessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;

/** Loaded by ProjectE's annotation scanner, never referenced by common registration. */
@DataComponentProcessor(priority = 1000)
public final class GuideEmcProcessor implements IDataComponentProcessor {
    @Override public String getName() { return "KuonReiCraft Guide"; }
    @Override public String getTranslationKey() { return "emc.kuonreicraft.guide"; }
    @Override public String getDescription() { return "Keep the free KuonReiCraft survival guide at zero EMC."; }
    @Override public long recalculateEMC(ItemInfo info, long currentEMC) {
        if (info.getItem().value() == Items.WRITTEN_BOOK && SurvivalGuide.matches(
                info.getOrNull(DataComponents.CUSTOM_DATA), info.getOrNull(DataComponents.WRITTEN_BOOK_CONTENT))) return 0;
        return currentEMC;
    }
}
