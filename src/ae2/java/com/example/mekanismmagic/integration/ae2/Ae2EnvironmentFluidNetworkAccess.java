package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.storage.StorageHelper;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.EnvironmentFluidHost;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** Supplies real water/lava through the sole AE node, up to one retained bucket of each. */
public final class Ae2EnvironmentFluidNetworkAccess implements Ae2MachineResourceAccess.ResourceExtension {
    public static final Ae2EnvironmentFluidNetworkAccess INSTANCE = new Ae2EnvironmentFluidNetworkAccess();
    public static final int RESERVE_MB = 1_000;
    private static final Set<BlockEntity> TRANSFERRING = Collections.newSetFromMap(new WeakHashMap<>());

    private Ae2EnvironmentFluidNetworkAccess() { }

    @Override public int mask(BlockEntity tile) { return inputMask(tile); }
    @Override public int inputMask(BlockEntity tile) {
        return tile instanceof EnvironmentFluidHost ? MachineAeResourceHooks.INPUT_FLUIDS : 0;
    }

    private static boolean live(BlockEntity tile, ServerLevel level) {
        if (tile.isRemoved() || tile.getLevel() != level || !level.getServer().isSameThread()) return false;
        var chunk = level.getChunkSource().getChunkNow(tile.getBlockPos().getX() >> 4, tile.getBlockPos().getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(tile.getBlockPos()) == tile;
    }

    private static boolean enabled(BlockEntity tile, ServerLevel level) {
        return live(tile, level) && MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.INPUT_FLUIDS);
    }

    private static int missing(EnvironmentFluidHost host, Fluid fluid) {
        int stored = 0;
        for (var tank : host.getEnvironmentFluidTanks()) {
            if (tank.getFluid().getFluid() == fluid) stored += Math.clamp(tank.getFluidAmount(), 0, RESERVE_MB);
            if (stored >= RESERVE_MB) return 0;
        }
        return RESERVE_MB - stored;
    }

    private static int accept(BlockEntity tile, ServerLevel level, EnvironmentFluidHost host,
                              Fluid fluid, int maximum, Action action) {
        int accepted = 0;
        for (var tank : List.copyOf(host.getEnvironmentFluidTanks())) {
            if (!enabled(tile, level)) break;
            if (host.getEnvironmentFluidTanks().stream().noneMatch(current -> current == tank)) continue;
            int offered = Math.min(Math.max(0, maximum - accepted), missing(host, fluid));
            if (offered <= 0) break;
            var remainder = tank.insert(new FluidStack(fluid, offered), action, AutomationType.INTERNAL);
            accepted += Math.clamp(offered - remainder.getAmount(), 0, offered);
        }
        return accepted;
    }

    @Override public void tick(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (!(tile instanceof EnvironmentFluidHost host) || !(tile.getLevel() instanceof ServerLevel level)
                || grid == null || actor == null || !enabled(tile, level) || !TRANSFERRING.add(tile)) return;
        try {
            for (var fluid : new Fluid[]{Fluids.WATER, Fluids.LAVA}) {
                if (!enabled(tile, level)) break;
                int request = accept(tile, level, host, fluid, RESERVE_MB, Action.SIMULATE);
                if (request <= 0 || !enabled(tile, level)) continue;
                var key = AEFluidKey.of(fluid);
                long withdrawn = StorageHelper.poweredExtraction(grid.getEnergyService(),
                        grid.getStorageService().getInventory(), key, request, actor, Actionable.MODULATE);
                if (withdrawn <= 0) continue;
                int accepted = enabled(tile, level)
                        ? accept(tile, level, host, fluid, (int)Math.min(withdrawn, RESERVE_MB), Action.EXECUTE) : 0;
                if (withdrawn > accepted) Ae2MachineResourceAccess.refundOrQueue(tile, grid, actor, key, withdrawn - accepted);
            }
        } finally {
            TRANSFERRING.remove(tile);
        }
    }
}
