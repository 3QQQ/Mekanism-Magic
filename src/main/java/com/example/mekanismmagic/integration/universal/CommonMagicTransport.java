package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Common points travel through the shared pipe topology on an independent channel. */
public final class CommonMagicTransport {
    public static final BlockCapability<Port, Direction> CAPABILITY =
            BlockCapability.createSided(UniversalMagicResources.COMMON, Port.class);
    private static boolean pipeRegistered;

    private CommonMagicTransport() { }

    public static synchronized void registerPipe() {
        if (pipeRegistered) return;
        MagicPipeResourceHooks.register("common_magic", CommonMagicPipeSegment::new, CommonMagicPipeNetwork::new);
        MagicPipeResourceHooks.registerTooltip((tier, tooltip) -> tooltip.add(Component.translatable(
                "tooltip.mekanism_magic.magic_source_pipe.common_magic_transfer")));
        pipeRegistered = true;
    }

    public static void registerMachineCapabilities(RegisterCapabilitiesEvent event) {
        if (UniversalMachineContentModule.isConversionEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
        if (UniversalMachineContentModule.isAssemblyEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
        if (UniversalMachineContentModule.isRitualEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
        if (UniversalMachineContentModule.isMatrixEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
    }

    static void registerProductionCapabilities(RegisterCapabilitiesEvent event) {
        if (UniversalProductionRegistries.isResourceEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalProductionRegistries.RESOURCE_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
        if (UniversalProductionRegistries.isCollectorEnabled()) {
            event.registerBlockEntity(CAPABILITY, UniversalProductionRegistries.COLLECTOR_TILE.get(),
                    (tile, side) -> new MachinePort(tile, tile));
        }
    }

    static void registerFactoryCapabilities(RegisterCapabilitiesEvent event) {
        for (var type : UniversalFactoryRegistries.enabledTiles()) {
            event.registerBlockEntity(CAPABILITY, type.get(), (tile, side) -> new MachinePort(tile, tile));
        }
    }

    /** A directional capability backed by the owning machine's single resource ledger. */
    public interface Port {
        boolean canReceive();
        boolean canExtract();
        int receive(int requested, boolean simulate);
        int extract(int requested, boolean simulate);
    }

    private record MachinePort(BlockEntity tile, UniversalMagicResourceHost machine) implements Port {
        @Override
        public boolean canReceive() {
            return !tile.isRemoved() && machine.acceptsResource(UniversalMagicResources.COMMON);
        }

        @Override
        public boolean canExtract() {
            return !tile.isRemoved() && machine.providesResource(UniversalMagicResources.COMMON);
        }

        @Override
        public int receive(int requested, boolean simulate) {
            return canReceive() ? machine.insertResource(UniversalMagicResources.COMMON, requested, simulate) : 0;
        }

        @Override
        public int extract(int requested, boolean simulate) {
            return canExtract() ? machine.extractResource(UniversalMagicResources.COMMON, requested, simulate) : 0;
        }
    }
}
