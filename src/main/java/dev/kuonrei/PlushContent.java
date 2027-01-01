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
    static final int LEGACY_MASK = 0xff, LEGACY_MAX = 135;
    static final int POSE_MASK = 0x106, HAT_MASK = 0x600, DYE_MASK = 0xf8;
    static final int EMPTY = 0, BURGER = 1, WATERMELON_SLICE = 2, BOOK = 3,
        MUSKMELON = 4, MUSKMELON_SLICE = 5, SODA = 6;
    static final int ORIGINAL_HAT = 0, HAJI_HAT = 1, JELLYFISH_HAT = 2;
    private static final int OUTFIT_MAX = LEGACY_MAX | (POSE_MASK & ~LEGACY_MASK) | HAT_MASK;

    // The existing loot table already copies this component. Keep its ID, wire type and low byte.
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, KuonReiMod.ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> OUTFIT =
        COMPONENTS.registerComponentType("plush_outfit", b -> b.persistent(Codec.intRange(0, OUTFIT_MAX))
            .networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredItem<Item> BERET = KuonReiMod.ITEMS.registerSimpleItem("beret");

    static int pose(int outfit) { return ((outfit & 6) >> 1) | ((outfit & 0x100) >> 6); }
    static int hat(int outfit) { return (outfit & HAT_MASK) >> 9; }
    static int withPose(int outfit, int pose) {
        return (outfit & ~POSE_MASK) | ((pose & 3) << 1) | ((pose & 4) << 6);
    }
    static int withHat(int outfit, int hat) { return (outfit & ~HAT_MASK) | (hat << 9); }
    static int normalize(int outfit) {
        if (outfit < 0) return 0;
        int valid = Math.min(outfit & LEGACY_MASK, LEGACY_MAX) | (outfit & (0x100 | HAT_MASK));
        if (pose(valid) > SODA) valid = withPose(valid, EMPTY);
        if (hat(valid) > JELLYFISH_HAT) valid = withHat(valid, ORIGINAL_HAT);
        return valid;
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
