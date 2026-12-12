package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralLightwellRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralInfusionRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRegistries;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client hook with no hard JEI dependency; static blockstate rendering needs no BER. */
public final class AstralSorceryClientRegistration {
    private static boolean listenersRegistered;
    private AstralSorceryClientRegistration() { }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(AstralSorceryRegistries.STARLIGHT_CONDENSER_CONTAINER.get(), StarlightCondenserScreen::new);
        event.register(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_CONTAINER.get(), StarlightInfusionChamberScreen::new);
        event.register(AstralSorceryRegistries.DUAL_FLUID_REACTOR_CONTAINER.get(), DualFluidReactorScreen::new);
        event.register(AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_CONTAINER.get(), StarlightImmersionVatScreen::new);
        for (var kind : AstralAdvancedMachineKind.values()) event.register(AstralAdvancedRegistries.menu(kind).get(), AstralAdvancedMachineScreen::new);
        AstralAdvancedMachineSettings.register();
        if (!listenersRegistered) {
            NeoForge.EVENT_BUS.addListener(AstralSorceryClientRegistration::recipesUpdated);
            NeoForge.EVENT_BUS.addListener(AstralSorceryClientRegistration::disconnected);
            listenersRegistered = true;
        }
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) { }

    private static void recipesUpdated(RecipesUpdatedEvent event) {
        AstralLightwellRecipeCatalog.refresh(event.getRecipeManager());
        AstralInfusionRecipeCatalog.refresh(event.getRecipeManager());
        AstralLiquidInteractionCatalog.refresh(event.getRecipeManager());
        invokeJei("onRecipesUpdated");
    }

    private static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        invokeJei("onClientDisconnected");
    }

    private static void invokeJei(String method) {
        if (!ModCompatibility.loaded("jei")) return;
        try {
            Class.forName("com.example.mekanismmagic.integration.astralsorcery.client."
                    + "AstralSorceryJeiRegistration").getMethod(method).invoke(null);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Astral JEI lifecycle failed: " + method, failure);
        }
    }
}
