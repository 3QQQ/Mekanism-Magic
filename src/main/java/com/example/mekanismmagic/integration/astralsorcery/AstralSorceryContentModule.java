package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ContentIntegrationModule;
import com.example.mekanismmagic.integration.ModCompatibility;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** The exact-version optional module is loaded only after the central compatibility gate. */
public final class AstralSorceryContentModule implements ContentIntegrationModule {
    public static final AstralSorceryContentModule INSTANCE = new AstralSorceryContentModule();
    private AstralSorceryContentModule() { }
    @Override public String modId() { return "astralsorcery"; }
    @Override public boolean isLoaded() { return ModCompatibility.astralSorceryIntegrationEnabled(); }
    @Override public boolean registersPluginItems() { return false; }

    @Override public void register(IEventBus modBus) {
        AstralSorceryRegistries.register(modBus);
        AstralAdvancedRegistries.register(modBus);
        AstralAdvancedNetworks.register();
        AstralTreeExecution.register();
        AstralImmersionStarlightReceiver.register();
        registerOptionalAeOutputs();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            AstralLightwellRecipeCatalog.refresh(event.getServer().getRecipeManager());
            AstralInfusionRecipeCatalog.refresh(event.getServer().getRecipeManager());
            AstralLiquidInteractionCatalog.refresh(event.getServer().getRecipeManager());
            MekanismMagic.LOGGER.info("Astral single-block lightwell catalog: {} live recipes",
                    AstralLightwellRecipeCatalog.scan(event.getServer().getRecipeManager()).size());
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) {
                AstralLightwellRecipeCatalog.refresh(event.getPlayerList().getServer().getRecipeManager());
                AstralInfusionRecipeCatalog.refresh(event.getPlayerList().getServer().getRecipeManager());
                AstralLiquidInteractionCatalog.refresh(event.getPlayerList().getServer().getRecipeManager());
            }
        });
    }

    private static void registerOptionalAeOutputs() {
        if (!ModCompatibility.loaded("ae2")) return;
        try {
            Class.forName("com.example.mekanismmagic.integration.ae2.Ae2AstralOutputExtension")
                    .getMethod("register").invoke(null);
        } catch (ClassNotFoundException omittedBridge) {
            MekanismMagic.LOGGER.warn("AE2 is present but this build omits the optional Astral fluid-output bridge");
        } catch (java.lang.reflect.InvocationTargetException failure) {
            throw new IllegalStateException("Astral AE2 fluid-output registration failed", failure.getCause());
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Cannot register the optional Astral AE2 fluid-output bridge", failure);
        }
    }
}
