package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.goety.CursedInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.GrimInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** No JEI type is linked here: machines remain usable without a recipe viewer. */
public final class GoetyClient {
    private static boolean listenersRegistered;
    private GoetyClient() { }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GoetyRegistries.NECROTIC_FABRICATOR_CONTAINER.get(),NecroticFabricatorScreen::new);
        event.register(GoetyRegistries.PULVERIZATION_ACTUATOR_CONTAINER.get(),PulverizationActuatorScreen::new);
        event.register(GoetyRegistries.DARK_RITUAL_MATRIX_CONTAINER.get(),DarkRitualMatrixScreen::new);
        event.register(GoetyRegistries.CURSED_INFUSION_CHAMBER_CONTAINER.get(), CursedInfusionChamberScreen::new);
        event.register(GoetyRegistries.GRIM_INFUSION_CHAMBER_CONTAINER.get(), GrimInfusionChamberScreen::new);
        event.register(GoetyRegistries.WITCH_BREWING_VAT_CONTAINER.get(), WitchBrewingVatScreen::new);
        event.register(GoetyRegistries.SOUL_ABSORPTION_CHAMBER_CONTAINER.get(), SoulAbsorptionChamberScreen::new);
        event.register(GoetyRegistries.SOUL_MENDING_CHAMBER_CONTAINER.get(), SoulMendingChamberScreen::new);
        if (!listenersRegistered) {
            WitchBrewingVatSettings.register();
            GoetyWorldMachineSettings.register();
            NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent update) -> {
                CursedInfusionRecipeBridge.refresh(update.getRecipeManager());
                GrimInfusionRecipeBridge.refresh(update.getRecipeManager());
                WitchBrewingVatRecipeBridge.refresh(update.getRecipeManager());
                com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.refresh(update.getRecipeManager());
                com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.refresh(update.getRecipeManager());
                com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.refresh(update.getRecipeManager());
                com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.refresh(update.getRecipeManager());
                invokeJei("onRecipesUpdated", RecipeManager.class, update.getRecipeManager());
            });
            NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut logout) -> {
                GrimInfusionRecipeBridge.clear();
                WitchBrewingVatRecipeBridge.clear();
                invokeJei("onClientDisconnected", null, null);
            });
            listenersRegistered = true;
        }
    }

    /** The first chamber deliberately uses its eight-state block model. */
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) { }

    private static void invokeJei(String method, Class<?> parameterType, Object argument) {
        if (!ModCompatibility.loaded("jei")) return;
        try {
            Class<?> type = Class.forName("com.example.mekanismmagic.integration.goety.client.GoetyJeiIntegration");
            if (parameterType == null) type.getMethod(method).invoke(null);
            else type.getMethod(method, parameterType).invoke(null, argument);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Failed optional Goety JEI lifecycle: " + method, failure);
        }
    }
}
