package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.client.UniversalResourceScreen;
import com.example.mekanismmagic.integration.universal.client.jei.UniversalMagicJeiPlugin;
import com.example.mekanismmagic.item.MagicCreativeTabOrder;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.tab.window.GuiUpgradeWindowTab;
import mekanism.client.gui.element.window.GuiUpgradeWindow;
import mekanism.common.tile.base.TileEntityMekanism;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@JeiPlugin
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
@SuppressWarnings("removal")
public final class DevelopmentMigrationClient implements IModPlugin {
    private static final String PROPERTY = "mekanism_magic.development_migration";
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<String> MENUS = new ArrayList<>();
    private static final List<String> LOADED = new ArrayList<>();
    private static final boolean CHECK_DYNAMIC = Boolean.getBoolean("mekanism_magic.development_dynamic_orders");
    private static final boolean ALL_MEDIA = CHECK_DYNAMIC && Boolean.getBoolean("mekanism_magic.development_all_media");
    private static final List<Map<String, Object>> DYNAMIC_ORDERS = new ArrayList<>();
    private static int orderIndex;
    private static List<DevelopmentMigrationAeOrder> orders;
    private static volatile IJeiRuntime jei;
    private static volatile Throwable failure;
    private static Path root;
    private static List<JsonObject> worlds;
    private static List<Target> targets;
    private static int world, target, step, settle;
    private static long deadline;
    private static boolean done;

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "migration_acceptance");
    }
    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        if (System.getProperty(PROPERTY) != null || Boolean.getBoolean("mekanism_magic.development_workshop_art")) jei = runtime;
    }

    @Override public void onRuntimeUnavailable() { jei = null; }

    static IJeiRuntime jeiRuntime() { return jei; }

    private record Target(String id, BlockPos pos, boolean legacy) {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        String directory = System.getProperty(PROPERTY);
        if (directory == null) return;
        event.enqueueWork(() -> {
            try {
                root = Path.of(directory).toRealPath();
                world = Integer.getInteger("mekanism_magic.migration_start_world", 0);
                var mc = Minecraft.getInstance();
                check(mc.gameDirectory.toPath().toRealPath().equals(root.resolve("client").toRealPath()),
                        "Migration run attempted to use a non-isolated directory");
                worlds = JsonParser.parseString(Files.readString(root.resolve("save-provenance.json")))
                        .getAsJsonArray().asList().stream().map(e -> e.getAsJsonObject()).toList();
                GLFW.glfwHideWindow(mc.getWindow().getWindow());
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 854, 480);
                mc.options.guiScale().set(2);
                mc.options.pauseOnLostFocus = false;
                mc.options.onboardAccessibility = false;
                REPORT.put("menus", MENUS);
                REPORT.put("loadedBlockEntities", LOADED);
                deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(ALL_MEDIA ? 30 : CHECK_DYNAMIC ? 10 : 5);
                NeoForge.EVENT_BUS.addListener(DevelopmentMigrationClient::tick);
            } catch (Throwable problem) {
                finish(problem);
            }
        });
    }

    private static void tick(ClientTickEvent.Post event) {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (failure != null) throw new IllegalStateException("Integrated migration probe failed", failure);
            check(System.nanoTime() < deadline, "Timed out at world " + world + ", step " + step
                    + ", target " + target + ", screen " + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
            if (mc.getOverlay() != null || settle-- > 0) return;
            switch (step) {
                case 0 -> openCopy(mc);
                case 1 -> {
                    if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || jei == null) return;
                    check(mc.getWindow().getScreenWidth() == 854 && mc.getWindow().getScreenHeight() == 480,
                            "Client window is not 854 by 480");
                    REPORT.put("window", List.of(mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight()));
                    REPORT.put("guiScale", mc.options.guiScale().get());
                    checkRecipes(mc);
                    if (DevelopmentAuxiliaryChecks.ENABLED && world == 0)
                        REPORT.put("auxiliaryJei", DevelopmentAuxiliaryChecks.verifyJei(jei));
                    if (Boolean.getBoolean("mekanism_magic.accept_retirement")) checkRetirement(mc);
                    if (world == 0) orders = DevelopmentMigrationAeOrder.cases(mc, CHECK_DYNAMIC, ALL_MEDIA);
                    step = world == 0 ? 5 : 2;
                }
                case 2 -> {
                    if (target == targets.size()) {
                        if (++world == worlds.size()) {
                            finish(null);
                        } else {
                            step = 6;
                            settle = 20;
                            REPORT.put("firstCopy", "PASS");
                            writeReport(root.resolve("client-first-copy.json"));
                            mc.level.disconnect();
                            mc.disconnect(new TitleScreen());
                            step = 0;
                        }
                        return;
                    }
                    move(mc, targets.get(target));
                    settle = 24;
                    step = 3;
                }
                case 3 -> {
                    openMachine(mc, targets.get(target));
                    step = 4;
                }
                case 4 -> {
                    if (!(mc.screen instanceof GuiMekanism<?> gui)) return;
                    var selected = targets.get(target);
                    checkMenu(gui, selected);
                    if (DevelopmentAuxiliaryChecks.ENABLED) {
                        DevelopmentAuxiliaryChecks.verifyJade(mc, selected.pos(), selected.id());
                        REPORT.put("auxiliaryJade", DevelopmentAuxiliaryChecks.jadeResults());
                    }
                    mc.player.closeContainer();
                    target++;
                    settle = 3;
                    step = 2;
                }
                case 5 -> {
                    var receipt = orders.get(orderIndex).tick(mc, jei);
                    if (receipt == null) return;
                    if (orderIndex == 0) REPORT.put("aeOrder", receipt);
                    else DYNAMIC_ORDERS.add(receipt);
                    mc.player.closeContainer();
                    if (CHECK_DYNAMIC) {
                        REPORT.put("dynamicOrders", DYNAMIC_ORDERS);
                        writeReport(root.resolve("orders-progress.json"));
                        if (++orderIndex < orders.size()) {
                            settle = 5;
                            return;
                        }
                    }
                    step = 2;
                }
                case 6 -> { }
                default -> throw new IllegalStateException("Unexpected probe step " + step);
            }
        } catch (Throwable problem) {
            finish(problem);
        }
    }

    private static void openCopy(Minecraft mc) throws Exception {
        if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) {
            onboarding.onClose();
            return;
        }
        if (!(mc.screen instanceof TitleScreen)) return;
        if (!REPORT.containsKey("manifestMods")) checkRuntime();
        var selected = worlds.get(world);
        Path copy = Path.of(selected.get("copy").getAsString()).toRealPath();
        check(copy.getParent().equals(root.resolve("client/saves").toRealPath())
                && copy.getFileName().toString().matches("legacy-copy-[12]"), "Unexpected save location " + copy);
        targets = selected.getAsJsonArray("machines").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> e.get("dimension").getAsString().equals("."))
                .map(e -> {
                    var xyz = e.getAsJsonArray("xyz");
                    return new Target(e.get("id").getAsString(),
                            new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt()),
                            e.get("legacy").getAsBoolean());
                }).toList();
        check(!targets.isEmpty(), "No target machines in copy " + copy);
        target = 0;
        step = 1;
        mc.createWorldOpenFlows().openWorld(copy.getFileName().toString(),
                () -> failure = new IllegalStateException("Could not open " + copy));
    }

    private static void checkRuntime() throws Exception {
        var manifest = Path.of(System.getProperty("mekanism_magic.development_startup_manifest"));
        var mods = new TreeMap<String, String>();
        for (var row : JsonParser.parseString(Files.readString(manifest)).getAsJsonObject().getAsJsonArray("mods")) {
            var expected = row.getAsJsonObject();
            String id = expected.get("id").getAsString();
            var actual = ModList.get().getModContainerById(id).orElseThrow(() -> new IllegalStateException("Missing " + id));
            String version = actual.getModInfo().getVersion().toString();
            if (expected.has("version") && !expected.get("version").isJsonNull()) {
                check(version.equals(expected.get("version").getAsString()), "Unexpected version of " + id + ": " + version);
            }
            mods.put(id, version);
        }
        REPORT.put("manifestMods", mods);
    }

    private static void checkRecipes(Minecraft mc) {
        var count = new TreeMap<String, Integer>();
        for (var recipe : UniversalProcessRecipe.all(mc.level)) {
            count.merge(recipe.value().profile().name() + "/" + recipe.id().getNamespace(), 1, Integer::sum);
        }
        for (var profile : UniversalMachineProfile.values()) {
            if (profile == UniversalMachineProfile.MATRIX) continue;
            long rows = jei.getRecipeManager().createRecipeLookup(UniversalMagicJeiPlugin.recipeType(profile)).get().count();
            check(rows > 0, "JEI has no live rows for " + profile);
        }
        if (world == 0 && ModList.get().isLoaded("productivebees")) {
            var rock = UniversalProcessRecipe.find(mc.level,
                    ResourceLocation.parse("productivebees:astralsorcery/rock_crystal_bee")).orElseThrow();
            var metal = UniversalProcessRecipe.find(mc.level,
                    ResourceLocation.parse("productivebees:astralsorcery/starmetal_bee")).orElseThrow();
            var rockInput = rock.items().getFirst().ingredient().getItems()[0];
            var metalInput = metal.items().getFirst().ingredient().getItems()[0];
            var unspecializedBee = new net.minecraft.world.item.ItemStack(metalInput.getItem());
            check(rock.matchesExactInputs(List.of(rockInput), List.of(rock.fluids().getFirst().stock()))
                    && metal.matchesExactInputs(List.of(metalInput), List.of(metal.fluids().getFirst().stock()))
                    && !metal.matchesExactInputs(List.of(unspecializedBee), List.of(metal.fluids().getFirst().stock())),
                    "Astral bee infusion lost its exact fluid or bee component");
            REPORT.put("astralBeeRecipes", List.of("rock_crystal_bee", "starmetal_bee"));
        }
        REPORT.put("clientRecipesByProfileAndMod", count);
    }

    private static void checkRetirement(Minecraft mc) throws Exception {
        var recipes = JsonParser.parseString(Files.readString(root.resolve("retirement-recipe-manifest.json"))).getAsJsonArray();
        for (var row : recipes) {
            var data = row.getAsJsonObject();
            var path = data.get("relative").getAsString().replace((char) 92, '/');
            var recipeId = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                    path.substring(path.indexOf("/recipe/") + 8, path.length() - 5));
            var machineId = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, data.get("id").getAsString());
            check(mc.level.getRecipeManager().byKey(recipeId).isEmpty(), "Retired recipe is still available: " + recipeId);
            check(BuiltInRegistries.ITEM.get(machineId) != Items.AIR && MagicCreativeTabOrder.isRetiredMachine(machineId.getPath()),
                    "Missing old item or retirement flag: " + machineId);
        }
        // The old fixture manifest predates the separate retirement of the prototype matrix.
        var prototype = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_magic_matrix");
        check(mc.level.getRecipeManager().byKey(prototype).isEmpty() && BuiltInRegistries.ITEM.get(prototype) != Items.AIR
                        && BuiltInRegistries.BLOCK.containsKey(prototype) && MagicCreativeTabOrder.isRetiredMachine(prototype.getPath()),
                "Prototype matrix must remain loadable without a crafting recipe");
        CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(),
                mc.player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get(), mc.level.registryAccess());
        var shown = MekanismMagic.TAB.get().getDisplayItems();
        check(shown.stream().map(item -> BuiltInRegistries.ITEM.getKey(item.getItem()).getPath())
                .noneMatch(MagicCreativeTabOrder::isRetiredMachine), "Legacy item leaked into the live creative tab");
        check(shown.stream().anyMatch(item -> BuiltInRegistries.ITEM.getKey(item.getItem()).getPath().equals("universal_magic_resource")),
                "Replacement machine missing from creative tab");
        REPORT.put("retirement", Map.of("oldItemsRetained", recipes.size(), "oldRecipesAbsent", recipes.size(),
                "prototypeRegisteredWithoutRecipe", true, "creativeEntries", shown.size(), "retiredItemsInTab", 0));
    }

    private static void move(Minecraft mc, Target selected) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayer(id);
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(selected.pos().getX() + 0.5, selected.pos().getY() + 1.1,
                        selected.pos().getZ() + 2.5, 180, 25);
            } catch (Throwable problem) {
                failure = problem;
            }
        });
    }

    private static void openMachine(Minecraft mc, Target selected) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayer(id);
                var level = player.serverLevel();
                level.getChunkAt(selected.pos());
                var tile = level.getBlockEntity(selected.pos());
                check(tile instanceof TileEntityMekanism, "Missing machine at " + selected.pos());
                check(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(tile.getType()).toString().equals(selected.id()),
                        "Changed block entity ID at " + selected.pos());
                var nbt = tile.saveWithoutMetadata(level.registryAccess());
                LOADED.add(selected.id() + " at " + selected.pos().toShortString()
                        + (nbt.contains("items") ? " items=" + nbt.get("items") : ""));
                if (DevelopmentAuxiliaryChecks.ENABLED) DevelopmentAuxiliaryChecks.captureJade(player, tile);
                ((TileEntityMekanism) tile).openGui(player);
            } catch (Throwable problem) {
                failure = problem;
            }
        });
    }

    private static void checkMenu(GuiMekanism<?> gui, Target selected) {
        if (!selected.legacy()) {
            var settings = UniversalPanelLayout.settings(gui.getXSize());
            click(gui, gui.getGuiLeft() + settings.x() + settings.width() / 2,
                    gui.getGuiTop() + settings.y() + settings.height() / 2);
            check(gui.getWindows().stream().anyMatch(GuiMachineSettingsWindow.class::isInstance),
                    "Settings click did not open the window in " + selected.id());
        }
        if (gui instanceof UniversalResourceScreen resource) {
            var window = resource.getWindows().stream().findFirst().orElseThrow();
            window.close();
            var selector = UniversalPanelLayout.RESOURCE.selector();
            click(resource, resource.getGuiLeft() + selector.x() + selector.width() / 2,
                    resource.getGuiTop() + selector.y() + selector.height() / 2);
            check(resource.getWindows().stream().anyMatch(w -> w.getClass().getSimpleName().equals("UniversalResourceExchangeWindow")),
                    "Resource recipe picker did not open");
        }
        if (!selected.legacy() && (selected.id().endsWith("_assembly") || selected.id().endsWith("_factory")
                || selected.id().endsWith("_resource"))) {
            if (!(gui instanceof UniversalResourceScreen)) gui.getWindows().stream().findFirst().orElseThrow().close();
            var upgrade = gui.children().stream().filter(GuiUpgradeWindowTab.class::isInstance)
                    .map(GuiUpgradeWindowTab.class::cast).findFirst().orElseThrow();
            click(gui, upgrade.getX() + upgrade.getWidth() / 2, upgrade.getY() + upgrade.getHeight() / 2);
            check(gui.getWindows().stream().anyMatch(GuiUpgradeWindow.class::isInstance),
                    "Upgrade click did not reach the native window in " + selected.id());
        }
        MENUS.add(selected.id() + " -> " + gui.getClass().getSimpleName());
    }

    static void click(GuiMekanism<?> gui, int x, int y) {
        check(x >= 0 && y >= 0 && x < gui.width && y < gui.height, "Click is outside the small window");
        int button = GLFW.GLFW_MOUSE_BUTTON_LEFT;
        check(!NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(gui, x, y, button)).isCanceled(),
                "A screen integration intercepted the click at " + x + "," + y);
        boolean handled = gui.mouseClicked(x, y, button);
        NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Post(gui, x, y, button, handled));
        check(handled, "GUI did not accept click at " + x + "," + y);
        gui.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void check(boolean pass, String message) {
        if (!pass) throw new IllegalStateException(message);
    }

    private static void writeReport(Path path) throws Exception {
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
    }

    private static void finish(Throwable problem) {
        done = true;
        REPORT.put("status", problem == null ? "PASS" : "FAIL");
        if (problem != null) {
            REPORT.put("failure", problem.toString());
            MekanismMagic.LOGGER.error("Migration client acceptance failed", problem);
        }
        try {
            if (root != null) Files.writeString(root.resolve("client-migration.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
        } catch (Exception writeError) {
            MekanismMagic.LOGGER.error("Cannot record migration acceptance", writeError);
        }
        Minecraft.getInstance().stop();
    }
}
