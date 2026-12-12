package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedNetworks;
import com.example.mekanismmagic.item.MagicCreativeTabOrder;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import hellfirepvp.astralsorcery.common.lib.DataAS;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNetworkHelper;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNode;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkLevelHelper;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.lwjgl.glfw.GLFW;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/** Real integrated-server/player regression; this opt-in fixture is never included in the mod JAR. */
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
@SuppressWarnings("removal")
public final class DevelopmentHeldMachineSmoke {
    private static final List<String> MACHINES = List.of("spirit_infusion_chamber", "cursed_infusion_chamber",
            "starlight_condenser", "soul_absorption_chamber", "starlight_infusion_chamber",
            "runic_inscriber", "spirit_repair_chamber", "soul_mending_chamber", "dual_fluid_reactor", "grim_infusion_chamber",
            "spirit_focusing_crucible", "starlight_immersion_vat", "witch_brewing_vat",
            "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector",
            "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix",
            "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler",
            "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber",
            "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station",
            "starmetal_chiseling_workbench", "tree_beacon_harvester");
    private static final List<String> ALTARS = List.of("illumination_altar_assembler", "resonance_altar_assembler",
            "luminance_altar_assembler", "radiance_altar_assembler");
    private static final List<String> CREATIVE_GROUP_ORDER = List.of("common", "ae2", "occultism", "ars_nouveau",
            "naturesaura", "forbidden_arcanus", "malum", "goety", "astralsorcery");
    private static final BlockPos ALTAR_POS = new BlockPos(2, 80, 0);
    private static final int STABLE_TICKS = 20;
    private static final int MIN_HAND_FRAMES = 5;
    private static final String RESTORE_MARKER = "held_machine_smoke_restore_marker";
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<Map<String, Object>> HELD = new ArrayList<>();
    private static final List<Map<String, Object>> ALTAR_CASES = new ArrayList<>();
    private static final Map<String, String> EXPECTED_MODS = new TreeMap<>();
    private static Phase phase = Phase.TITLE;
    private static Path reportPath;
    private static long startedAt;
    private static int ticks, phaseTicks, titleTicks, machineIndex, altarIndex, selectionSerial, clientHeldTicks, handFrames;
    private static boolean worldRequested, requestPending;
    private static volatile boolean initialized, stopping;
    private static String worldName;
    private static Map<String, Object> altarCase;
    private static volatile UUID playerId;
    private static volatile Selection selection;
    private static volatile HeldObservation heldObservation;
    private static volatile AltarExpectation altarExpectation;
    private static volatile AltarObservation altarObservation;
    // These counters and identities belong exclusively to the integrated server thread.
    private static int observedSelection = -1, serverHeldTicks, observedAltar = -1, altarServerTicks;
    private static BlockEntity observedAltarTile;

    private DevelopmentHeldMachineSmoke() { }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        if (!Boolean.getBoolean("mekanism_magic.development_held_machine")) return;
        NeoForge.EVENT_BUS.addListener(DevelopmentHeldMachineSmoke::tick);
        NeoForge.EVENT_BUS.addListener(DevelopmentHeldMachineSmoke::serverTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, DevelopmentHeldMachineSmoke::renderHand);
        event.enqueueWork(() -> {
            startedAt = System.currentTimeMillis();
            var mc = Minecraft.getInstance();
            try {
                validateIsolation(mc);
                readManifest();
                require(MACHINES.size() == 35 && new HashSet<>(MACHINES).size() == 35,
                        "Held regression requires all 35 unique compatibility machines");
                require(!Boolean.getBoolean("mekanism_magic.development_startup")
                                && !Boolean.getBoolean("mekanism_magic.extended_compat_ui"),
                        "World regression must not run alongside another automatic client fixture");
                GLFW.glfwHideWindow(mc.getWindow().getWindow());
                mc.options.pauseOnLostFocus = false;
                mc.options.onboardAccessibility = false;
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.framerateLimit().set(60);
                REPORT.put("status", "RUNNING");
                REPORT.put("machineCount", MACHINES.size());
                REPORT.put("expectedAltarCount", ALTARS.size());
                REPORT.put("heldMachines", HELD);
                REPORT.put("altarCases", ALTAR_CASES);
                REPORT.put("worldOpened", false);
                REPORT.put("usesFakePlayer", false);
                REPORT.put("usesGuiItemRendering", false);
                REPORT.put("stableTickRequirement", STABLE_TICKS);
                REPORT.put("handFrameRequirement", MIN_HAND_FRAMES);
                initialized = true;
                writeReport();
            } catch (Throwable failure) { finish(failure); }
        });
    }

    private static void validateIsolation(Minecraft mc) throws Exception {
        String projectName = System.getProperty("mekanism_magic.development_held_machine_project", "");
        String directoryName = System.getProperty("mekanism_magic.development_held_machine_directory", "");
        require(!projectName.isBlank() && !directoryName.isBlank(), "Missing explicit isolated world/run directory");
        Path project = Path.of(projectName).toRealPath();
        Path expected = Path.of(directoryName).toRealPath();
        Path actual = mc.gameDirectory.toPath().toRealPath();
        Path build = project.resolve("build").toRealPath();
        require(expected.startsWith(build) && !expected.equals(build) && actual.equals(expected),
                "Held regression may create worlds only in its dedicated project/build directory: " + actual);
        require(mc.level == null && mc.player == null && mc.getSingleplayerServer() == null,
                "Held regression cannot attach to a previously opened world");
        reportPath = actual.resolve("development-held-machine.json");
        REPORT.put("gameDirectory", actual.toString());
        REPORT.put("isolatedBuildDirectory", true);
    }

    private static void readManifest() throws Exception {
        String manifestName = System.getProperty("mekanism_magic.development_startup_manifest", "");
        require(!manifestName.isBlank(), "Full development runtime manifest was not supplied");
        Path manifestPath = Path.of(manifestName).toAbsolutePath().normalize();
        byte[] bytes = Files.readAllBytes(manifestPath);
        var manifest = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        require("PASS".equals(manifest.get("status").getAsString()), "Full development runtime was not verified");
        for (var entry : manifest.getAsJsonArray("mods")) {
            var mod = entry.getAsJsonObject();
            String id = mod.get("id").getAsString();
            require(!id.isBlank() && !EXPECTED_MODS.containsKey(id), "Duplicate or empty runtime mod ID: " + id);
            EXPECTED_MODS.put(id, mod.has("version") && !mod.get("version").isJsonNull()
                    ? mod.get("version").getAsString() : null);
        }
        for (String id : List.of("mekanism", "mekenergistics", "ae2", "astralsorcery", "malum", "goety"))
            require(EXPECTED_MODS.containsKey(id), "Full development runtime omitted " + id);
        REPORT.put("manifest", manifestPath.toString());
        REPORT.put("manifestSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        REPORT.put("expectedModIds", List.copyOf(EXPECTED_MODS.keySet()));
    }

    private static void inspectLoadedModsAndMachines() {
        Map<String, String> loaded = new TreeMap<>();
        ModList.get().getMods().forEach(mod -> loaded.put(mod.getModId(), mod.getVersion().toString()));
        EXPECTED_MODS.forEach((id, version) -> {
            require(loaded.containsKey(id), "Client omitted full-runtime mod " + id);
            require(version == null || version.isBlank() || version.equals(loaded.get(id)),
                    "Client loaded wrong version of " + id + ": " + loaded.get(id) + " != " + version);
        });
        for (String id : MACHINES) {
            var key = key(id);
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow(() -> new AssertionError("Missing machine block " + key));
            var item = BuiltInRegistries.ITEM.getOptional(key).orElseThrow(() -> new AssertionError("Missing machine item " + key));
            require(!new ItemStack(block).isEmpty() && block.asItem() == item, "Machine block/item mismatch " + key);
        }
        REPORT.put("loadedVersions", loaded);
        REPORT.put("allManifestModsLoaded", true);
    }

    private static void tick(ClientTickEvent.Post event) {
        if (!initialized || stopping) return;
        var mc = Minecraft.getInstance();
        try {
            require(System.currentTimeMillis() - startedAt < 600_000L, "Held/world regression exceeded ten minutes");
            require(++ticks <= 10_000, "Held/world regression exceeded its client tick budget");
            require(++phaseTicks <= 1_200, "Held/world regression stalled at " + phase);
            if (mc.screen != null) {
                String type = mc.screen.getClass().getSimpleName();
                require(!type.contains("Error") && !type.contains("Disconnected") && !type.contains("Crash"),
                        "Client displayed " + type + ": " + mc.screen.getTitle().getString());
            }
            if (phase == Phase.TITLE) { title(mc); return; }
            if (phase == Phase.WORLD) {
                if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || mc.getOverlay() != null) return;
                if (phaseTicks < 30 || requestPending) return;
                playerId = mc.player.getUUID();
                REPORT.put("worldOpened", true);
                REPORT.put("realLocalPlayer", mc.player.getClass().getName().equals("net.minecraft.client.player.LocalPlayer"));
                require(Boolean.TRUE.equals(REPORT.get("realLocalPlayer")), "World did not create a real LocalPlayer");
                verifyCreativeTab(mc);
                server(player -> {
                    var level = player.serverLevel();
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                        level.setBlockAndUpdate(new BlockPos(x, 79, z), Blocks.STONE.defaultBlockState());
                        for (int y = 80; y <= 84; y++) level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                    player.connection.teleport(.5, 80, .5, -90, 15);
                    player.getInventory().clearContent();
                    player.inventoryMenu.broadcastFullState();
                    mc.execute(() -> { mc.setScreen(null); move(Phase.NEXT_MACHINE); });
                });
                return;
            }
            require(mc.level != null && mc.player != null && mc.getSingleplayerServer() != null,
                    "Isolated local world or player disappeared during " + phase);
            if (mc.getOverlay() != null) return;
            require(mc.screen == null, "Unexpected screen during real held-item regression: "
                    + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
            require(mc.options.getCameraType() == CameraType.FIRST_PERSON && !mc.options.hideGui,
                    "Real first-person hand rendering was disabled");
            switch (phase) {
                case NEXT_MACHINE -> {
                    if (machineIndex < MACHINES.size()) equip(MACHINES.get(machineIndex), false);
                    else move(Phase.NEXT_ALTAR);
                }
                case NEXT_ALTAR -> {
                    if (altarIndex < ALTARS.size()) equip(ALTARS.get(altarIndex), true);
                    else {
                        require(HELD.size() == 35 && ALTAR_CASES.size() == 4, "Incomplete held/altar coverage");
                        finish(null);
                    }
                }
                case WAIT_ITEM -> {
                    var current = selection;
                    if (!mc.player.getInventory().getItem(current.slot()).is(BuiltInRegistries.ITEM.get(key(current.id())))) return;
                    mc.player.getInventory().selected = current.slot();
                    mc.getConnection().send(new ServerboundSetCarriedItemPacket(current.slot()));
                    clientHeldTicks = 0;
                    handFrames = 0;
                    move(Phase.HOLD);
                }
                case HOLD -> hold(mc);
                case PLACED, RESTORED -> awaitAltar(mc);
                case CLEANED -> {
                    if (!requestPending && mc.level.getBlockState(ALTAR_POS).isAir() && phaseTicks >= 10) {
                        altarIndex++;
                        altarExpectation = null;
                        move(Phase.NEXT_ALTAR);
                    }
                }
                default -> { }
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private static void title(Minecraft mc) throws Exception {
        if (mc.getOverlay() != null) return;
        require(mc.level == null && mc.player == null && mc.getSingleplayerServer() == null, "Title probe found an existing world");
        if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) { onboarding.onClose(); return; }
        if (!(mc.screen instanceof TitleScreen) || ++titleTicks < 10) return;
        inspectLoadedModsAndMachines();
        worldName = "held-machine-regression-" + UUID.randomUUID();
        require(!Files.exists(mc.gameDirectory.toPath().resolve("saves").resolve(worldName)), "Test world already exists");
        REPORT.put("worldName", worldName);
        REPORT.put("worldCreatedFresh", true);
        worldRequested = true;
        move(Phase.WORLD);
        writeReport();
        mc.createWorldOpenFlows().createFreshLevel(worldName,
                new LevelSettings("Held machine regression", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(20261023L, false, false),
                access -> access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
    }

    /** Inspect the real post-event collection consumed by the creative inventory, after all mods have loaded. */
    private static void verifyCreativeTab(Minecraft mc) throws Exception {
        var result = new LinkedHashMap<String, Object>();
        REPORT.put("creativeTab", result);
        result.put("status", "RUNNING");
        var visible = MagicCreativeTabOrder.visiblePaths(ModCompatibility.occultismLoaded());
        var expectedIds = visible.stream().map(DevelopmentHeldMachineSmoke::key)
                .filter(id -> BuiltInRegistries.ITEM.get(id) != Items.AIR).map(ResourceLocation::toString).toList();
        result.put("expectedIds", expectedIds);
        writeReport();

        var features = mc.player.connection.enabledFeatures();
        var registries = mc.level.registryAccess();
        boolean permissions = mc.player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get();
        boolean rebuilt = CreativeModeTabs.tryRebuildTabContents(features, permissions, registries);
        if (!rebuilt) {
            // JEI may already have built this exact cached parameter tuple while joining the world.
            // A genuine parameter change forces the final call to execute every tab generator/event again.
            CreativeModeTabs.tryRebuildTabContents(features, !permissions, registries);
            rebuilt = CreativeModeTabs.tryRebuildTabContents(features, permissions, registries);
        }
        require(rebuilt, "Creative tab rebuild was skipped by the vanilla parameter cache");
        result.put("rebuilt", true);
        result.put("hasPermissions", permissions);
        var actualIds = MekanismMagic.TAB.get().getDisplayItems().stream().map(stack -> {
            require(!stack.isEmpty() && stack.getCount() == 1, "Real creative tab contains an empty or non-singleton entry");
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            require(id.getNamespace().equals(MekanismMagic.MOD_ID), "Unexpected namespace in the real creative tab: " + id);
            return id.toString();
        }).toList();
        result.put("actualIds", actualIds);
        result.put("count", actualIds.size());
        writeReport();
        require(actualIds.equals(expectedIds), "Real post-event creative tab order/content differs from the AIR-filtered catalog: expected="
                + expectedIds + ", actual=" + actualIds);
        require(new HashSet<>(actualIds).size() == actualIds.size(), "Real creative tab contains duplicate registry IDs");

        Map<String, String> owners = new LinkedHashMap<>();
        for (var group : MagicCreativeTabOrder.groups()) for (String path : group.paths())
            require(owners.putIfAbsent(key(path).toString(), group.mod()) == null, "Creative catalog path belongs to two groups: " + path);
        List<String> groupOrder = new ArrayList<>();
        Map<String, Integer> groupCounts = new LinkedHashMap<>();
        String previous = null;
        for (String id : actualIds) {
            String group = owners.get(id);
            require(group != null, "Real creative tab contains an item outside the module catalog: " + id);
            if (!group.equals(previous)) {
                require(!groupOrder.contains(group), "A real creative module group is interrupted by another group: " + group);
                groupOrder.add(group);
                previous = group;
            }
            groupCounts.merge(group, 1, Integer::sum);
        }
        result.put("groupOrder", groupOrder);
        result.put("groupCounts", groupCounts);
        var expectedGroupOrder = CREATIVE_GROUP_ORDER.stream()
                .filter(group -> expectedIds.stream().anyMatch(id -> group.equals(owners.get(id)))).toList();
        result.put("expectedGroupOrder", expectedGroupOrder);
        require(groupOrder.equals(expectedGroupOrder), "Unexpected creative tab module order: " + groupOrder);
        result.put("status", "PASS");
        writeReport();
    }

    private static void equip(String id, boolean altar) throws Exception {
        if (requestPending) return;
        int serial = ++selectionSerial;
        int slot = (serial - 1) % 9;
        selection = new Selection(serial, id, slot, altar);
        REPORT.put("currentMachine", id);
        REPORT.put("currentHotbarSlot", slot);
        move(Phase.WAIT_ITEM);
        writeReport();
        server(player -> {
            player.getInventory().setItem(slot, new ItemStack(BuiltInRegistries.ITEM.get(key(id))));
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastFullState();
        });
    }

    private static void hold(Minecraft mc) throws Exception {
        var current = selection;
        boolean matches = mc.player.getInventory().selected == current.slot()
                && mc.player.getMainHandItem().is(BuiltInRegistries.ITEM.get(key(current.id())));
        clientHeldTicks = matches ? clientHeldTicks + 1 : 0;
        var observed = heldObservation;
        if (clientHeldTicks < STABLE_TICKS || handFrames < MIN_HAND_FRAMES || observed == null
                || observed.serial() != current.serial() || observed.ticks() < STABLE_TICKS) return;
        var evidence = new LinkedHashMap<String, Object>();
        evidence.put("id", current.id());
        evidence.put("hotbarSlot", current.slot());
        evidence.put("clientHeldTicks", clientHeldTicks);
        evidence.put("serverHeldTicks", observed.ticks());
        evidence.put("firstPersonHandFrames", handFrames);
        evidence.put("selectionPacketConfirmedByServer", true);
        if (!current.altar()) {
            HELD.add(evidence);
            machineIndex++;
            writeReport();
            move(Phase.NEXT_MACHINE);
            return;
        }
        altarCase = evidence;
        ALTAR_CASES.add(altarCase);
        altarExpectation = new AltarExpectation(current.serial(), current.id(), false);
        move(Phase.PLACED);
        var result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(new Vec3(2.5, 80, .5), Direction.UP, ALTAR_POS.below(), false));
        require(result.consumesAction(), "Real client useItemOn refused altar placement: " + current.id() + " / " + result);
        altarCase.put("placementUsedClientInteractionPacket", true);
        writeReport();
    }

    private static void awaitAltar(Minecraft mc) throws Exception {
        if (requestPending) return;
        var expected = altarExpectation;
        var observed = altarObservation;
        if (observed == null || observed.serial() != expected.serial() || observed.restored() != expected.restored()
                || observed.ticks() < STABLE_TICKS || !mc.level.getBlockState(ALTAR_POS).is(BuiltInRegistries.BLOCK.get(key(expected.id())))
                || !(mc.level.getBlockEntity(ALTAR_POS) instanceof AstralAdvancedMachineBlockEntity)) return;
        String prefix = expected.restored() ? "restored" : "placed";
        altarCase.put(prefix + "LiveServerTicks", observed.ticks());
        altarCase.put(prefix + "StarlightNodes", observed.starlightNodes());
        altarCase.put(prefix + "LumenNodes", observed.lumenNodes());
        altarCase.put(prefix + "HasForwardingStarlightReceiver", true);
        altarCase.put(prefix + "HasLumenReceiver", true);
        if (!expected.restored()) {
            // Vanilla NBT decode plus the real level/chunk insertion invokes setLevel/clearRemoved.
            // No mock Level, fake player, detached capability probe, or manual clearRemoved call is used.
            move(Phase.RESTORING);
            writeReport();
            server(player -> {
                ServerLevel level = player.serverLevel();
                var original = registeredAltar(level, expected.id());
                assertIdempotentNodes(level, original);
                var process = original.process().copy();
                process.putString(RESTORE_MARKER, expected.id());
                original.state(process);
                var state = original.getBlockState();
                var saved = original.saveWithFullMetadata(level.registryAccess());
                level.removeBlockEntity(ALTAR_POS);
                require(original.isRemoved() && !original.live(), "Removed altar remained live");
                BlockEntity decoded = BlockEntity.loadStatic(ALTAR_POS, state, saved, level.registryAccess());
                require(decoded instanceof AstralAdvancedMachineBlockEntity && decoded != original, "NBT did not construct a fresh real altar");
                level.setBlockEntity(decoded);
                var restored = registeredAltar(level, expected.id());
                require(restored == decoded && restored.live() && !original.live(), "Chunk did not register the restored altar exactly once");
                require(expected.id().equals(restored.process().getString(RESTORE_MARKER)), "NBT restoration lost the fixture state");
                level.sendBlockUpdated(ALTAR_POS, state, state, 3);
                mc.execute(() -> {
                    altarCase.put("nbtReconstructedDistinctBlockEntity", true);
                    altarCase.put("nbtMarkerPreserved", true);
                    altarCase.put("removedInstanceIsNotLive", true);
                    altarCase.put("placementNodeEnsureIdempotent", true);
                    altarExpectation = new AltarExpectation(expected.serial(), expected.id(), true);
                    move(Phase.RESTORED);
                });
            });
        } else {
            move(Phase.CLEANED);
            server(player -> {
                ServerLevel level = player.serverLevel();
                var restored = registeredAltar(level, expected.id());
                assertIdempotentNodes(level, restored);
                level.setBlockAndUpdate(ALTAR_POS, Blocks.AIR.defaultBlockState());
                require(restored.isRemoved() && !restored.live(), "Destroyed restored altar remained live");
                require(!StarlightNetworkLevelHelper.get(level).hasNode(ALTAR_POS)
                                && LumenNetworkHelper.getNode(level, ALTAR_POS).isEmpty(),
                        "Destroyed restored altar leaked a native network node");
                mc.execute(() -> {
                    altarCase.put("restoredNodeEnsureIdempotent", true);
                    altarCase.put("nativeNodesRemovedWithBlock", true);
                    altarCase.put("status", "PASS");
                    try { writeReport(); } catch (Exception failure) { finish(failure); }
                });
            });
        }
        writeReport();
    }

    private static AstralAdvancedMachineBlockEntity registeredAltar(ServerLevel level, String id) {
        var chunk = level.getChunkSource().getChunkNow(ALTAR_POS.getX() >> 4, ALTAR_POS.getZ() >> 4);
        require(chunk != null, "Altar fixture chunk is no longer loaded");
        BlockEntity tile = chunk.getBlockEntities().get(ALTAR_POS);
        require(tile instanceof AstralAdvancedMachineBlockEntity && tile.getBlockState().is(BuiltInRegistries.BLOCK.get(key(id))),
                "Loaded chunk does not contain the expected altar " + id);
        return (AstralAdvancedMachineBlockEntity) tile;
    }

    private static void assertIdempotentNodes(ServerLevel level, AstralAdvancedMachineBlockEntity tile) {
        var starlight = StarlightNetworkLevelHelper.get(level).getNode(ALTAR_POS).orElseThrow();
        var lumen = LumenNetworkHelper.getNode(level, ALTAR_POS).orElseThrow();
        AstralAdvancedNetworks.ensure(tile);
        AstralAdvancedNetworks.ensure(tile);
        require(StarlightNetworkLevelHelper.get(level).getNode(ALTAR_POS).orElseThrow() == starlight
                        && LumenNetworkHelper.getNode(level, ALTAR_POS).orElseThrow() == lumen,
                "Repeated normal network ensure replaced an already registered node");
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (!initialized || stopping || playerId == null) return;
        var player = event.getServer().getPlayerList().getPlayer(playerId);
        if (player == null) return;
        try {
            var current = selection;
            if (current != null) {
                if (observedSelection != current.serial()) { observedSelection = current.serial(); serverHeldTicks = 0; }
                boolean matching = player.getInventory().selected == current.slot()
                        && player.getMainHandItem().is(BuiltInRegistries.ITEM.get(key(current.id())));
                serverHeldTicks = matching ? serverHeldTicks + 1 : 0;
                heldObservation = new HeldObservation(current.serial(), serverHeldTicks);
            }
            var expected = altarExpectation;
            if (expected == null) return;
            var level = player.serverLevel();
            var chunk = level.getChunkSource().getChunkNow(ALTAR_POS.getX() >> 4, ALTAR_POS.getZ() >> 4);
            BlockEntity tile = chunk == null ? null : chunk.getBlockEntities().get(ALTAR_POS);
            int token = expected.serial() * 2 + (expected.restored() ? 1 : 0);
            if (observedAltar != token || observedAltarTile != tile) {
                observedAltar = token; observedAltarTile = tile; altarServerTicks = 0;
            }
            if (!(tile instanceof AstralAdvancedMachineBlockEntity altar) || !altar.live()
                    || !tile.getBlockState().is(BuiltInRegistries.BLOCK.get(key(expected.id())))) return;
            var section = DataAS.DOMAIN_AS.getData(level, DataAS.KEY_STARLIGHT_NETWORK_DATA).getSection(ALTAR_POS);
            int starlightCount = 0;
            if (section != null) for (var ignored : section.getNodes()) starlightCount++;
            int lumenCount = DataAS.DOMAIN_AS.getData(level, DataAS.KEY_LUMEN_NETWORK_DATA).collectNearbyNodes(ALTAR_POS, 16).size();
            boolean forwarding = StarlightNetworkLevelHelper.get(level).getNode(ALTAR_POS)
                    .filter(ForwardingStarlightReceiverNode.class::isInstance).isPresent();
            boolean receiver = LumenNetworkHelper.getNode(level, ALTAR_POS)
                    .filter(node -> node.getConnectionType() == LumenNode.ConnectionType.RECEIVER).isPresent();
            altarServerTicks = starlightCount == 1 && lumenCount == 1 && forwarding && receiver ? altarServerTicks + 1 : 0;
            altarObservation = new AltarObservation(expected.serial(), expected.restored(), altarServerTicks, starlightCount, lumenCount);
        } catch (Throwable failure) { Minecraft.getInstance().execute(() -> finish(failure)); }
    }

    private static void renderHand(RenderHandEvent event) {
        if (stopping || phase != Phase.HOLD || selection == null || event.getHand() != InteractionHand.MAIN_HAND) return;
        var mc = Minecraft.getInstance();
        if (!event.isCanceled() && mc.screen == null && mc.getOverlay() == null && mc.player != null
                && mc.options.getCameraType() == CameraType.FIRST_PERSON
                && event.getItemStack().is(BuiltInRegistries.ITEM.get(key(selection.id())))) handFrames++;
    }

    private static void server(Consumer<ServerPlayer> operation) {
        require(!requestPending, "An integrated-server operation is already pending");
        requestPending = true;
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        require(server != null && playerId != null, "Missing real integrated-server player");
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayer(playerId);
                require(player != null && !player.isRemoved(), "Real integrated-server player disappeared");
                operation.accept(player);
            } catch (Throwable failure) { mc.execute(() -> finish(failure)); }
            finally { mc.execute(() -> requestPending = false); }
        });
    }

    private static void move(Phase next) {
        phase = next;
        phaseTicks = 0;
        REPORT.put("phase", next.name());
    }

    private static void writeReport() throws Exception {
        REPORT.put("clientTicks", ticks);
        REPORT.put("elapsedMillis", System.currentTimeMillis() - startedAt);
        Files.writeString(reportPath, new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(REPORT), StandardCharsets.UTF_8);
    }

    private static void finish(Throwable failure) {
        if (stopping) return;
        stopping = true;
        REPORT.put("status", failure == null ? "PASS" : "FAIL");
        REPORT.put("worldRequested", worldRequested);
        REPORT.put("autoStop", true);
        if (failure != null) {
            var trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            REPORT.put("failure", trace.toString());
            MekanismMagic.LOGGER.error("Full development held-machine regression failed", failure);
        }
        try {
            // No receipt is written to an unvalidated game directory, even on an isolation failure.
            if (reportPath != null) writeReport();
        } catch (Exception writeFailure) {
            MekanismMagic.LOGGER.error("Could not write held-machine regression receipt", writeFailure);
        } finally { Minecraft.getInstance().execute(Minecraft.getInstance()::stop); }
    }

    private static ResourceLocation key(String id) { return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id); }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private enum Phase { TITLE, WORLD, NEXT_MACHINE, WAIT_ITEM, HOLD, NEXT_ALTAR, PLACED, RESTORING, RESTORED, CLEANED }
    private record Selection(int serial, String id, int slot, boolean altar) { }
    private record HeldObservation(int serial, int ticks) { }
    private record AltarExpectation(int serial, String id, boolean restored) { }
    private record AltarObservation(int serial, boolean restored, int ticks, int starlightNodes, int lumenNodes) { }
}
