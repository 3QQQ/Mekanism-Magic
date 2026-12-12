package com.example.mekanismmagic.integration.ae2;

import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondenserBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

/** Optional Astral output adapter. It uses the existing machine node and shared paid-output escrow. */
public final class Ae2AstralOutputExtension implements Ae2MachineResourceAccess.ResourceExtension {
    private static final Ae2AstralOutputExtension INSTANCE = new Ae2AstralOutputExtension();
    private static boolean registered;

    Ae2AstralOutputExtension() { }

    /** Called lazily only after both the verified Astral integration and AE2 are present. */
    public static synchronized void register() {
        if (!registered) {
            Ae2MachineResourceAccess.register(INSTANCE);
            registered = true;
        }
    }

    @Override public int mask(BlockEntity tile) { return 0; }

    @Override public int outputMask(BlockEntity tile) {
        // No input-only tank, shared essence view, or unrelated producer is exposed.
        return tile instanceof StarlightCondenserBlockEntity || tile instanceof UniversalMagicResourceBlockEntity
                ? MachineAeResourceHooks.OUTPUT_FLUIDS : 0;
    }

    @Override public void tick(BlockEntity tile, IGrid grid, IActionSource actor) { }

    private static void exportGeneratedFluid(UniversalMagicResourceBlockEntity tile, IGrid grid, IActionSource actor, ResourceLocation id) {
        int amount = tile.getResource(id);
        if (amount <= 0) return;
        var stock = new FluidStack(BuiltInRegistries.FLUID.get(id), amount);
        Ae2MachineOutputAccess.exportFluid(tile, grid, actor, stock, tile.legacyStarlightRecovery(),
                rejected -> tile.restoreGeneratedLightwellFluid(id, rejected.getAmount()));
    }

    @Override public void export(BlockEntity tile, IGrid grid, IActionSource actor) {
        if (tile instanceof UniversalMagicResourceBlockEntity resource) {
            exportGeneratedFluid(resource, grid, actor, UniversalMagicResources.WATER);
            exportGeneratedFluid(resource, grid, actor, UniversalMagicResources.LAVA);
            if (UniversalMagicResources.STARLIGHT.equals(resource.getSelectedProduction().output())) {
                var fluid = BuiltInRegistries.FLUID.get(UniversalMagicResources.STARLIGHT);
                var stock = new FluidStack(fluid, resource.getLegacyStarlightStored());
                if (!stock.isEmpty()) {
                    Ae2MachineOutputAccess.exportFluid(resource, grid, actor, stock, resource.legacyStarlightRecovery(),
                            rejected -> resource.restoreConvertedStarlight(rejected.getAmount()));
                }
            }
            return;
        }
        if (!(tile instanceof StarlightCondenserBlockEntity condenser)) return;
        var tank = condenser.getOutputTank();
        FluidStack expected = tank.getFluid().copy();
        if (expected.isEmpty()) return;
        Ae2MachineOutputAccess.exportResource(tile, grid, actor, AEFluidKey.of(expected), expected.getAmount(),
                MachineAeResourceHooks.OUTPUT_FLUIDS,
                requested -> {
                    // Network simulation is external code; never reserve a replacement fluid for the old key.
                    if (!FluidStack.isSameFluidSameComponents(expected, tank.getFluid())) return 0;
                    return tank.extract((int) Math.min(Integer.MAX_VALUE, requested),
                            Action.EXECUTE, AutomationType.INTERNAL).getAmount();
                }, requested -> {
                    int amount = (int) Math.min(Integer.MAX_VALUE, requested);
                    // A callback-created incompatible/full tank must not be overwritten.
                    // Any unrestorable remainder stays in the shared, persistent output escrow.
                    FluidStack rejected = tank.insert(expected.copyWithAmount(amount),
                            Action.EXECUTE, AutomationType.INTERNAL);
                    return amount - rejected.getAmount();
                });
    }
}
