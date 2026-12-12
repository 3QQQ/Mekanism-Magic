package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ContentIntegrationModule;
import com.example.mekanismmagic.integration.ModCompatibility;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceCapabilities;

/** Registers each processing profile when its native recipe family is present. */
public final class UniversalMachineContentModule implements ContentIntegrationModule {
    public static final UniversalMachineContentModule INSTANCE = new UniversalMachineContentModule();
    private boolean registered;

    private UniversalMachineContentModule() { }

    @Override public String modId() { return MekanismMagic.MOD_ID; }

    @Override public boolean isLoaded() {
        return isConversionEnabled() || isAssemblyEnabled() || isRitualEnabled();
    }

    public static boolean isConversionEnabled() {
        return EarlyMagicSource.supports(UniversalMachineProfile.CONVERSION);
    }

    public static boolean isAssemblyEnabled() {
        return EarlyMagicSource.supports(UniversalMachineProfile.ASSEMBLY);
    }

    public static boolean isRitualEnabled() {
        return EarlyMagicSource.supports(UniversalMachineProfile.RITUAL);
    }

    public static boolean isMatrixEnabled() {
        return ModCompatibility.occultismLoaded() || ModCompatibility.naturesAuraLoaded()
                || ModCompatibility.arsNouveauMachineContentEnabled() || ModCompatibility.forbiddenArcanusIntegrationEnabled();
    }

    @Override public boolean registersGameContent() { return true; }

    @Override public boolean registersPluginItems() { return false; }

    @Override public synchronized void register(IEventBus modBus) {
        if (!registered && isLoaded()) {
            UniversalMachineRegistries.register(modBus);
            UniversalFactoryRegistries.register(modBus);
            modBus.addListener(UniversalMachineContentModule::registerFactoryCapabilities);
            modBus.addListener(UniversalMachineContentModule::registerFluidPorts);
            registered = true;
        }
    }

    private static void registerFluidPorts(RegisterCapabilitiesEvent event) {
        var capability = net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK;
        if (isConversionEnabled()) event.registerBlockEntity(capability,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_TILE.get(), (tile, side) -> tile.fluidPort(side));
        if (isAssemblyEnabled()) event.registerBlockEntity(capability,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_TILE.get(), (tile, side) -> tile.fluidPort(side));
        if (isRitualEnabled()) event.registerBlockEntity(capability,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_TILE.get(), (tile, side) -> tile.fluidPort(side));
        for (var factory : UniversalFactoryRegistries.enabledTiles()) {
            event.registerBlockEntity(capability, factory.get(), (tile, side) -> tile.fluidPort(side));
        }
    }

    private static void registerFactoryCapabilities(RegisterCapabilitiesEvent event) {
        CommonMagicTransport.registerFactoryCapabilities(event);
        if (ModCompatibility.arsNouveauMachineContentEnabled()) UniversalArsAdapter.registerFactoryCapabilities(event);
        if (ModCompatibility.naturesAuraLoaded()) UniversalNatureAdapter.registerFactoryCapabilities(event);
        if (ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            for (var type : UniversalFactoryRegistries.enabledTiles()) {
                event.registerBlockEntity(EssenceResourceCapabilities.ESSENCE, type.get(), (tile, side) -> tile);
            }
        }
    }
}
