package dev.kuonrei.compat;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.MelonFarm;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

@JeiPlugin
public final class MelonJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID,"melon_compat");}
    @Override public void onRuntimeAvailable(IJeiRuntime runtime){
        var fallback=BuiltInRegistries.ITEM.stream().filter(MelonFarm::hidden).map(Item::getDefaultInstance).toList();
        if(!fallback.isEmpty())runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK,fallback);
    }
}
