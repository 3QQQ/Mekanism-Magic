package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.StorageHelper;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import mekanism.api.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Typed native points over the existing sole node and the machine's actual lumen inventory. */
public final class Ae2LumenNetworkAccess implements Ae2MachineResourceAccess.ResourceExtension {
    public static final Ae2LumenNetworkAccess INSTANCE = new Ae2LumenNetworkAccess();
    public static final long POINTS_PER_TICK = 1_000;
    private Ae2LumenNetworkAccess() { }

    @Override public int mask(BlockEntity tile) { return inputMask(tile) | outputMask(tile); }
    @Override public int inputMask(BlockEntity tile) {
        return tile instanceof LumenResourceHost host && host.supportsLumenInput() ? MachineAeResourceHooks.LUMEN : 0;
    }
    @Override public int outputMask(BlockEntity tile) {
        return tile instanceof LumenResourceHost host && host.supportsLumenOutput() ? MachineAeResourceHooks.LUMEN : 0;
    }
    private static boolean live(BlockEntity tile, ServerLevel level) {
        if (tile.isRemoved() || tile.getLevel() != level || !level.getServer().isSameThread()) return false;
        var chunk = level.getChunkSource().getChunkNow(tile.getBlockPos().getX() >> 4, tile.getBlockPos().getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(tile.getBlockPos()) == tile;
    }
    private static long bounded(long amount, long maximum) { return Math.max(0, Math.min(maximum, amount)); }

    @Override public void tick(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (!(tile instanceof LumenResourceHost host) || !(tile.getLevel() instanceof ServerLevel level)
                || grid == null || actor == null || !live(tile, level)
                || !MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.LUMEN)) return;
        long budget = POINTS_PER_TICK;
        for (var id : LumenResources.IDS) {
            if (budget <= 0 || !live(tile, level)
                    || !MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.LUMEN)) break;
            if (!host.canInputLumen(id, null)) continue;
            long stored = bounded(host.getStoredLumen(id), Integer.MAX_VALUE);
            long capacity = bounded(host.getLumenCapacity(id), Integer.MAX_VALUE);
            long request = Math.min(budget, Math.max(0, capacity - stored));
            request = bounded(host.insertLumen(id, request, Action.SIMULATE), request);
            var key = MagicResourceKeys.key(id);
            if (request <= 0 || key == null || !live(tile, level)) continue;
            long withdrawn = StorageHelper.poweredExtraction(grid.getEnergyService(),
                    grid.getStorageService().getInventory(), key, request, actor, Actionable.MODULATE);
            if (withdrawn <= 0) continue;
            long accepted = 0;
            if (live(tile, level) && MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.LUMEN)
                    && host.canInputLumen(id, null)) {
                long offered = Math.min(request, withdrawn);
                accepted = bounded(host.insertLumen(id, offered, Action.EXECUTE), offered);
            }
            if (withdrawn > accepted) Ae2MachineResourceAccess.refundOrQueue(tile, grid, actor, key, withdrawn - accepted);
            budget -= accepted;
        }
    }

    @Override public void export(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (!(tile instanceof LumenResourceHost host) || !(tile.getLevel() instanceof ServerLevel level)
                || grid == null || actor == null || !live(tile, level)
                || !MachineAeResourceHooks.isOutputEnabled(tile, MachineAeResourceHooks.LUMEN)) return;
        long budget = POINTS_PER_TICK;
        for (var id : LumenResources.IDS) {
            if (budget <= 0 || !live(tile, level)) break;
            // Input or bidirectional working banks are not generated production.
            if (!host.canOutputLumen(id, null) || host.canInputLumen(id, null)) continue;
            long maximum = bounded(host.extractLumen(id, budget, Action.SIMULATE), budget);
            if (maximum <= 0) continue;
            Ae2MachineOutputAccess.exportResource(tile, grid, actor, MagicResourceKeys.key(id), maximum,
                    MachineAeResourceHooks.LUMEN,
                    count -> live(tile, level) && host.canOutputLumen(id, null) && !host.canInputLumen(id, null)
                            ? host.extractLumen(id, count, Action.EXECUTE) : 0,
                    count -> host.refundExtractedLumen(id, count, Action.EXECUTE));
            // Bound the total per-tick offers even if a network only accepts a subset.
            budget -= maximum;
        }
    }
}
