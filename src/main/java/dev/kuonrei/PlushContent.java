package dev.kuonrei;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PlushContent {
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, KuonReiMod.ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> OUTFIT =
        COMPONENTS.registerComponentType("plush_outfit", b -> b.persistent(Codec.intRange(0, 135))
            .networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredItem<Item> BERET = KuonReiMod.ITEMS.registerSimpleItem("beret");

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
