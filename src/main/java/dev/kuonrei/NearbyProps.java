package dev.kuonrei;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** One shared, short-lived list per loaded chunk. Store positions, never worlds or block entities. */
final class NearbyProps {
    private static final ResourceLocation POT=ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery","stockpot");
    private record Snapshot(long time,List<BlockPos> positions) {}
    private static final Map<LevelChunk,Snapshot> CACHE=new WeakHashMap<>();
    private NearbyProps() {}
    static List<BlockPos> positions(LevelChunk chunk,long now) {
        var snapshot=CACHE.get(chunk);
        if(snapshot!=null && now>=snapshot.time && now-snapshot.time<20)return snapshot.positions;
        var found=new ArrayList<BlockPos>();
        for(BlockEntity be:chunk.getBlockEntities().values()) {
            if(!be.isRemoved() && (be instanceof ReiPlushBlock.PlushEntity || be instanceof JukeboxBlockEntity
                    || POT.equals(BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()))))
                found.add(be.getBlockPos().immutable());
        }
        var positions=List.copyOf(found);
        CACHE.put(chunk,new Snapshot(now,positions));
        return positions;
    }
}
