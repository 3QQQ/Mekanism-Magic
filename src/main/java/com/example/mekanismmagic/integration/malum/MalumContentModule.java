package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ContentIntegrationModule;
import com.example.mekanismmagic.integration.ModCompatibility;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Optional Malum content, initialized only when its verified dependency is present. */
public final class MalumContentModule implements ContentIntegrationModule {
    public static final MalumContentModule INSTANCE = new MalumContentModule();
    private boolean registered;

    private MalumContentModule() { }
    @Override public String modId() { return "malum"; }
    @Override public boolean isLoaded() { return ModCompatibility.malumIntegrationEnabled(); }
    @Override public boolean registersPluginItems() { return false; }

    @Override
    public synchronized void register(IEventBus modBus) {
        if (registered || !isLoaded()) return;
        MalumRuntimeCompatibility.requireSupportedRuntime();
        MalumRegistries.register(modBus);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> refresh(event.getServer()));
        NeoForge.EVENT_BUS.addListener(MalumContentModule::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(MalumContentModule::onFocusingTool);
        NeoForge.EVENT_BUS.addListener(MalumWorldWorkEvents::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(MalumWorldWorkEvents::onEntityTick);
        NeoForge.EVENT_BUS.addListener(MalumWorldWorkEvents::afterEntityTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> MalumRecipeCatalog.clear());
        registered = true;
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) refresh(event.getPlayerList().getServer());
    }

    private static void onFocusingTool(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(com.sammy.malum.registry.common.MalumTags.ItemTags.IS_ARTIFICE_TOOL)
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof SpiritFocusingCrucibleBlockEntity machine)) return;
        if (!mekanism.common.lib.security.BlockSecurityUtils.get().canAccess(event.getEntity(), event.getLevel(), event.getPos(),
                event.getLevel().getBlockState(event.getPos()), machine)) return;
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) machine.tune(level);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    private static void refresh(net.minecraft.server.MinecraftServer server) {
        var snapshot = MalumRecipeCatalog.refresh(server.getRecipeManager(), server.registryAccess());
        com.example.mekanismmagic.integration.universal.UniversalProcessRecipe.invalidate(server.getRecipeManager());
        MekanismMagic.LOGGER.info("Malum 1.8.2 infusion catalog revision {}: {} accepted, {} skipped",
                snapshot.revision(), snapshot.recipes().size(), snapshot.skipped().size());
        MekanismMagic.LOGGER.info("Malum compact recipes: {} runeworking, {} loaded spirit repairs",
                snapshot.runicRecipes().size(), snapshot.repairRecipes().size());
    }
}
