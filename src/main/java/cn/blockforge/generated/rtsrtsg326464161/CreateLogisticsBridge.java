package cn.blockforge.generated.rtsrtsg326464161;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.StockCheckingBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class CreateLogisticsBridge {
    record Candidate(BlockPos pos, UUID freqId, String label, int links) {}

    private CreateLogisticsBridge() {}

    static List<Candidate> scanNearbyTickers(ServerLevel level, BlockPos center, int radius) {
        List<Candidate> out = new ArrayList<>();
        int minChunkX = (center.getX() - radius) >> 4;
        int maxChunkX = (center.getX() + radius) >> 4;
        int minChunkZ = (center.getZ() - radius) >> 4;
        int maxChunkZ = (center.getZ() + radius) >> 4;
        double maxDistSq = (double) radius * radius;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                var chunk = level.getChunk(cx, cz);
                for (var be : chunk.getBlockEntities().values()) {
                    if (be instanceof StockCheckingBlockEntity scbe && scbe.behaviour != null && scbe.behaviour.freqId != null) {
                        BlockPos bp = be.getBlockPos();
                        if (bp.distSqr(center) > maxDistSq) continue;
                        int links = scbe.getRecentSummary().contributingLinks;
                        String name = be.getBlockState().getBlock().getName().getString();
                        String label = name + " (" + bp.getX() + ", " + bp.getY() + ", " + bp.getZ() + ") [" + links + "]";
                        out.add(new Candidate(bp.immutable(), scbe.behaviour.freqId, label, links));
                    }
                }
            }
        }
        out.sort(Comparator.comparingDouble(c -> c.pos().distSqr(center)));
        return out;
    }

    @Nullable
    static Candidate inspectBlock(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        var be = level.getBlockEntity(pos);
        if (be instanceof StockCheckingBlockEntity scbe && scbe.behaviour != null && scbe.behaviour.freqId != null) {
            int links = scbe.getRecentSummary().contributingLinks;
            String name = be.getBlockState().getBlock().getName().getString();
            String label = name + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
            return new Candidate(pos.immutable(), scbe.behaviour.freqId, label, links);
        }
        var link = BlockEntityBehaviour.get(level, pos, LogisticallyLinkedBehaviour.TYPE);
        if (link != null && link.freqId != null) {
            String name = level.getBlockState(pos).getBlock().getName().getString();
            String label = name + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
            return new Candidate(pos.immutable(), link.freqId, label, 1);
        }
        return null;
    }

    static Map<Item, Integer> requestMaterials(
            ServerLevel level,
            @Nullable BlockPos tickerPos,
            @Nullable UUID freqId,
            String address,
            Map<Item, Integer> needed
    ) {
        Map<Item, Integer> ordered = new IdentityHashMap<>();
        if (needed.isEmpty() || address == null || address.isBlank()) return ordered;

        UUID netId = freqId;
        if (tickerPos != null && level.isLoaded(tickerPos) && level.getBlockEntity(tickerPos) instanceof StockCheckingBlockEntity scbe) {
            if (scbe.behaviour != null && scbe.behaviour.freqId != null) {
                netId = scbe.behaviour.freqId;
            }
        }
        if (netId == null) return ordered;

        InventorySummary summary = LogisticsManager.getSummaryOfNetwork(netId, true);
        List<BigItemStack> batch = new ArrayList<>();
        int packagesSent = 0;

        for (var entry : needed.entrySet()) {
            if (entry.getValue() <= 0) continue;
            ItemStack sample = new ItemStack(entry.getKey());
            if (sample.isEmpty()) continue;
            int inStock = summary.getCountOf(sample);
            if (inStock <= 0) continue;
            int requestCount = Math.min(entry.getValue(), Math.min(inStock, sample.getMaxStackSize() * 4));
            if (requestCount > 0) {
                batch.add(new BigItemStack(sample, requestCount));
            }
            if (batch.size() >= 9) {
                if (dispatchBatch(netId, address, batch, ordered)) packagesSent++;
                batch.clear();
                if (packagesSent >= 3) break;
            }
        }
        if (!batch.isEmpty() && packagesSent < 3) {
            dispatchBatch(netId, address, batch, ordered);
        }
        return ordered;
    }

    private static boolean dispatchBatch(UUID netId, String address, List<BigItemStack> batch, Map<Item, Integer> ordered) {
        boolean ok = LogisticsManager.broadcastPackageRequest(
                netId,
                RequestType.PLAYER,
                PackageOrderWithCrafts.simple(List.copyOf(batch)),
                null,
                address
        );
        if (ok) {
            for (BigItemStack bis : batch) {
                ordered.merge(bis.stack.getItem(), bis.count, Integer::sum);
            }
        }
        return ok;
    }
}
