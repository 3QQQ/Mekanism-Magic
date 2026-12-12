package com.example.mekanismmagic.integration;

import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauIntegration;
import com.example.mekanismmagic.integration.common.entity.EntityContainerRegistry;
import com.example.mekanismmagic.integration.common.entity.EntityContainerAdapter;
import com.example.mekanismmagic.integration.common.entity.component.EnderLeadEntityContainerAdapter;
import com.example.mekanismmagic.integration.common.entity.component.IndustrialForegoingEntityContainerAdapter;
import com.example.mekanismmagic.integration.common.entity.component.JustDireThingsEntityContainerAdapter;
import com.example.mekanismmagic.integration.common.entity.component.EnderIoEntityContainerAdapter;
import com.example.mekanismmagic.integration.occultism.OccultismContentModule;
import com.example.mekanismmagic.integration.occultism.OccultismEntityContainerAdapter;
import net.neoforged.bus.api.IEventBus;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Registers optional integrations through stable common extension points.
 */
public final class IntegrationBootstrap {
    private static final List<ContentIntegrationModule> BUILTIN_CONTENT_MODULES =
            List.of(OccultismContentModule.INSTANCE,
                    com.example.mekanismmagic.integration.universal.UniversalMachineContentModule.INSTANCE,
                    com.example.mekanismmagic.integration.universal.UniversalProductionContentModule.INSTANCE);
    private static boolean initialized;

    private IntegrationBootstrap() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        if (ModCompatibility.occultismLoaded()) {
            EntityContainerRegistry.register(
                    OccultismEntityContainerAdapter.INSTANCE);
        }
        if (ModCompatibility.arsNouveauLoaded()) {
            EntityContainerRegistry.register(ArsNouveauIntegration.INSTANCE);
        }
        for (EntityContainerAdapter adapter : List.of(
                EnderLeadEntityContainerAdapter.INSTANCE,
                IndustrialForegoingEntityContainerAdapter.INSTANCE,
                JustDireThingsEntityContainerAdapter.INSTANCE,
                EnderIoEntityContainerAdapter.INSTANCE)) {
            if (ModCompatibility.loaded(adapter.modId())) {
                EntityContainerRegistry.register(adapter);
            }
        }
        initialized = true;
    }

    public static void registerContent(IEventBus modBus) {
        List<ContentIntegrationModule> modules = new ArrayList<>();
        for (String[] target : List.of(
                new String[]{ModCompatibility.MALUM, "malum.MalumContentModule"},
                new String[]{ModCompatibility.GOETY, "goety.GoetyContentModule"},
                new String[]{ModCompatibility.ASTRAL_SORCERY, "astralsorcery.AstralSorceryContentModule"})) {
            if (ModCompatibility.verifiedIntegrationEnabled(target[0])) {
                optionalModule(target[1]).filter(ContentIntegrationModule::isLoaded).ifPresent(modules::add);
            }
        }
        for (ContentIntegrationModule module : BUILTIN_CONTENT_MODULES) {
            if (module.isLoaded()) {
                modules.add(module);
            }
        }
        if (ModCompatibility.arsNouveauMachineContentEnabled()) {
            optionalModule("arsnouveau.ArsNouveauContentModule")
                    .filter(ContentIntegrationModule::isLoaded)
                    .ifPresent(modules::add);
        }
        if (ModCompatibility.naturesAuraLoaded()) {
            optionalModule("naturesaura.NaturesAuraContentModule")
                    .filter(ContentIntegrationModule::isLoaded)
                    .ifPresent(modules::add);
        }
        if (ModCompatibility.forbiddenArcanusLoaded()) {
            ModCompatibility.requireForbiddenContentVersions(
                    ModCompatibility.installedVersion(ModCompatibility.FORBIDDEN_ARCANUS).orElse(null),
                    ModCompatibility.installedVersion(ModCompatibility.VALHELSIA_CORE).orElse(null));
            if (ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
                optionalModule("forbiddenarcanus.ForbiddenArcanusContentModule")
                        .filter(ContentIntegrationModule::isLoaded)
                        .ifPresent(modules::add);
            }
        }
        if (modules.isEmpty()) {
            return;
        }
        if (ModCompatibility.magicPipesEnabled()) {
            com.example.mekanismmagic.integration.common.network
                    .MagicPipeRegistries.register(modBus);
        }
        if (modules.stream().anyMatch(
                ContentIntegrationModule::registersPluginItems)) {
            com.example.mekanismmagic.MekanismMagic.PLUGIN_ITEMS
                    .register(modBus);
        }
        if (modules.stream().anyMatch(
                ContentIntegrationModule::registersGameContent)) {
            com.example.mekanismmagic.MekanismMagic.CREATIVE_TABS
                    .register(modBus);
        }
        if (ModCompatibility.occultismLoaded() || ModCompatibility.goetyIntegrationEnabled()) {
            com.example.mekanismmagic.MekanismMagic.RITUAL_ITEMS.register(modBus);
        }
        modules.forEach(module -> module.register(modBus));
        if (ModCompatibility.magicPipesEnabled()) {
            // Its ledger uses common point identities only. Keep it readable
            // when F&A is temporarily absent but shared pipes still exist for
            // Source/Aura; otherwise a save would erase cached essence shares.
            com.example.mekanismmagic.integration.forbiddenarcanus.pipe
                    .MagicPipeEssenceIntegration.register();
            com.example.mekanismmagic.integration.common.resource.pipe
                    .MagicPipeLumenIntegration.register();
            com.example.mekanismmagic.integration.universal.CommonMagicTransport.registerPipe();
        }
    }

    private static java.util.Optional<ContentIntegrationModule> optionalModule(
            String className) {
        try {
            Class<?> moduleClass = Class.forName(
                    "com.example.mekanismmagic.integration." + className);
            Field instance = moduleClass.getField("INSTANCE");
            return java.util.Optional.of(
                    (ContentIntegrationModule) instance.get(null));
        } catch (ReflectiveOperationException | LinkageError failure) {
            // The caller has already established that the target mod is
            // loaded. Silently returning here leaves registries absent while
            // client/JEI hooks still see the dependency, producing a much
            // harder-to-diagnose half-registered game. Fail at startup with
            // the actual compatibility error instead.
            throw new IllegalStateException(
                    "Failed to load optional content module " + className,
                    failure);
        }
    }
}
