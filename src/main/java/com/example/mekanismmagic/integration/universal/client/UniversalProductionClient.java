package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class UniversalProductionClient {
    private UniversalProductionClient() { }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        if (UniversalProductionRegistries.isResourceEnabled()) {
            event.register(UniversalProductionRegistries.RESOURCE_CONTAINER.get(), UniversalResourceScreen::new);
        }
        if (UniversalProductionRegistries.isCollectorEnabled()) {
            event.register(UniversalProductionRegistries.COLLECTOR_CONTAINER.get(), UniversalCollectorScreen::new);
        }
    }
}
