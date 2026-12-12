package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only module entry; JEI remains an independent optional dependency. */
public final class MalumClient {
    private static boolean listenersRegistered;
    private MalumClient() { }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(MalumRegistries.SPIRIT_INFUSION_CHAMBER_CONTAINER.get(), SpiritInfusionChamberScreen::new);
        event.register(MalumRegistries.RUNIC_INSCRIBER_CONTAINER.get(), RunicInscriberScreen::new);
        event.register(MalumRegistries.SPIRIT_REPAIR_CHAMBER_CONTAINER.get(), SpiritRepairChamberScreen::new);
        event.register(MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_CONTAINER.get(), SpiritFocusingCrucibleScreen::new);
        event.register(MalumRegistries.SOULBINDING_FURNACE_CONTAINER.get(), SoulbindingFurnaceScreen::new);
        event.register(MalumRegistries.UNCHAINED_TRANSMUTER_CONTAINER.get(), UnchainedTransmuterScreen::new);
        event.register(MalumRegistries.MINIATURE_WEEPING_WELL_CONTAINER.get(), MiniatureWeepingWellScreen::new);
        event.register(MalumRegistries.SPIRIT_RITE_ENGINE_CONTAINER.get(), SpiritRiteEngineScreen::new);
        event.register(MalumRegistries.SPIRIT_COLLECTOR_CONTAINER.get(), SpiritCollectorScreen::new);
        MalumWorldWorkSettings.register();
        if (!listenersRegistered) {
            NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent update) -> invokeJei("onRecipesUpdated", update.getRecipeManager()));
            NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut logout) -> invokeJei("onClientDisconnected", null));
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent update) -> {
                if (update.getCause() == net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC
                        && update.getRegistryKey().equals(net.minecraft.core.registries.Registries.ITEM)) {
                    invokeJei("onDataMapsUpdated", null);
                }
            });
            listenersRegistered = true;
        }
    }

    private static void invokeJei(String method, RecipeManager manager) {
        if (!ModCompatibility.loaded("jei")) return;
        try {
            Class<?> integration = Class.forName("com.example.mekanismmagic.integration.malum.client.MalumJeiIntegration");
            if (manager == null) integration.getMethod(method).invoke(null);
            else integration.getMethod(method, RecipeManager.class).invoke(null, manager);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Failed optional Malum JEI lifecycle: " + method, failure);
        }
    }
}
