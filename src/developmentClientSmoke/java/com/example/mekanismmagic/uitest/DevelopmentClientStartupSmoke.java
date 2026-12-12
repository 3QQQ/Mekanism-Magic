package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Opt-in title-screen acceptance, isolated from both normal play and every mod JAR. */
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
@SuppressWarnings("removal")
public final class DevelopmentClientStartupSmoke {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("mekanism_magic.development_startup");
    private static final List<String> NEW_MODS = List.of("malum", "goety", "astralsorcery");
    private static final List<String> NEW_BLOCKS = List.of("spirit_infusion_chamber", "runic_inscriber",
            "spirit_repair_chamber", "cursed_infusion_chamber", "soul_absorption_chamber",
            "soul_mending_chamber", "starlight_condenser", "starlight_infusion_chamber", "dual_fluid_reactor",
            "grim_infusion_chamber", "spirit_focusing_crucible", "starlight_immersion_vat", "witch_brewing_vat",
                "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix", "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler", "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester");
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final Map<String, String> EXPECTED = new TreeMap<>();
    private static boolean initialized, stopping, modelsRequested;
    private static int ticks, overlayTicks, titleTicks;
    private static long startedAt;

    private DevelopmentClientStartupSmoke() { }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        if (!ENABLED || System.getProperty("mekanism_magic.development_migration") != null
                || System.getProperty(DevelopmentMohistClient.FLAG) != null) return;
        NeoForge.EVENT_BUS.addListener(DevelopmentClientStartupSmoke::tick);
        event.enqueueWork(() -> {
            startedAt = System.currentTimeMillis();
            var mc = Minecraft.getInstance();
            GLFW.glfwHideWindow(mc.getWindow().getWindow());
            mc.options.pauseOnLostFocus = false;
            // The test has its own options file. Do not make a first-launch
            // accessibility page look like a failed mod load or force a TitleScreen.
            mc.options.onboardAccessibility = false;
            REPORT.put("hiddenWindow", true);
            REPORT.put("worldOpened", false);
            REPORT.put("tickBudget", 2_000);
            REPORT.put("tickBudgetIncludesLoadingOverlay", false);
            REPORT.put("wallClockBudgetMillis", 300_000L);
            try {
                readManifest();
                initialized = true;
            } catch (Throwable failure) {
                finish(failure);
            }
        });
    }

    private static void readManifest() throws Exception {
        String name = System.getProperty("mekanism_magic.development_startup_manifest", "");
        require(!name.isBlank(), "No verified development runtime manifest was supplied");
        Path path = Path.of(name).toAbsolutePath().normalize();
        byte[] bytes = Files.readAllBytes(path);
        var manifest = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        require(manifest.has("mods") && manifest.get("mods").isJsonArray(), "Runtime manifest has no mods array");
        for (var element : manifest.getAsJsonArray("mods")) {
            var mod = element.getAsJsonObject();
            String id = mod.get("id").getAsString();
            require(!id.isBlank() && !EXPECTED.containsKey(id), "Empty or duplicate expected mod ID: " + id);
            String version = mod.has("version") && !mod.get("version").isJsonNull()
                    ? mod.get("version").getAsString() : null;
            // A null version is intentional for a manifest placeholder which
            // cannot be resolved without FML. Its ID must still really load.
            EXPECTED.put(id, version);
        }
        require(!EXPECTED.isEmpty(), "The full development runtime manifest is empty");
        for (String id : NEW_MODS) require(EXPECTED.containsKey(id), "Full runtime omitted " + id);
        EXPECTED.putIfAbsent(MekanismMagic.MOD_ID,
                System.getProperty("mekanism_magic.development_startup_version"));
        REPORT.put("manifest", path.toString());
        REPORT.put("manifestSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        REPORT.put("expectedVersions", new LinkedHashMap<>(EXPECTED));
        REPORT.put("expectedModIds", List.copyOf(EXPECTED.keySet()));
    }

    private static void tick(ClientTickEvent.Post event) {
        if (!initialized || stopping) return;
        var mc = Minecraft.getInstance();
        try {
            require(System.currentTimeMillis() - startedAt <= 300_000L,
                    "Full development startup timed out at " + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
            require(mc.level == null && mc.player == null && mc.getSingleplayerServer() == null,
                    "The title-screen probe unexpectedly opened a world");
            if (modelsRequested) return;
            if (mc.getOverlay() != null) { overlayTicks++; titleTicks = 0; return; }
            require(++ticks <= 2_000, "Full development startup exceeded its active tick budget");
            if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) {
                // Use the actual vanilla Continue callback if it was queued
                // before client setup; never bypass an error or mod-loading screen.
                REPORT.put("accessibilityOnboardingDismissed", true);
                onboarding.onClose();
                return;
            }
            if (mc.screen instanceof TitleScreen) {
                if (++titleTicks >= 10) {
                    inspectLoadedMods();
                    REPORT.put("screen", mc.screen.getClass().getName());
                    REPORT.put("mainMenuReached", true);
                    REPORT.put("stableTitleTicks", titleTicks);
                    REPORT.put("selectedResourcePacks", List.copyOf(mc.getResourcePackRepository().getSelectedIds()));
                    if (Boolean.getBoolean("mekanism_magic.development_model_acceptance")) {
                        require(mc.getResourcePackRepository().getSelectedIds().stream().noneMatch(id -> id.startsWith("file/")),
                                "Builtin-model acceptance retained an external resource pack");
                        var models = ExtendedMachineModelAcceptance.inspect(mc, Path.of(
                                System.getProperty("mekanism_magic.development_model_manifest")));
                        REPORT.put("modelAcceptance", models);
                        modelsRequested = true;
                        ExtendedMachineModelAcceptance.capture(mc, capture -> {
                            models.putAll(capture);
                            finish(null);
                        }, DevelopmentClientStartupSmoke::finish);
                        return;
                    }
                    finish(null);
                }
                return;
            }
            titleTicks = 0;
            if (mc.screen != null) {
                String type = mc.screen.getClass().getSimpleName();
                require(!type.contains("Error") && !type.contains("Disconnected") && !type.contains("Crash"),
                        "Client startup displayed " + type + ": " + mc.screen.getTitle().getString());
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private static void inspectLoadedMods() {
        Map<String, String> loaded = new TreeMap<>();
        ModList.get().getMods().forEach(mod -> loaded.put(mod.getModId(), mod.getVersion().toString()));
        List<String> missing = EXPECTED.keySet().stream().filter(id -> !loaded.containsKey(id)).toList();
        List<String> mismatches = new ArrayList<>();
        List<String> unresolvedExpectedVersions = new ArrayList<>();
        EXPECTED.forEach((id, version) -> {
            if (version == null || version.isBlank()) unresolvedExpectedVersions.add(id);
            else if (loaded.containsKey(id) && !version.equals(loaded.get(id)))
                mismatches.add(id + ": expected " + version + ", loaded " + loaded.get(id));
        });
        REPORT.put("loadedVersions", loaded);
        REPORT.put("loadedModIds", List.copyOf(loaded.keySet()));
        REPORT.put("missingModIds", missing);
        REPORT.put("versionMismatches", mismatches);
        REPORT.put("unresolvedExpectedVersions", unresolvedExpectedVersions);
        require(missing.isEmpty(), "The full development client omitted mods: " + missing);
        require(mismatches.isEmpty(), "The development client selected unexpected mod versions: " + mismatches);
        Map<String, Boolean> newMods = new LinkedHashMap<>();
        for (String id : NEW_MODS) {
            require(ModList.get().isLoaded(id), "Missing new compatibility mod: " + id);
            newMods.put(id, true);
        }
        List<String> registered = NEW_BLOCKS.stream().filter(id -> BuiltInRegistries.BLOCK.getOptional(
                ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id)).isPresent()).toList();
        REPORT.put("newCompatibilityModsLoaded", newMods);
        REPORT.put("registeredCompatibilityBlocks", registered);
        require(registered.size() == NEW_BLOCKS.size(), "New compatibility machine registrations are missing: "
                + NEW_BLOCKS.stream().filter(id -> !registered.contains(id)).toList());
        REPORT.put("allPrimaryModsLoaded", true);
        REPORT.put("allNineNewMachinesRegistered", true);
        REPORT.put("allCompatibilityMachinesRegistered", true);
        REPORT.put("compatibilityMachineCount", NEW_BLOCKS.size());
    }

    private static void finish(Throwable failure) {
        if (stopping) return;
        stopping = true;
        var mc = Minecraft.getInstance();
        REPORT.put("status", failure == null ? "PASS" : "FAIL");
        REPORT.put("ticks", ticks);
        REPORT.put("loadingOverlayTicks", overlayTicks);
        REPORT.put("elapsedMillis", System.currentTimeMillis() - startedAt);
        REPORT.put("autoStop", true);
        if (failure != null) {
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            REPORT.put("failure", trace.toString());
            LOGGER.error("Full development startup acceptance failed", failure);
        }
        try {
            Path path = mc.gameDirectory.toPath().resolve("development-startup.json");
            Files.createDirectories(path.getParent());
            Files.writeString(path, new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(REPORT), StandardCharsets.UTF_8);
            LOGGER.info("Full development startup acceptance: {}", REPORT.get("status"));
        } catch (Exception writingFailure) {
            // The Gradle task requires a fresh PASS receipt, so a failed write
            // cannot be mistaken for successful startup even after a clean stop.
            LOGGER.error("Could not write development startup receipt", writingFailure);
        } finally {
            mc.execute(mc::stop);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
