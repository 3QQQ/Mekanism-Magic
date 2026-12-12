package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ContentIntegrationModule;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceCapabilities;
import com.example.mekanismmagic.integration.common.resource.LumenResourceCapabilities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Registration of the two production machines for any supported native mod. */
public enum UniversalProductionContentModule implements ContentIntegrationModule {
    INSTANCE;

    @Override public String modId() { return MekanismMagic.MOD_ID; }
    @Override public boolean isLoaded() { return UniversalProductionRegistries.isEnabled(); }
    @Override public boolean registersPluginItems() { return true; }

    @Override
    public void register(IEventBus modBus) {
        UniversalMachineRegistries.registerDataComponents(modBus);
        UniversalProductionRegistries.register(modBus);
        modBus.addListener(UniversalProductionContentModule::registerPorts);
    }

    private static void registerPorts(RegisterCapabilitiesEvent event) {
        CommonMagicTransport.registerProductionCapabilities(event);
        if (ModCompatibility.arsNouveauMachineContentEnabled()) {
            UniversalArsAdapter.registerProductionCapabilities(event);
        }
        if (ModCompatibility.naturesAuraLoaded()) {
            UniversalNatureAdapter.registerProductionCapabilities(event);
        }
        if (UniversalProductionRegistries.isResourceEnabled()) {
            if (ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
                event.registerBlockEntity(EssenceResourceCapabilities.ESSENCE,
                        UniversalProductionRegistries.RESOURCE_TILE.get(), (tile, side) -> tile);
            }
            if (ModCompatibility.astralSorceryIntegrationEnabled()) {
                event.registerBlockEntity(LumenResourceCapabilities.LUMEN,
                        UniversalProductionRegistries.RESOURCE_TILE.get(), (tile, side) -> tile);
            }
            if (ModCompatibility.astralSorceryIntegrationEnabled() || ModCompatibility.forbiddenArcanusIntegrationEnabled()
                    && com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.available()) {
                event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                        UniversalProductionRegistries.RESOURCE_TILE.get(), (tile, side) -> tile.legacyStarlightRecovery());
            }
        }
    }
}
