package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ContentIntegrationModule;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Optional Goety 3.2.1 content; never linked by the common machine loop. */
public final class GoetyContentModule implements ContentIntegrationModule {
    public static final GoetyContentModule INSTANCE = new GoetyContentModule();

    private GoetyContentModule() { }

    @Override public String modId() { return "goety"; }
    @Override public boolean isLoaded() {
        return com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled();
    }
    @Override public boolean registersPluginItems() { return false; }

    @Override
    public void register(IEventBus modBus) {
        GoetyRegistries.register(modBus);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var recipes = CursedInfusionRecipeBridge.scan(event.getServer().getRecipeManager());
            MekanismMagic.LOGGER.info("Goety compact cursed infusion: {} loaded non-grim recipes", recipes.size());
            var vat = WitchBrewingVatRecipeBridge.catalog(event.getServer().getRecipeManager());
            MekanismMagic.LOGGER.info("Goety witch brewing vat: {} native cauldron definitions, {} native brewing definitions plus native BrewEffects/modifiers",
                    vat.crafts().size(), vat.brews().size());
            MekanismMagic.LOGGER.info("Goety four-lane grim infusion: {} loaded normal and grim recipes",
                    GrimInfusionRecipeBridge.scan(event.getServer().getRecipeManager()).size());
            MekanismMagic.LOGGER.info("Goety compact soul absorption: {} loaded material recipes plus native totem transfer",
                    SoulAbsorptionRecipeBridge.scan(event.getServer().getRecipeManager()).size());
            MekanismMagic.LOGGER.info("Goety remaining compact machines: {} brazier, {} world pulverization, {} six-family ritual definitions; {} paid structure profiles",
                    NecroticFabricationRecipeBridge.scan(event.getServer().getRecipeManager()).size(),
                    PulverizationRecipeBridge.scan(event.getServer().getRecipeManager()).size(),
                    DarkRitualRecipeBridge.scan(event.getServer().getRecipeManager()).size(), DarkRitualStructureModules.Profile.values().length);
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) {
                CursedInfusionRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                GrimInfusionRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                SoulAbsorptionRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                WitchBrewingVatRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                NecroticFabricationRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                PulverizationRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
                DarkRitualRecipeBridge.refresh(event.getPlayerList().getServer().getRecipeManager());
            }
        });
    }
}
