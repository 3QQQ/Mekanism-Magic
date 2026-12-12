package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.StorageHelper;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceRatePolicy;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceHost;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalFluidInventory;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalOrderHost;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/** AE transport uses the same directional resource banks as the physical pipe ports. */
final class Ae2UniversalMagicNetworkAccess implements Ae2MachineResourceAccess.ResourceExtension {
    static final Ae2UniversalMagicNetworkAccess INSTANCE = new Ae2UniversalMagicNetworkAccess();

    private Ae2UniversalMagicNetworkAccess() { }

    @Override
    public int mask(BlockEntity tile) {
        return inputMask(tile) | outputMask(tile);
    }

    @Override
    public int inputMask(BlockEntity tile) {
        if (!(tile instanceof UniversalMagicResourceHost machine)) return 0;
        return support(machine, UniversalMagicResources.COMMON, MachineAeResourceHooks.COMMON_MAGIC, true)
                | support(machine, UniversalMagicResources.SOURCE, MachineAeResourceHooks.SOURCE, true)
                | support(machine, machine.getAuraResource(), MachineAeResourceHooks.AURA, true);
    }

    @Override
    public int outputMask(BlockEntity tile) {
        if (!(tile instanceof UniversalMagicResourceHost machine)) return 0;
        int mask = (hasFluidOutput(tile) ? MachineAeResourceHooks.OUTPUT_FLUIDS : 0)
                | support(machine, UniversalMagicResources.COMMON, MachineAeResourceHooks.COMMON_MAGIC, false)
                | support(machine, UniversalMagicResources.SOURCE, MachineAeResourceHooks.SOURCE, false);
        for (ResourceLocation aura : MagicResourceKeys.auraIds()) {
            if (machine.providesResource(aura)) return mask | MachineAeResourceHooks.AURA;
        }
        return mask;
    }

    private static boolean hasFluidOutput(BlockEntity tile) {
        return tile instanceof UniversalOrderHost host && host.orderProfile() != UniversalMachineProfile.MATRIX;
    }

    private static int support(UniversalMagicResourceHost machine, ResourceLocation id,
                               int bit, boolean input) {
        if (id == null || MagicResourceKeys.key(id) == null) return 0;
        return (input ? machine.acceptsResource(id) : machine.providesResource(id)) ? bit : 0;
    }

    @Override
    public void tick(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (!(tile instanceof UniversalMagicResourceHost machine)) return;
        pull(tile, machine, grid, actor, UniversalMagicResources.COMMON, MachineAeResourceHooks.COMMON_MAGIC);
        pull(tile, machine, grid, actor, UniversalMagicResources.SOURCE, MachineAeResourceHooks.SOURCE);
        pull(tile, machine, grid, actor, machine.getAuraResource(), MachineAeResourceHooks.AURA);
    }

    @Override
    public void export(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (!(tile instanceof UniversalMagicResourceHost machine)) return;
        if (hasFluidOutput(tile) && tile instanceof UniversalOrderHost host) {
            var fluids = host.fluids();
            Ae2MachineOutputAccess.exportFluid(tile, grid, actor, fluids.stack(UniversalFluidInventory.OUTPUT),
                    fluids.port(false, true), fluids::restoreOutputFluid);
        }
        push(tile, machine, grid, actor, UniversalMagicResources.COMMON, MachineAeResourceHooks.COMMON_MAGIC);
        push(tile, machine, grid, actor, UniversalMagicResources.SOURCE, MachineAeResourceHooks.SOURCE);
        // An old processor can hold several distinct Aura banks. A partitioned
        // disk rejecting one type must not block other eligible banks.
        for (ResourceLocation aura : MagicResourceKeys.auraIds()) {
            push(tile, machine, grid, actor, aura, MachineAeResourceHooks.AURA);
        }
    }

    private static void pull(BlockEntity tile, UniversalMagicResourceHost machine, IGrid grid, IActionSource actor,
                             ResourceLocation id, int bit) {
        if (id == null || !machine.acceptsResource(id) || !MachineAeResourceHooks.isInputEnabled(tile, bit)) return;
        var key = MagicResourceKeys.key(id);
        if (key == null) return;
        int capacity = machine.getResourceCapacity(id);
        int request = MachineAeResourceRatePolicy.auraBudget(capacity, capacity - machine.getResource(id));
        int possible = machine.insertResource(id, request, true);
        if (possible <= 0) return;

        long withdrawn = StorageHelper.poweredExtraction(grid.getEnergyService(),
                grid.getStorageService().getInventory(), key, possible, actor, Actionable.MODULATE);
        if (withdrawn <= 0) return;
        int accepted = machine.insertResource(id, (int) Math.min(possible, withdrawn), false);
        if (withdrawn > accepted) {
            Ae2MachineResourceAccess.refundOrQueue(tile, grid, actor, key, withdrawn - accepted);
        }
        MachineAeResourceHooks.recordTransfer(tile, bit, accepted);
    }

    private static void push(BlockEntity tile, UniversalMagicResourceHost machine, IGrid grid, IActionSource actor,
                             ResourceLocation id, int bit) {
        if (id == null || !machine.providesResource(id)) return;
        var key = MagicResourceKeys.key(id);
        if (key == null) return;
        int possible = machine.extractResource(id, MachineAeResourceRatePolicy.MAX_AURA_PER_TICK, true);
        Ae2MachineOutputAccess.exportResource(tile, grid, actor, key, possible, bit,
                amount -> machine.extractResource(id, (int) amount, false),
                amount -> machine.refundExtractedResource(id, (int) amount));
    }
}
