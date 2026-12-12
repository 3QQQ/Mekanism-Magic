package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.gui.MagicGuiStyle;
import com.example.mekanismmagic.config.MagicClientConfig;
import com.example.mekanismmagic.client.gui.GuiMachineSettingsTab;
import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.container.DockedPanelLayout;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.client.AstralAdvancedMachineScreen;
import com.example.mekanismmagic.integration.astralsorcery.client.AstralMaterialModule;
import com.google.gson.GsonBuilder;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.GuiUpArrow;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.button.GuiCloseButton;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Background real-client acceptance; no player input, real-world saves or ordinary run directory. */
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
@SuppressWarnings("removal")
public final class ExtendedCompatibilityUiSmoke {
    private static final List<String> CASES = List.of("spirit_infusion_chamber", "cursed_infusion_chamber",
            "starlight_condenser", "soul_absorption_chamber", "starlight_infusion_chamber",
            "runic_inscriber", "spirit_repair_chamber", "soul_mending_chamber", "dual_fluid_reactor", "grim_infusion_chamber",
            "spirit_focusing_crucible", "starlight_immersion_vat", "witch_brewing_vat",
            "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector",
            "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix",
            "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler",
            "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber",
            "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station",
            "starmetal_chiseling_workbench", "tree_beacon_harvester");
    private static final List<String> RECIPE_BUTTON_CASES = List.of("starlight_condenser",
            "starlight_infusion_chamber", "dual_fluid_reactor", "soul_mending_chamber", "soul_absorption_chamber");
    private static final String LANGUAGE = System.getProperty("mekanism_magic.extended_ui_language", "zh_cn");
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<Map<String, Object>> SCREENS = new ArrayList<>();
    private static final List<String> MISSING_MACHINES = new ArrayList<>();
    private static boolean worldRequested, pending, stopping, capturing;
    private static int ticks, index, frames, settle;
    private static volatile BlockPos pendingPos;
    private static int tileReadyTicks;
    private static Runnable renderedStep;
    private static GuiMekanism<?> renderedStepScreen;
    private static int stepRenderFrames;

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        if (!Boolean.getBoolean("mekanism_magic.extended_compat_ui")) return;
        NeoForge.EVENT_BUS.addListener(ExtendedCompatibilityUiSmoke::tick);
        NeoForge.EVENT_BUS.addListener(ExtendedCompatibilityUiSmoke::render);
        event.enqueueWork(() -> {
            var mc = Minecraft.getInstance();
            try {
                var isolatedRoot = java.nio.file.Path.of(System.getProperty("mekanism_magic.extended_ui_isolated_root")).toRealPath();
                var profile = mc.gameDirectory.toPath().toRealPath();
                require(!profile.equals(isolatedRoot) && profile.startsWith(isolatedRoot),
                        "UI acceptance must use a dedicated build/ profile, never the user's game directory");
            } catch (Exception failure) { throw new IllegalStateException("No verified isolated UI profile", failure); }
            GLFW.glfwHideWindow(mc.getWindow().getWindow());
            mc.options.pauseOnLostFocus = false;
            mc.options.guiScale().set(2);
            mc.options.languageCode = LANGUAGE;
            mc.getLanguageManager().setSelected(LANGUAGE);
            // Only the isolated acceptance instance is changed; ordinary client selections are untouched.
            var repository = mc.getResourcePackRepository();
            repository.reload();
            repository.setSelected(repository.getSelectedIds().stream().filter(id -> !id.startsWith("file/")).toList());
            MagicClientConfig.setGuiStyle(MagicClientConfig.GuiStyle.MEKANISM);
            REPORT.put("language", LANGUAGE);
            REPORT.put("lightTheme", MagicGuiTheme.isLight());
            REPORT.put("selectedResourcePacks", List.copyOf(repository.getSelectedIds()));
            REPORT.put("recipeButtonCases", RECIPE_BUTTON_CASES);
            REPORT.put("expectedScreens", 70);
            REPORT.put("builtInStyles", List.of("MEKANISM", "MAGIC", "AE"));
            require(CASES.size() == 35 && new HashSet<>(CASES).size() == 35, "Full-mod UI acceptance must cover exactly 35 unique machines");
        });
    }

    private static void tick(ClientTickEvent.Post event) {
        if (stopping) return;
        var mc = Minecraft.getInstance();
        if (++ticks > 6000) { finish(new AssertionError("UI acceptance timed out")); return; }
        if (renderedStep != null && mc.screen != renderedStepScreen && mc.getOverlay() == null) {
            finish(new AssertionError("Actual-frame acceptance unexpectedly left its machine screen: " + (mc.screen == null ? "null" : mc.screen.getClass().getName()))); return;
        }
        if (renderedStep != null && stepRenderFrames >= 2 && mc.getOverlay() == null) {
            var step = renderedStep; renderedStep = null;
            try {
                require(mc.screen == renderedStepScreen, "A queued actual-frame UI operation unexpectedly replaced its machine screen");
                step.run();
            } catch (Throwable failure) { finish(failure); }
            return;
        }
        if (worldRequested && mc.screen != null && mc.screen.getClass().getSimpleName().contains("Disconnected")) {
            finish(new AssertionError("Client disconnected: " + mc.screen.getTitle().getString()));
            return;
        }
        if (pending && pendingPos != null && mc.level != null && mc.player != null) {
            if (!(mc.level.getBlockEntity(pendingPos) instanceof TileEntityMekanism) || ++tileReadyTicks < 5) return;
            BlockPos readyPos = pendingPos;
            pendingPos = null;
            var server = mc.getSingleplayerServer();
            var playerId = mc.player.getUUID();
            server.execute(() -> {
                try {
                    var player = server.getPlayerList().getPlayer(playerId);
                    ((TileEntityMekanism) player.serverLevel().getBlockEntity(readyPos)).openGui(player);
                } catch (Throwable failure) { mc.execute(() -> finish(failure)); }
            });
            return;
        }
        if (!worldRequested && mc.screen != null && mc.getOverlay() == null) {
            String initialScreen = mc.screen.getClass().getSimpleName();
            REPORT.put("initialScreen", initialScreen);
            if (initialScreen.contains("Error") || initialScreen.contains("Disconnected")) {
                finish(new AssertionError("Client startup failed: " + initialScreen));
                return;
            }
            worldRequested = true;
            mc.reloadResourcePacks().whenComplete((nothing, failure) -> mc.execute(() -> {
                if (failure != null) { finish(failure); return; }
                mc.createWorldOpenFlows().createFreshLevel("extended-compatibility-" + System.currentTimeMillis(),
                        new net.minecraft.world.level.LevelSettings("Extended compatibility acceptance",
                                net.minecraft.world.level.GameType.CREATIVE, false,
                                net.minecraft.world.Difficulty.PEACEFUL, true,
                                new net.minecraft.world.level.GameRules(), net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                        new net.minecraft.world.level.levelgen.WorldOptions(20261021L, false, false),
                        access -> access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                                .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT)
                                .value().createWorldDimensions(), new TitleScreen());
            }));
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null
                || pending || capturing || mc.getOverlay() != null || ++settle < 30) return;
        if (index >= CASES.size() * 2) {
            finish(MISSING_MACHINES.isEmpty() && SCREENS.size() == 70 ? null
                    : new AssertionError("Incomplete full-mod UI coverage: " + SCREENS.size() + "/70 screens; missing=" + MISSING_MACHINES));
            return;
        }
        String id = CASES.get(index / 2);
        if (BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id)).isEmpty()) {
            MISSING_MACHINES.add(id);
            index += 2; return;
        }
        pending = true;
        frames = 0;
        tileReadyTicks = 0;
        mc.options.guiScale().set(index % 2 == 0 ? 2 : 3);
        mc.resizeDisplay();
        var server = mc.getSingleplayerServer();
        var playerId = mc.player.getUUID();
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayer(playerId);
                if (player == null) throw new AssertionError("Missing acceptance player");
                player.closeContainer();
                BlockPos pos = player.blockPosition().offset(2, 0, 0);
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id));
                player.serverLevel().setBlock(pos, block.defaultBlockState(), 3);
                var tile = (TileEntityMekanism) player.serverLevel().getBlockEntity(pos);
                tile.getSecurity().setOwnerUUID(playerId);
                mc.execute(() -> pendingPos = pos);
            } catch (Throwable failure) { mc.execute(() -> finish(failure)); }
        });
    }

    private static void render(ScreenEvent.Render.Post event) {
        if (stopping) return;
        if (capturing && renderedStep != null && event.getScreen() == renderedStepScreen) { stepRenderFrames++; return; }
        if (!pending || capturing || !(event.getScreen() instanceof GuiMekanism<?> gui)
                || ++frames < 30) return;
        var mc = Minecraft.getInstance();
        String id = CASES.get(index / 2);
        try {
            if (gui.getTitle().getString().startsWith("container.")) throw new AssertionError("Untranslated title: " + id);
            require(gui.getTitle().getString().equals(BuiltInRegistries.BLOCK.get(
                    ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id)).getName().getString()),
                    id + " actual default GUI title does not match its item/block name");
            var bounds = new LinkedHashMap<String, Object>();
            bounds.put("id", id);
            bounds.put("title", gui.getTitle().getString());
            bounds.put("scale", mc.options.guiScale().get());
            bounds.put("width", gui.getXSize());
            bounds.put("height", gui.getYSize());
            bounds.put("viewportWidth", gui.width);
            bounds.put("viewportHeight", gui.height);
            bounds.put("lightTheme", MagicGuiTheme.isLight());
            REPORT.put("lastSlotRoles", gui.getMenu().slots.stream().map(slot -> {
                String backing = slot instanceof mekanism.common.inventory.container.slot.InventoryContainerSlot wrapped
                        ? wrapped.getInventorySlot().getClass().getName() : slot.getClass().getName();
                return slot.index + ":" + backing + "@" + slot.x + "," + slot.y;
            }).toList());
            bounds.put("geometry", assertGeometry(gui, id));
            require(mc.getResourcePackRepository().getSelectedIds().stream().noneMatch(pack -> pack.startsWith("file/")),
                    "Default-assets acceptance retained a file resource pack");
            String filename = id + "-scale-" + mc.options.guiScale().get() + ".png";
            bounds.put("screenshot", mc.gameDirectory.toPath().resolve("screenshots/" + filename).toString());
            SCREENS.add(bounds);
            capturing = true;
            event.getGuiGraphics().flush();
            Screenshot.grab(mc.gameDirectory, filename, mc.getMainRenderTarget(), ignored -> mc.execute(() -> {
                try {
                    captureAlternateStyles(gui, id, bounds, () -> {
                        try {
                            var tileMenu = (MekanismTileContainer<?>) gui.getMenu();
                            boolean retainedModule = !com.example.mekanismmagic.container.RetainedSlotProfiles.entries(tileMenu.getTileEntity()).isEmpty();
                            if (retainedModule) verifyRetainedModule(gui, true, bounds);
                            if (gui instanceof AstralAdvancedMachineScreen screen && screen.astralModuleSnapshot() != null) {
                                verifyAstralModule(screen, id, bounds);
                            } else {
                                if (gui instanceof AstralAdvancedMachineScreen screen) {
                                    assertAstralSnapshot(screen, id, false, 0, null); bounds.put("astralModuleAbsentForUnrelatedFamily", true);
                                }
                                verifyProcessArrows(gui, id, null, bounds);
                                finishScreenControls(gui, id, null, bounds);
                            }
                        } catch (Throwable failure) { finish(failure); }
                    });
                } catch (Throwable failure) { finish(failure); }
            }));
        } catch (Throwable failure) { finish(failure); }
    }

    private static void captureAlternateStyles(GuiMekanism<?> gui, String id, Map<String, Object> bounds, Runnable complete) {
        var captures = new ArrayList<Map<String, Object>>();
        bounds.put("alternateBuiltInStyles", captures);
        captureStyle(gui, id, MagicClientConfig.GuiStyle.MAGIC, captures, () ->
                captureStyle(gui, id, MagicClientConfig.GuiStyle.AE, captures, () -> {
                    MagicClientConfig.setGuiStyle(MagicClientConfig.GuiStyle.MEKANISM);
                    afterActualFrames(gui, complete);
                }));
    }

    private static void captureStyle(GuiMekanism<?> gui, String id, MagicClientConfig.GuiStyle style,
                                     List<Map<String, Object>> captures, Runnable complete) {
        // This client has its own build/ profile. Never write the user's regular client preferences.
        MagicClientConfig.setGuiStyle(style);
        afterActualFrames(gui, () -> {
            require(MagicGuiStyle.effectiveStyle() == style, id + " did not render the requested built-in style: " + style);
            var mc = Minecraft.getInstance();
            String filename = id + "-" + style.name().toLowerCase(java.util.Locale.ROOT)
                    + "-scale-" + mc.options.guiScale().get() + ".png";
            captures.add(Map.of("style", style.name(), "geometry", assertGeometry(gui, id),
                    "screenshot", mc.gameDirectory.toPath().resolve("screenshots/" + filename).toString()));
            Screenshot.grab(mc.gameDirectory, filename, mc.getMainRenderTarget(), ignored -> mc.execute(() -> {
                try { complete.run(); } catch (Throwable failure) { finish(failure); }
            }));
        });
    }

    private static void finishScreenControls(GuiMekanism<?> gui, String id, AstralSession astral, Map<String, Object> bounds) {
        var mc = Minecraft.getInstance();
        var tileMenu = (MekanismTileContainer<?>) gui.getMenu();
        if (!com.example.mekanismmagic.container.RetainedSlotProfiles.entries(tileMenu.getTileEntity()).isEmpty()) verifyRetainedModule(gui, false, bounds);
        verifySettingsNavigation(gui, id, bounds);
        if (id.equals("witch_brewing_vat")) verifyBrewingSettings(gui, bounds);
        if (RECIPE_BUTTON_CASES.contains(id)) {
            String recipeLabel = Component.translatable("gui.mekanism_magic.recipes").getString();
            var buttons = gui.children().stream().filter(child -> child instanceof MekanismButton candidate
                    && candidate.getMessage().getString().equals(recipeLabel)).map(MekanismButton.class::cast).toList();
            require(buttons.size() == 1, id + " must expose exactly one dedicated recipe button");
            var button = buttons.getFirst();
            require(button.getWidth() == 14 && button.getHeight() == 14,
                    id + " recipe entry must be a compact 14px icon, not a full-width text strip");
            bounds.put("recipeButtonIsCompact14px", true);
            double x = button.getX() + button.getWidth() / 2D, y = button.getY() + button.getHeight() / 2D;
            if (!net.neoforged.fml.ModList.get().isLoaded("jei")) {
                require(!button.active, id + " recipe button is active without JEI");
                dispatchMouseClick(gui, x, y);
                require(mc.screen == gui, id + " disabled recipe button changed the real screen");
                bounds.put("recipeButtonDisabledWithoutJei", true);
            } else {
                require(dispatchMouseClick(gui, x, y) && mc.screen != null && mc.screen != gui && mc.screen.getClass().getName().startsWith("mezz.jei."),
                        id + " recipe button did not open JEI");
                bounds.put("recipeButtonOpenedJei", true); mc.screen.onClose();
                require(mc.screen == gui, id + " recipe button JEI did not return to its machine screen");
            }
            bounds.put("recipeButtonUsedScreenDispatcher", true);
        }
        pending = false; capturing = false; settle = 0; index++; mc.setScreen(null);
        if (astral != null) assertAstralDisposed(astral, id, "normal screen close");
    }

    /** Continue only from a later client tick after two genuine render/event passes, including JEI's layout refresh. */
    private static MachinePanelLayout.Box actualSlotFrame(GuiMekanism<?> gui, mekanism.api.inventory.IInventorySlot role) {
        var matches = gui.getMenu().slots.stream().filter(slot -> slot instanceof InventoryContainerSlot actual
                && actual.getInventorySlot() == role).toList();
        require(role != null && matches.size() == 1, "Arrow endpoint does not have one actual inventory slot");
        var slot = matches.getFirst();
        return new MachinePanelLayout.Box(slot.x - 1, slot.y - 1, 18, 18);
    }
    private static void afterActualFrames(GuiMekanism<?> gui, Runnable step) {
        require(renderedStep == null, "Actual-frame acceptance step was overwritten");
        renderedStepScreen = gui; stepRenderFrames = 0; renderedStep = step;
    }
    private static void renderedSteps(GuiMekanism<?> gui, List<Runnable> steps, int index, Runnable complete) {
        afterActualFrames(gui, () -> {
            if (index == steps.size()) complete.run();
            else { REPORT.put("lastRenderedStep", index); steps.get(index).run(); renderedSteps(gui, steps, index + 1, complete); }
        });
    }

    /** Measure actual menu frames and live widgets, not copied layout constants or 16px item interiors. */
    private static Map<String, Object> assertGeometry(GuiMekanism<?> gui, String id) {
        var mc = Minecraft.getInstance();
        int captionY = gui.getYSize() - 94;
        int captionBottom = captionY + mc.font.lineHeight;
        int inventoryFrameTop = Integer.MAX_VALUE;
        int workBottom = 0;
        int nativeUpgradeSlots = 0;
        int externalPatternSlots = 0;
        int retainedSlots = 0;
        int astralSlots = 0;
        var tileMenu = (MekanismTileContainer<?>) gui.getMenu();
        var retained = com.example.mekanismmagic.container.RetainedSlotProfiles.entries(tileMenu.getTileEntity());
        int expectedRetained = switch (id) { case "spirit_focusing_crucible", "dark_ritual_matrix" -> 14; case "spirit_rite_engine" -> 1; default -> 0; };
        require(retained.size() == expectedRetained, id + " unexpected retained module roles");
        var retainedLayout = retained.isEmpty() ? null : com.example.mekanismmagic.container.RetainedModuleLayout.of(gui.getXSize(), retained.size(), false);
        AstralMaterialModule.Snapshot astral = gui instanceof AstralAdvancedMachineScreen screen ? screen.astralModuleSnapshot() : null;
        if (gui instanceof AstralAdvancedMachineScreen screen) assertAstralSnapshot(screen, id, false, 0, null);
        var workFrames = new ArrayList<MachinePanelLayout.Box>();
        var allFrames = new ArrayList<MachinePanelLayout.Box>();
        for (var slot : gui.getMenu().slots) {
            // Native upgrade-window backing slots sit at (0,0) while the window is closed.
            // Exclude those exact two roles, never arbitrary coordinates or empty/inactive work slots.
            if (slot == tileMenu.getUpgradeSlot() || slot == tileMenu.getUpgradeOutputSlot()) {
                // Native virtual slots remain logically active even when their window is not rendered.
                nativeUpgradeSlots++;
                continue;
            }
            if (slot instanceof mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot wrapped
                    && wrapped.getInventorySlot().getClass().getName().equals(
                            "com.beipuo.mekenergistics.blockentity.slot.MePatternInventorySlot")) {
                // The optional addon renders these exact backing slots only inside its pattern window.
                externalPatternSlots++;
                continue;
            }
            if (slot instanceof mekanism.common.inventory.container.slot.InventoryContainerSlot wrapped) {
                if (astral != null && astral.roles().stream().anyMatch(role -> role.slot() == slot)) {
                    // Only snapshot identities cross-checked against native tile roles may live in this sidebar.
                    // No arbitrary inactive/menu/negative-coordinate slot is exempted from the main-frame checks.
                    astralSlots++;
                    continue;
                }
                int retainedIndex = -1;
                for (int index = 0; index < retained.size(); index++)
                    if (retained.get(index).inventory() == wrapped.getInventorySlot()) retainedIndex = index;
                if (retainedIndex >= 0) {
                    require(!slot.isActive() && slot.x == retainedLayout.slotX(retainedIndex) && slot.y == retainedLayout.slotY(retainedIndex),
                            "A declared retained role is not at its actual closed-module position");
                    retainedSlots++;
                    continue;
                }
            }
            var frame = new MachinePanelLayout.Box(slot.x - 1, slot.y - 1, 18, 18);
            require(frame.x() >= 4 && frame.y() >= 4 && frame.right() <= gui.getXSize() - 4 && frame.bottom() <= gui.getYSize() - 4,
                    id + " complete slot frame outside screen: " + slot.index + " " + frame);
            allFrames.add(frame);
            if (slot.container == mc.player.getInventory()) {
                inventoryFrameTop = Math.min(inventoryFrameTop, frame.y());
            } else {
                require(captionY - frame.bottom() >= 3,
                        id + " work slot frame lacks 3px clearance to inventory title: " + slot.index + " " + frame);
                workFrames.add(frame);
                workBottom = Math.max(workBottom, frame.bottom());
            }
        }
        require(inventoryFrameTop != Integer.MAX_VALUE && inventoryFrameTop - captionBottom >= 3,
                id + " complete inventory frame lacks 3px clearance below its title");
        for (int first = 0; first < allFrames.size(); first++) for (int second = first + 1; second < allFrames.size(); second++)
            require(!allFrames.get(first).overlaps(allFrames.get(second)),
                    id + " complete physical main/player inventory frames overlap: " + allFrames.get(first) + " / " + allFrames.get(second));
        require(retainedSlots == retained.size(), "Retained physical inventory roles were omitted or duplicated");
        require(astralSlots == (astral == null ? 0 : astral.roles().size()), "Astral physical module roles were omitted or duplicated");
        int widgetCount = 0;
        for (var child : gui.children()) {
            if (!(child instanceof GuiElement element) || !element.visible) continue;
            var box = new MachinePanelLayout.Box(element.getRelativeX(), element.getRelativeY(), element.getWidth(), element.getHeight());
            // Outside case tabs remain in their native sidebars; player slots are below the caption.
            if (box.x() < 0 || box.right() > gui.getXSize() || box.y() >= captionY) continue;
            require(captionY - box.bottom() >= 3,
                    id + " work widget lacks 3px clearance to inventory title: " + element.getClass().getName() + " " + box);
            workBottom = Math.max(workBottom, box.bottom());
            widgetCount++;
        }
        require(gui.children().stream().noneMatch(GuiUpArrow.class::isInstance),
                id + " restored a decorative up arrow without a matching upstream/downstream pair");
        var arrows = gui.children().stream().filter(GuiProgress.class::isInstance).map(GuiProgress.class::cast).toList();
        int expectedArrows = expectedArrowCount(id);
        require(arrows.size() == expectedArrows, id + " lost a real process arrow or gained an orphan item arrow");
        var arrowBounds = new ArrayList<MachinePanelLayout.Box>();
        for (var arrow : arrows) {
            var box = new MachinePanelLayout.Box(arrow.getRelativeX(), arrow.getRelativeY(), arrow.getWidth(), arrow.getHeight());
            ProgressType expectedType = id.equals("dark_ritual_matrix") ? ProgressType.DOWN : ProgressType.BAR;
            require(arrow.getWidth() == expectedType.getWidth() && arrow.getHeight() == expectedType.getHeight(),
                    id + " stretched or clipped its native " + expectedType + " arrow pixels/hitbox: " + box);
            if (gui instanceof AstralAdvancedMachineScreen) {
                var kind = ((AstralAdvancedMachineContainer)gui.getMenu()).getTileEntity().kind();
                int expectedX = kind.family == AstralAdvancedMachineKind.Family.TREE ? 91
                        : kind.family == AstralAdvancedMachineKind.Family.TRANSMUTATION || kind.mainCount() == 1 ? 82 : 99;
                require(box.x() == expectedX && box.y() == 32,
                        id + " displaced its verified native BAR work area");
                var tile = ((AstralAdvancedMachineContainer)gui.getMenu()).getTileEntity();
                var inputRoles = switch (kind.family) {
                    case TREE -> java.util.stream.IntStream.of(58, 59);
                    case TRANSMUTATION -> java.util.stream.IntStream.of(58);
                    default -> java.util.stream.IntStream.range(0, kind.mainCount());
                };
                int inputRight = inputRoles
                        .map(role -> actualSlotFrame(gui, tile.role(role)).right()).max().orElseThrow();
                int outputLeft = java.util.stream.IntStream.range(47, 47 + kind.outputCount())
                        .map(role -> actualSlotFrame(gui, tile.role(role)).x()).min().orElseThrow();
                require(Math.abs(2 * box.x() + box.width() - inputRight - outputLeft) <= 1,
                        id + " BAR is not centered between actual complete upstream/downstream slot frames");
            } else if (id.equals("necrotic_fabricator")) {
                var tile = (com.example.mekanismmagic.integration.goety.NecroticFabricatorBlockEntity)tileMenu.getTileEntity();
                int inputRight = java.util.stream.IntStream.range(0, 5)
                        .map(role -> actualSlotFrame(gui, tile.getMaterialSlot(role)).right()).max().orElseThrow();
                int outputLeft = tile.mekanismMagicPatternOutputs().stream().mapToInt(role -> actualSlotFrame(gui, role).x()).min().orElseThrow();
                require(Math.abs(2 * box.x() + box.width() - inputRight - outputLeft) <= 1,
                        id + " BAR is not centered between its real five-input group and output border");
            } else if (id.equals("spirit_focusing_crucible")) {
                var tile = (com.example.mekanismmagic.integration.malum.SpiritFocusingCrucibleBlockEntity)tileMenu.getTileEntity();
                int inputRight = java.util.stream.IntStream.rangeClosed(1, 4)
                        .map(role -> actualSlotFrame(gui, tile.getLogicalSlot(role)).right()).max().orElseThrow();
                int outputLeft = java.util.stream.IntStream.range(16, 20)
                        .map(role -> actualSlotFrame(gui, tile.getLogicalSlot(role)).x()).min().orElseThrow();
                require(Math.abs(2 * box.x() + box.width() - inputRight - outputLeft) <= 1,
                        "Focusing BAR points at a charging slot instead of the real spirit/output groups");
            } else if (id.equals("pulverization_actuator")) {
                var tile = (com.example.mekanismmagic.integration.goety.PulverizationActuatorBlockEntity)tileMenu.getTileEntity();
                if (tile.isInternalMode()) {
                    var input = actualSlotFrame(gui, tile.getBlockInputSlot());
                    var output = actualSlotFrame(gui, tile.getBlockOutputSlot());
                    require(Math.abs(2 * box.x() + box.width() - input.right() - output.x()) <= 1
                                    && Math.abs(2 * box.y() + box.height() - input.y() - input.bottom()) <= 1,
                            "Internal pulverization BAR is not on its actual block processing row");
                }
            }
            require(arrow.getX() == gui.getGuiLeft() + box.x() && arrow.getY() == gui.getGuiTop() + box.y(),
                    id + " native progress click coordinates diverge from its visible widget");
            boolean growthIndicator = id.equals("starlight_immersion_vat") && box.x() == 116 && box.y() == 80;
            if (growthIndicator) require(arrow.getRecipeCategories() == null || arrow.getRecipeCategories().length == 0,
                    "Internal crystal growth is not a fake second JEI recipe area");
            else require(arrow.getRecipeCategories() != null && arrow.getRecipeCategories().length > 0,
                    id + " native progress lost its recipe-viewer hit area");
            for (var frame : allFrames) {
                require(!box.overlaps(frame), id + " native progress hitbox overlaps a complete physical slot frame: " + box + " / " + frame);
            }
            arrowBounds.add(box);
        }
        var result = new LinkedHashMap<String, Object>();
        if (id.equals("dark_ritual_matrix")) {
            var gauges = gui.children().stream().filter(GuiFluidGauge.class::isInstance).map(GuiFluidGauge.class::cast).toList();
            require(gauges.size() == 2, "Dark ritual must display both independent environment reserves");
            var reserveBounds = new ArrayList<MachinePanelLayout.Box>();
            for (int i = 0; i < gauges.size(); i++) {
                var gauge = gauges.get(i);
                var box = new MachinePanelLayout.Box(gauge.getRelativeX(), gauge.getRelativeY(), gauge.getWidth(), gauge.getHeight());
                require(box.equals(new MachinePanelLayout.Box(116, 25 + i * 30, 16, 28)),
                        "Environment reserves must stay within the old gauge footprint: " + box);
                for (var frame : allFrames) require(!box.overlaps(frame), "Environment gauge overlaps a slot frame");
                require(gauge.getTooltipText().stream().map(Component::getString)
                        .noneMatch(text -> text.startsWith("gui.mekanism_magic.")), "Environment tooltip has untranslated keys");
                reserveBounds.add(box);
            }
            require(reserveBounds.get(1).y() - reserveBounds.getFirst().bottom() == 2, "Environment gauges need a 2px gap");
            result.put("independentEnvironmentReserves", reserveBounds);
            result.put("environmentTooltipLocalized", true);
        }
        result.put("captionY", captionY);
        result.put("inventoryFrameTop", inventoryFrameTop);
        result.put("inventoryCaptionClearance", inventoryFrameTop - captionBottom);
        result.put("workCaptionClearance", captionY - workBottom);
        result.put("workFrames", workFrames);
        result.put("excludedNativeUpgradeWindowSlots", nativeUpgradeSlots);
        result.put("excludedExternalPatternWindowSlots", externalPatternSlots);
        result.put("separatelyValidatedRetainedModuleSlots", retainedSlots);
        result.put("separatelyValidatedAstralModuleSlots", astralSlots);
        result.put("workWidgets", widgetCount);
        result.put("nativeArrowBounds", arrowBounds);
        result.put("nativeArrowsAvoidCompleteSlotFrames", true);
        return result;
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static int expectedArrowCount(String id) {
        return switch (id) {
            case "grim_infusion_chamber" -> 4;
            case "spirit_infusion_chamber", "spirit_repair_chamber", "runic_inscriber", "cursed_infusion_chamber",
                    "starlight_infusion_chamber", "dual_fluid_reactor", "spirit_focusing_crucible", "starlight_immersion_vat",
                    "witch_brewing_vat", "miniature_weeping_well", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix",
                    "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler",
                    "focal_combiner", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator",
                    "item_attunement_station", "starmetal_chiseling_workbench", "unchained_transmuter", "focal_transmuter", "tree_beacon_harvester" -> 1;
            default -> 0;
        };
    }

    private static void verifyProcessArrows(GuiMekanism<?> gui, String id, AstralSession astral, Map<String, Object> report) {
        var mc = Minecraft.getInstance();
        int opened = 0, disabled = 0, expected = expectedArrowCount(id);
        for (int workstation = 0; workstation < expected; workstation++) {
            // Returning from JEI reconstructs native widgets: reacquire them from the actual screen each time.
            var arrows = gui.children().stream().filter(GuiProgress.class::isInstance).map(GuiProgress.class::cast).toList();
            require(arrows.size() == expected, id + " lost process arrows after returning from JEI");
            var arrow = arrows.get(workstation);
            require(arrow.getRecipeCategories() != null && arrow.getRecipeCategories().length > 0,
                    id + " actual process arrow has no native JEI category");
            // Native Mek arrows are JEI clickable areas, not onPress callbacks. Exercise MouseHandler's whole event route.
            boolean accepted = dispatchMouseClick(gui, arrow.getX() + arrow.getWidth() / 2D, arrow.getY() + arrow.getHeight() / 2D);
            if (net.neoforged.fml.ModList.get().isLoaded("jei")) {
                require(accepted && mc.screen != null && mc.screen != gui && mc.screen.getClass().getName().startsWith("mezz.jei."),
                        id + " process arrow did not open its actual JEI category");
                if (astral != null) assertAstralDisposed(astral, id, "JEI handoff");
                opened++;
                mc.screen.onClose();
                require(mc.screen == gui, "JEI did not return to the actual machine screen: " + id);
            } else {
                require(mc.screen == gui, id + " arrow changed screens without a recipe viewer");
                disabled++;
            }
            if (astral != null) {
                var screen = (AstralAdvancedMachineScreen)gui;
                int page = astral.initial().layout().pageCount() - 1;
                assertAstralSnapshot(screen, id, true, page, astral);
                assertMainSlotsUnchanged(screen, id, astral);
            }
        }
        require(opened + disabled == expected, id + " mouse dispatch did not exercise every process arrow");
        report.put("workstationArrowsOpenedJei", opened);
        report.put("workstationArrowsDisabledWithoutJei", disabled);
        report.put("workstationArrowsUsedPreScreenPostDispatcher", true);
        report.put("processArrowCount", expected);
    }

    private record SlotPoint(int x, int y) { }
    private record WidgetPoint(GuiElement element, int x, int y) { }
    private record AstralSession(AstralMaterialModule.Snapshot initial, List<Slot> menuOrder,
                                 Map<Slot, SlotPoint> mainSlots, int closedLeft, int closedTop) { }

    private static void verifyAstralModule(AstralAdvancedMachineScreen gui, String id, Map<String, Object> report) {
        var snapshot = gui.astralModuleSnapshot();
        require(snapshot != null, id + " is missing the actual module under test");
        Map<Slot, SlotPoint> mainSlots = new IdentityHashMap<>();
        for (var slot : gui.getMenu().slots)
            if (snapshot.roles().stream().noneMatch(role -> role.slot() == slot)) mainSlots.put(slot, new SlotPoint(slot.x, slot.y));
        var session = new AstralSession(snapshot, List.copyOf(gui.getMenu().slots), mainSlots, gui.getGuiLeft(), gui.getGuiTop());
        assertAstralSnapshot(gui, id, false, 0, session);
        var steps = new ArrayList<Runnable>();
        var pages = new ArrayList<Map<String, Object>>();
        steps.add(() -> { toggleAstralModule(gui, id, true, 0, session); pages.add(astralCoordinates(gui.astralModuleSnapshot())); });
        steps.add(() -> { verifyAstralDisabledPage(gui, id, session); captureAstralPage(gui, id, pages.getFirst()); });
        if (snapshot.layout().pageCount() == 2) {
            steps.add(() -> { changeAstralPage(gui, id, 1, session); pages.add(astralCoordinates(gui.astralModuleSnapshot())); });
            steps.add(() -> { verifyAstralDisabledPage(gui, id, session); captureAstralPage(gui, id, pages.getLast()); });
            steps.add(() -> changeAstralPage(gui, id, 0, session));
            steps.add(() -> changeAstralPage(gui, id, 1, session));
        }
        int page = snapshot.layout().pageCount() - 1;
        var settings = new AstralSettingsSession[1];
        steps.add(() -> settings[0] = openAstralSettings(gui, id, page, session));
        steps.add(() -> toggleAstralModule(gui, id, false, page, session));
        steps.add(() -> toggleAstralModule(gui, id, true, page, session));
        steps.add(() -> closeAstralSettings(gui, id, settings[0]));
        // Real Screen.resize -> init uses the same menu. No copied/fabricated inventory fixture is substituted.
        for (int repeat = 0; repeat < 3; repeat++) steps.add(() -> {
            int left = gui.getGuiLeft(), top = gui.getGuiTop();
            gui.resize(Minecraft.getInstance(), gui.width, gui.height);
            assertAstralSnapshot(gui, id, true, page, session);
            assertMainSlotsUnchanged(gui, id, session);
            require(gui.getGuiLeft() == left && gui.getGuiTop() == top, id + " accumulated a module offset on real screen init");
        });
        renderedSteps(gui, steps, 0, () -> {
            report.put("astralModulePages", pages);
            report.put("astralModuleActualMenuRoles", snapshot.roles().size());
            report.put("astralModuleRepeatedInitPreservedIdentityAndOrigin", true);
            report.put("astralModuleOperationsSeparatedByActualRenderFrames", true);
            verifyProcessArrows(gui, id, session, report);
            verifyAstralModuleAfterArrows(gui, id, session, report);
        });
    }

    private static void verifyAstralModuleAfterArrows(AstralAdvancedMachineScreen gui, String id, AstralSession session,
                                                      Map<String, Object> report) {
        int page = session.initial().layout().pageCount() - 1;
        assertAstralSnapshot(gui, id, true, page, session);
        var steps = new ArrayList<Runnable>();
        for (int repeat = 0; repeat < 3; repeat++) {
            steps.add(() -> { toggleAstralModule(gui, id, false, page, session);
                require(gui.getGuiLeft() == session.closedLeft() && gui.getGuiTop() == session.closedTop(),
                        id + " failed to recover its original closed-module origin"); });
            steps.add(() -> toggleAstralModule(gui, id, true, page, session));
        }
        if (page > 0) steps.add(() -> changeAstralPage(gui, id, 0, session));
        steps.add(() -> toggleAstralModule(gui, id, false, 0, session));
        renderedSteps(gui, steps, 0, () -> {
            assertGeometry(gui, id);
            report.put("astralModuleClosedOpenPageAndJeiPreservedInventory", true);
            report.put("astralModuleUsedPreScreenPostDispatcher", true);
            report.put("astralModuleCenterHasNoPhysicalOrGhostSlot", true);
            finishScreenControls(gui, id, session, report);
        });
    }

    private static void toggleAstralModule(AstralAdvancedMachineScreen gui, String id, boolean open, int page, AstralSession session) {
        var tabs = gui.children().stream().filter(element -> element.getClass().getName().equals(
                "com.example.mekanismmagic.integration.astralsorcery.client.AstralMaterialModule$ModuleTab")).toList();
        require(tabs.size() == 1, id + " must expose one actual Astral nonmodal module tab");
        var tab = (GuiElement)tabs.getFirst();
        var widgets = captureMainWidgets(gui);
        require(dispatchMouseClick(gui, tab.getX() + tab.getWidth() / 2D, tab.getY() + tab.getHeight() / 2D),
                id + " module tab did not receive a native screen click");
        require(Minecraft.getInstance().screen == gui, id + " module replaced the actual machine screen");
        assertAstralSnapshot(gui, id, open, page, session);
        assertMainSlotsUnchanged(gui, id, session);
        assertMainWidgetsUnchanged(gui, id, widgets);
    }

    private static void changeAstralPage(AstralAdvancedMachineScreen gui, String id, int page, AstralSession session) {
        var before = gui.astralModuleSnapshot();
        require(before != null && before.open() && before.layout().page() != page, id + " invalid native page-test setup");
        var control = page > before.layout().page() ? before.next() : before.previous();
        require(control != null && control.visible && control.active && control.getWidth() == 14 && control.getHeight() == 14,
                id + " missing compact native page control");
        var widgets = captureMainWidgets(gui);
        require(dispatchMouseClick(gui, control.getX() + control.getWidth() / 2D, control.getY() + control.getHeight() / 2D),
                id + " actual page control failed the screen input route");
        assertAstralSnapshot(gui, id, true, page, session);
        assertMainSlotsUnchanged(gui, id, session);
        assertMainWidgetsUnchanged(gui, id, widgets);
        var after = gui.astralModuleSnapshot();
        for (var role : before.roles()) require(after.roles().stream().anyMatch(next -> next.logicalRole() == role.logicalRole() && next.frame() == role.frame()),
                id + " paging replaced a physical slot overlay rather than moving its original native identity");
    }

    private static void verifyAstralDisabledPage(AstralAdvancedMachineScreen gui, String id, AstralSession session) {
        var snapshot = gui.astralModuleSnapshot();
        if (snapshot.layout().pageCount() == 1) return;
        var control = snapshot.layout().page() == 0 ? snapshot.previous() : snapshot.next();
        require(control != null && control.visible && !control.active, id + " invalid disabled native page-test setup");
        dispatchMouseClick(gui, control.getX() + control.getWidth() / 2D, control.getY() + control.getHeight() / 2D);
        require(Minecraft.getInstance().screen == gui, id + " disabled page boundary opened a replacement screen");
        assertAstralSnapshot(gui, id, true, snapshot.layout().page(), session);
        assertMainSlotsUnchanged(gui, id, session);
    }

    private static List<WidgetPoint> captureMainWidgets(AstralAdvancedMachineScreen gui) {
        var snapshot = gui.astralModuleSnapshot();
        return gui.children().stream().filter(GuiElement.class::isInstance).map(GuiElement.class::cast)
                .filter(element -> snapshot.roles().stream().noneMatch(role -> role.frame() == element)
                        && snapshot.previous() != element && snapshot.next() != element && snapshot.panelFrame() != element)
                .map(element -> new WidgetPoint(element, element.getRelativeX(), element.getRelativeY())).toList();
    }

    private static void assertMainWidgetsUnchanged(AstralAdvancedMachineScreen gui, String id, List<WidgetPoint> widgets) {
        for (var state : widgets) {
            var element = state.element();
            require(gui.children().stream().anyMatch(child -> child == element) && element.getRelativeX() == state.x() && element.getRelativeY() == state.y(),
                    id + " toggle/page rebuilt or displaced an unrelated native widget: " + element.getClass().getName());
            require(element.getX() == gui.getGuiLeft() + state.x() && element.getY() == gui.getGuiTop() + state.y(),
                    id + " absolute native click coordinates did not follow whole-GUI recentering: " + element.getClass().getName());
        }
    }

    private static void assertMainSlotsUnchanged(AstralAdvancedMachineScreen gui, String id, AstralSession session) {
        var actual = gui.getMenu().slots;
        require(actual.size() == session.menuOrder().size(), id + " changed actual menu slot count");
        for (int index = 0; index < actual.size(); index++) require(actual.get(index) == session.menuOrder().get(index),
                id + " reordered or replaced an actual menu/player inventory slot");
        for (var entry : session.mainSlots().entrySet()) require(entry.getKey().x == entry.getValue().x() && entry.getKey().y == entry.getValue().y(),
                id + " module/re-init/JEI changed a main or player inventory coordinate");
    }

    private static void assertAstralDisposed(AstralSession session, String id, String action) {
        for (var role : session.initial().roles()) require(role.slot().x == role.originalX() && role.slot().y == role.originalY(),
                id + " did not restore actual module inventory coordinates on " + action + ": " + role.logicalRole());
    }

    private record AstralSettingsSession(GuiMachineSettingsWindow settings, List<GuiElement> controls, int x, int y, String section) { }
    private static AstralSettingsSession openAstralSettings(AstralAdvancedMachineScreen gui, String id, int page, AstralSession session) {
        var tabs = gui.children().stream().filter(GuiMachineSettingsTab.class::isInstance).map(GuiMachineSettingsTab.class::cast).toList();
        require(tabs.size() == 1, id + " lost the single unified settings entry while its module is open");
        var tab = tabs.getFirst();
        require(dispatchMouseClick(gui, tab.getX() + tab.getWidth() / 2D, tab.getY() + tab.getHeight() / 2D),
                id + " open module blocked its actual settings tab");
        var windows = new ArrayList<GuiMachineSettingsWindow>();
        for (var window : gui.getWindows()) if (window instanceof GuiMachineSettingsWindow settings) windows.add(settings);
        require(windows.size() == 1 && Minecraft.getInstance().screen == gui, id + " settings is not one native nonmodal window");
        var settings = windows.getFirst();
        var kind = ((AstralAdvancedMachineContainer)gui.getMenu()).getTileEntity().kind();
        boolean workSupported = switch (kind.family) {
            case ALTAR, TREE, TRANSMUTATION, COMBINATION, GENERATION, ALCHEMY, CRYSTALLIZATION, CELESTIAL, GEM -> true;
            default -> false;
        };
        require(settings.sections().stream().anyMatch(section -> section.id().equals("astral_advanced_work")) == workSupported,
                id + " exposes unsupported or lost actual world-work settings");
        String targetId = workSupported ? "astral_advanced_work" : "ae";
        var targetSection = settings.sections().stream().filter(section -> section.id().equals(targetId)).findFirst().orElseThrow(
                () -> new AssertionError(id + " lost its actual " + targetId + " settings section"));
        String work = targetSection.title().getString();
        var navigation = settings.children().stream().filter(element -> element instanceof MekanismButton button
                && button.getMessage().getString().equals(work)).toList();
        require(navigation.size() == 1, id + " actual work-section navigation is missing/duplicated");
        var button = navigation.getFirst();
        require(button.getHeight() == 14 && dispatchMouseClick(gui, button.getX() + button.getWidth() / 2D, button.getY() + button.getHeight() / 2D),
                id + " module blocked native compact settings navigation");
        require(settings.selectedSectionId().equals(targetId), id + " settings click did not select its actual machine section");
        assertCompactSettingsControls(settings, id);
        assertAstralSnapshot(gui, id, true, page, session);
        return new AstralSettingsSession(settings, List.copyOf(settings.children()), settings.getRelativeX(), settings.getRelativeY(), targetId);
    }
    private static void closeAstralSettings(AstralAdvancedMachineScreen gui, String id, AstralSettingsSession session) {
        var settings = session.settings(); var controls = session.controls();
        require(gui.getWindows().stream().filter(window -> window == settings).count() == 1
                        && settings.getRelativeX() == session.x() && settings.getRelativeY() == session.y()
                        && settings.getX() == gui.getGuiLeft() + session.x() && settings.getY() == gui.getGuiTop() + session.y()
                        && settings.selectedSectionId().equals(session.section())
                        && settings.children().size() == controls.size(),
                id + " whole-GUI recentering discarded or desynchronized the existing native settings window");
        for (int index = 0; index < controls.size(); index++) require(settings.children().get(index) == controls.get(index),
                id + " module toggle rebuilt settings controls instead of preserving native window identity");
        closeSettingsViaMouse(gui, settings, id);
        require(Minecraft.getInstance().screen == gui, id + " settings close replaced its actual machine screen");
    }

    private static void assertCompactSettingsControls(GuiMachineSettingsWindow settings, String id) {
        var mc = Minecraft.getInstance();
        require(settings.getX() >= 0 && settings.getY() >= 0 && settings.getX() + settings.getWidth() <= mc.getWindow().getGuiScaledWidth()
                        && settings.getY() + settings.getHeight() <= mc.getWindow().getGuiScaledHeight(),
                id + " actual settings window leaves the real scaled viewport");
        for (var child : settings.children()) if (child instanceof MekanismButton button && child.visible) {
            if (button instanceof GuiCloseButton) {
                // This native overload takes (squareSize=8, squareTextureSize=12), not (width=8,height=12).
                require(button.getWidth() == 8 && button.getHeight() == 8 && button.getRelativeX() == settings.getRelativeX() + 6
                                && button.getRelativeY() == settings.getRelativeY() + 6,
                        id + " altered its native8×8 window close control (12×12 source texture)");
                continue;
            }
            require(button.getHeight() == 14 && button.getRelativeX() >= settings.getRelativeX() + 4
                            && button.getRelativeX() + button.getWidth() <= settings.getRelativeX() + settings.getWidth() - 4
                            && button.getRelativeY() + button.getHeight() <= settings.getRelativeY() + settings.getHeight() - 4,
                    id + " visible settings option is not a compact14px control with4px complete-border clearance");
        }
    }

    private static void verifySettingsNavigation(GuiMekanism<?> gui, String id, Map<String, Object> report) {
        var entries = gui.children().stream().filter(GuiMachineSettingsTab.class::isInstance).map(GuiMachineSettingsTab.class::cast).toList();
        require(entries.size() == 1, id + " must expose one unified native settings entry");
        var entry = entries.getFirst();
        require(dispatchMouseClick(gui, entry.getX() + entry.getWidth() / 2D, entry.getY() + entry.getHeight() / 2D),
                id + " actual settings entry did not receive the screen-dispatched click");
        var windows = new ArrayList<GuiMachineSettingsWindow>();
        for (var window : gui.getWindows()) if (window instanceof GuiMachineSettingsWindow settings) windows.add(settings);
        require(windows.size() == 1 && Minecraft.getInstance().screen == gui, id + " settings opened a modal/replacement screen");
        var settings = windows.getFirst();
        var sections = List.copyOf(settings.sections());
        require(!sections.isEmpty() && sections.getFirst().id().equals("theme"), id + " lost its actual common appearance section");
        for (var section : sections) {
            MekanismButton navigation = null;
            for (int attempt = 0; attempt < sections.size(); attempt++) {
                var matches = settings.children().stream().filter(child -> child instanceof MekanismButton button
                        && button.getRelativeY() == settings.getRelativeY() + GuiMachineSettingsWindow.NAV_Y
                        && button.getMessage().getString().equals(section.title().getString())).map(MekanismButton.class::cast).toList();
                require(matches.size() <= 1, id + " duplicated actual settings navigation: " + section.id());
                if (!matches.isEmpty()) { navigation = matches.getFirst(); break; }
                var next = settings.children().stream().filter(child -> child instanceof MekanismButton button && button.active
                        && button.getRelativeY() == settings.getRelativeY() + GuiMachineSettingsWindow.NAV_Y
                        && button.getMessage().getString().equals("›")).map(MekanismButton.class::cast).toList();
                require(next.size() == 1, id + " missing actual native navigation page for " + section.id());
                var button = next.getFirst();
                require(dispatchMouseClick(gui, button.getX() + button.getWidth() / 2D, button.getY() + button.getHeight() / 2D),
                        id + " native settings page click did not reach the screen dispatcher");
            }
            require(navigation != null, id + " cannot reach its actual settings section: " + section.id());
            if (!settings.selectedSectionId().equals(section.id())) require(dispatchMouseClick(gui,
                    navigation.getX() + navigation.getWidth() / 2D, navigation.getY() + navigation.getHeight() / 2D),
                    id + " actual settings section did not accept a native input click: " + section.id());
            require(settings.selectedSectionId().equals(section.id()) && Minecraft.getInstance().screen == gui,
                    id + " native settings navigation changed screen or failed to select " + section.id());
            assertCompactSettingsControls(settings, id);
            if (id.equals("dark_ritual_matrix") && section.id().equals("goety_world_machine_work")) {
                var automatic = settings.children().stream().filter(child -> child instanceof MekanismButton button
                        && button.getMessage().getString().contains(Component.translatable("gui.mekanism_magic.dark_ritual.auto").getString())).toList();
                require(automatic.size() == 1, "Dark ritual must expose one opt-in automatic-crafting control");
                report.put("automaticCraftingControlVisible", true);
            }
            if (id.equals("dark_ritual_matrix") && section.id().equals("ae")) {
                var fluidInputs = settings.children().stream()
                        .filter(com.example.mekanismmagic.client.gui.MachineAeSettingsSection.Toggle.class::isInstance)
                        .map(com.example.mekanismmagic.client.gui.MachineAeSettingsSection.Toggle.class::cast)
                        .filter(toggle -> toggle.input() && toggle.kind()
                                == com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks.INPUT_FLUIDS).toList();
                require(fluidInputs.size() == 1, "Dark ritual settings must expose one independent AE fluid-input toggle");
                require(fluidInputs.getFirst().getMessage().getString().contains(
                                Component.translatable("gui.mekanism_magic.ae_config.feature.fluids").getString()),
                        "Environment fluid input is missing its localized label");
                report.put("environmentFluidInputToggleVisible", true);
            }
        }
        if (id.equals("dark_ritual_matrix") && net.neoforged.fml.ModList.get().isLoaded("ae2"))
            require(Boolean.TRUE.equals(report.get("environmentFluidInputToggleVisible")), "AE-loaded dark ritual lacks its fluid-supply settings");
        if (id.equals("dark_ritual_matrix")) require(Boolean.TRUE.equals(report.get("automaticCraftingControlVisible")),
                "Dark ritual lacks its explicit automatic-crafting control");
        closeSettingsViaMouse(gui, settings, id);
        require(Minecraft.getInstance().screen == gui, id + " settings close replaced the machine screen");
        report.put("unifiedSettingsSectionsUsedPreScreenPostDispatcher", sections.stream().map(section -> section.id()).toList());
        report.put("settingsOptionsKeepNative14pxAndBorderClearance", true);
    }

    private static void closeSettingsViaMouse(GuiMekanism<?> gui, GuiMachineSettingsWindow settings, String id) {
        var controls = settings.children().stream().filter(GuiCloseButton.class::isInstance).map(GuiCloseButton.class::cast).toList();
        require(controls.size() == 1, id + " lost its native settings close button");
        var button = controls.getFirst();
        require(dispatchMouseClick(gui, button.getX() + button.getWidth() / 2D, button.getY() + button.getHeight() / 2D)
                        && gui.getWindows().stream().noneMatch(window -> window == settings),
                id + " actual native window close control did not close through the screen dispatcher");
    }

    private static Map<String, Object> astralCoordinates(AstralMaterialModule.Snapshot snapshot) {
        var result = new LinkedHashMap<String, Object>();
        result.put("page", snapshot.layout().page()); result.put("panel", snapshot.layout().panel());
        result.put("actualRoles", snapshot.roles().stream().filter(AstralMaterialModule.RoleSnapshot::visible)
                .map(role -> Map.of("logical", role.logicalRole(), "menuIndex", role.slot().index, "x", role.itemX(), "y", role.itemY())).toList());
        return result;
    }
    private static void captureAstralPage(AstralAdvancedMachineScreen gui, String id, Map<String, Object> report) {
        var mc = Minecraft.getInstance(); var snapshot = gui.astralModuleSnapshot();
        String filename = id + "-module-page-" + snapshot.layout().page() + "-scale-" + mc.options.guiScale().get() + ".png";
        report.put("screenshot", mc.gameDirectory.toPath().resolve("screenshots/" + filename).toString());
        Screenshot.grab(mc.gameDirectory, filename, mc.getMainRenderTarget(), ignored -> { });
    }

    private static void assertAstralSnapshot(AstralAdvancedMachineScreen gui, String id, boolean open, int page, AstralSession session) {
        var menu = (AstralAdvancedMachineContainer)gui.getMenu();
        var tile = menu.getTileEntity();
        var kind = tile.kind();
        var expectedRoles = kind.moduleRoles();
        var snapshot = gui.astralModuleSnapshot();
        if (snapshot != null) REPORT.put("lastAstralModule", Map.of("id", id, "open", snapshot.open(), "visible", snapshot.visible(),
                "page", snapshot.layout().page(), "panel", snapshot.layout().panel(), "roles", snapshot.roles().stream().map(role -> Map.of(
                        "logical", role.logicalRole(), "index", role.slot().index, "page", role.page(), "x", role.slot().x, "y", role.slot().y,
                        "active", role.slot().isActive(), "visible", role.visible(), "original", new SlotPoint(role.originalX(), role.originalY()),
                        "frame", role.frame() == null ? "absent" : new SlotPoint(role.frame().getRelativeX(), role.frame().getRelativeY()))).toList()));
        if (expectedRoles.isEmpty()) {
            require(snapshot == null && gui.children().stream().noneMatch(child -> child.getClass().getName().equals(
                    "com.example.mekanismmagic.integration.astralsorcery.client.AstralMaterialModule$ModuleTab")),
                    id + " invented a module for a family without physical retained roles");
            return;
        }
        require(snapshot != null && snapshot.open() == open && snapshot.visible() == open && snapshot.layout().page() == page,
                id + " actual module open/visibility/page state differs from the native click result");
        require(snapshot.roles().size() == expectedRoles.size() && new HashSet<>(snapshot.roles().stream().map(AstralMaterialModule.RoleSnapshot::logicalRole).toList()).equals(new HashSet<>(expectedRoles)),
                id + " module snapshot omitted or duplicated an actual logical role");
        boolean altar = kind.family == AstralAdvancedMachineKind.Family.ALTAR;
        Set<Integer> nativeRelayRoles = new HashSet<>();
        if (altar) {
            for (int cell = 0; cell < 25; cell++) if (cell != 12) nativeRelayRoles.add(9 + cell);
            Set<Integer> actual = new HashSet<>(expectedRoles);
            Set<Integer> required = new HashSet<>(nativeRelayRoles);
            for (int logical = 34; logical <= 41; logical++) required.add(logical);
            required.addAll(List.of(56, 57, 42));
            require(actual.equals(required) && actual.size() == 35 && tile.role(21) == null && snapshot.layout().pageCount() == 2,
                    id + " native matrix is not exactly 24 relays plus 10 extras and a focus (center empty)");
        } else require(snapshot.layout().pageCount() == 1 && expectedRoles.size() == 1,
                id + " small native tool/focus module is not compact");

        var layout = snapshot.layout();
        var panel = layout.panel();
        var nativePanel = snapshot.panelFrame();
        require(nativePanel != null && gui.children().stream().filter(child -> child == nativePanel).count() == 1
                        && nativePanel.visible == open && !nativePanel.active
                        && nativePanel.getRelativeX() == panel.x() && nativePanel.getRelativeY() == panel.y()
                        && nativePanel.getWidth() == panel.width() && nativePanel.getHeight() == panel.height()
                        && nativePanel.getX() == gui.getGuiLeft() + panel.x() && nativePanel.getY() == gui.getGuiTop() + panel.y(),
                id + " complete actual panel has no identity-correct native GUI/exclusion element");
        var nativeAreas = mekanism.client.recipe_viewer.GuiElementHandler.getGuiExtraAreas(gui);
        require(nativeAreas.stream().anyMatch(area -> area.getX() == nativePanel.getX() && area.getY() == nativePanel.getY()
                        && area.getWidth() == panel.width() && area.getHeight() == panel.height()) == open,
                id + " complete actual open module is not in native recipe-viewer exclusion areas (or closed module reserves unused area)");
        require(DockedPanelLayout.BORDER == 2 && DockedPanelLayout.PADDING == 4 && panel.headerHeight() == 16,
                id + " module changed the shared 2px rim / 4px padding / compact header primitives");
        require(panel.x() == gui.getXSize() + DockedPanelLayout.GAP && panel.y() == 12,
                id + " module was hard-coded into native side tabs instead of the shared dock gap");
        var envelope = layout.envelope(gui.getXSize(), gui.getYSize(), open);
        require(gui.getGuiLeft() == envelope.centeredLeft(gui.width) && gui.getGuiTop() == envelope.centeredTop(gui.height),
                id + " did not center the whole actual GUI/module/native-tab envelope");
        require(gui.getGuiLeft() + envelope.left() >= 0 && gui.getGuiLeft() + envelope.right() <= gui.width
                        && gui.getGuiTop() + envelope.top() >= 0 && gui.getGuiTop() + envelope.bottom() <= gui.height,
                id + " complete main case/module/native-tab envelope is outside the real scaled viewport");
        Set<Slot> physical = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<GuiSlot> frames = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<SlotPoint> positions = new HashSet<>();
        int visible = 0;
        List<Integer> extras = List.of(34, 35, 36, 37, 38, 39, 40, 41, 56, 57, 42);
        for (var role : snapshot.roles()) {
            int logical = role.logicalRole();
            int nativePage = altar && !nativeRelayRoles.contains(logical) ? 1 : 0;
            boolean expectedVisible = open && nativePage == page;
            var slot = role.slot(); var frame = role.frame();
            require(role.page() == nativePage && role.backing() == tile.role(logical) && slot.getInventorySlot() == role.backing(),
                    id + " snapshot does not name its original tile/menu backing role: " + logical);
            require(menu.getInventoryContainerSlots().stream().filter(candidate -> candidate == slot).count() == 1
                            && menu.getInventoryContainerSlots().stream().filter(candidate -> candidate.getInventorySlot() == role.backing()).count() == 1,
                    id + " real physical module role is absent or duplicated in the actual menu: " + logical);
            require(physical.add(slot) && frame != null && frames.add(frame) && gui.children().stream().filter(child -> child == frame).count() == 1,
                    id + " module uses copied/duplicated/missing native slot identities: " + logical);
            require(role.originalX() == AstralAdvancedMachineKind.slotX(logical) && role.originalY() == AstralAdvancedMachineKind.slotY(logical),
                    id + " saved original role position accumulated a sidebar offset: " + logical);
            if (session != null) {
                var original = session.initial().roles().stream().filter(entry -> entry.logicalRole() == logical).findFirst().orElseThrow();
                require(original.slot() == slot && original.backing() == role.backing() && original.originalX() == role.originalX() && original.originalY() == role.originalY(),
                        id + " module/JEI/re-init replaced its actual inventory identity or original coordinate: " + logical);
            }
            require(role.itemX() == slot.x && role.itemY() == slot.y && positions.add(new SlotPoint(slot.x, slot.y)),
                    id + " module snapshot coordinates do not uniquely identify actual menu slots: " + logical);
            require(role.visible() == expectedVisible && slot.isActive() == expectedVisible && frame.visible == expectedVisible && !frame.active,
                    id + " exact module role visibility/activity does not match its page/open state: " + logical);
            require(frame.getWidth() == 18 && frame.getHeight() == 18 && frame.getRelativeX() == slot.x - 1 && frame.getRelativeY() == slot.y - 1
                            && frame.getX() == gui.getGuiLeft() + slot.x - 1 && frame.getY() == gui.getGuiTop() + slot.y - 1,
                    id + " native complete slot frame/input geometry diverged from its actual physical inventory: " + logical);
            int x, y;
            if (nativePage != page) {
                require(slot.x + 17 < 0, id + " hidden non-current page remained inside the clickable main or module area: " + logical);
                continue;
            } else if (altar && page == 0) {
                int cell = logical - 9;
                x = panel.x() + 4 + cell % 5 * 18 + 1;
                y = panel.y() + 16 + 4 + cell / 5 * 18 + 1;
            } else if (altar) {
                int index = extras.indexOf(logical), columns = Math.min(4, extras.size() - index / 4 * 4);
                require(index >= 0, id + " unexpected auxiliary role");
                x = panel.x() + (panel.width() - columns * 18) / 2 + index % 4 * 18 + 1;
                y = panel.y() + 16 + 4 + index / 4 * 18 + 1;
            } else {
                x = panel.x() + (panel.width() - 18) / 2 + 1;
                y = panel.y() + 16 + 4 + 1;
            }
            require(slot.x == x && slot.y == y, id + " actual native role is not in its intended matrix/tool cell: " + logical);
            require(slot.x - 1 >= panel.x() + 4 && slot.x + 17 <= panel.x() + panel.width() - 4
                            && slot.y - 1 >= panel.y() + panel.headerHeight() + 4 && slot.y + 17 <= panel.y() + panel.height() - 4,
                    id + " complete18px slot frame touches the shared4px panel content edge: " + logical);
            if (expectedVisible) visible++;
        }
        require(visible == (open ? altar ? page == 0 ? 24 : 11 : 1 : 0),
                id + " module hid actual current-page inventory roles to evade geometry/input validation");
        if (altar && page == 0) {
            var center = new MachinePanelLayout.Box(panel.x() + 4 + 36, panel.y() + 16 + 4 + 36, 18, 18);
            require(layout.emptyMatrixCenter().isPresent(), id + " missing native empty-center geometry");
            for (var slot : gui.getMenu().slots) require(!center.overlaps(new MachinePanelLayout.Box(slot.x - 1, slot.y - 1, 18, 18)),
                    id + " real inventory slot intrudes into the native empty relay center");
            for (var child : gui.children()) if (child instanceof GuiSlot frame) require(!center.overlaps(
                    new MachinePanelLayout.Box(frame.getRelativeX(), frame.getRelativeY(), frame.getWidth(), frame.getHeight())),
                    id + " ghost/native visual slot intrudes into the empty relay center");
        } else require(layout.emptyMatrixCenter().isEmpty(), id + " small/tool page invented a relay center");
        if (altar) {
            require(snapshot.previous() != null && snapshot.next() != null, id + " missing actual native module paging controls");
            for (var control : List.of(snapshot.previous(), snapshot.next())) {
                require(gui.children().stream().filter(child -> child == control).count() == 1 && control.getWidth() == 14 && control.getHeight() == 14
                                && control.visible == open && control.getRelativeX() >= panel.x() + 4
                                && control.getRelativeX() + 14 <= panel.x() + panel.width() - 4
                                && control.getRelativeY() + 14 == panel.y() + panel.height() - 4,
                        id + " paging controls are copied, oversized or touch the module border");
                require(control.getX() == gui.getGuiLeft() + control.getRelativeX() && control.getY() == gui.getGuiTop() + control.getRelativeY(),
                        id + " page hitbox did not follow whole-GUI recentering");
            }
            require(snapshot.previous().active == (open && page > 0) && snapshot.next().active == (open && page == 0),
                    id + " module boundary page control is not correctly disabled");
        } else require(snapshot.previous() == null && snapshot.next() == null, id + " one-tool module wasted space on page controls");
        if (open) {
            var panelBox = new MachinePanelLayout.Box(panel.x(), panel.y(), panel.width(), panel.height());
            for (var child : gui.children()) if (child instanceof GuiElement element && element.visible && !frames.contains(element)
                    && element != snapshot.previous() && element != snapshot.next() && element != nativePanel) {
                var box = new MachinePanelLayout.Box(element.getRelativeX(), element.getRelativeY(), element.getWidth(), element.getHeight());
                require(!panelBox.overlaps(box), id + " actual module panel overlaps a native tab/main control: " + element.getClass().getName());
            }
        }
    }

    private static void verifyRetainedModule(GuiMekanism<?> gui, boolean open, Map<String, Object> report) {
        var tabs = gui.children().stream().filter(element -> element.getClass().getName().equals(
                "com.example.mekanismmagic.client.gui.RetainedItemModule$ModuleTab")).toList();
        require(tabs.size() == 1, "Retained module must use exactly one shared non-modal tab");
        var tab = (GuiElement) tabs.getFirst();
        require(dispatchMouseClick(gui, tab.getX() + tab.getWidth() / 2D, tab.getY() + tab.getHeight() / 2D),
                "Retained module did not accept the actual screen-dispatched toggle");
        var tileMenu = (mekanism.common.inventory.container.tile.MekanismTileContainer<?>) gui.getMenu();
        var retained = com.example.mekanismmagic.container.RetainedSlotProfiles.entries(tileMenu.getTileEntity());
        var layout = com.example.mekanismmagic.container.RetainedModuleLayout.of(gui.getXSize(), retained.size(), false);
        require(!retained.isEmpty(), "Retained module lost its actual inventory roles");
        for (int index = 0; index < retained.size(); index++) {
            var inventory = retained.get(index).inventory();
            var physical = tileMenu.getInventoryContainerSlots().stream().filter(slot -> slot.getInventorySlot() == inventory).toList();
            require(physical.size() == 1 && physical.getFirst().isActive() == open,
                    "Retained toggle changed the physical inventory identity or failed to expose its slot");
            var slot = physical.getFirst();
            require(slot.x == layout.slotX(index) && slot.y == layout.slotY(index), "Retained slot jumped on reopen/JEI return");
            require(slot.x - 1 >= layout.panelX() + DockedPanelLayout.PADDING && slot.x + 17 <= layout.panelX() + layout.width() - DockedPanelLayout.PADDING
                            && slot.y + 17 <= layout.panelY() + layout.height() - DockedPanelLayout.PADDING,
                    "Complete retained slot frame touches the panel edge");
        }
        require(Minecraft.getInstance().screen == gui, "Retained module opened a blocking replacement screen");
        report.put(open ? "retainedModuleOpenedWithoutReplacingScreen" : "retainedModuleClosedAfterOtherControls", true);
    }

    private static boolean dispatchMouseClick(GuiMekanism<?> gui, double x, double y) {
        boolean accepted = ClientHooks.onScreenMouseClickedPre(gui, x, y, 0);
        if (!accepted) accepted = ClientHooks.onScreenMouseClickedPost(gui, x, y, 0, gui.mouseClicked(x, y, 0));
        var current = Minecraft.getInstance().screen;
        if (current != null && !ClientHooks.onScreenMouseReleasedPre(current, x, y, 0))
            ClientHooks.onScreenMouseReleasedPost(current, x, y, 0, current.mouseReleased(x, y, 0));
        return accepted;
    }

    private static void verifyBrewingSettings(GuiMekanism<?> gui, Map<String, Object> report) {
        var entries = gui.children().stream().filter(element -> element instanceof com.example.mekanismmagic.client.gui.GuiMachineSettingsTab).toList();
        require(entries.size() == 1, "Brewing must keep the single shared machine settings entry");
        var entry = (GuiElement)entries.getFirst();
        dispatchMouseClick(gui, entry.getX() + entry.getWidth() / 2D, entry.getY() + entry.getHeight() / 2D);
        var windows = new ArrayList<com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow>();
        for (var window : gui.getWindows()) if (window instanceof com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow settings) windows.add(settings);
        require(windows.size() == 1 && Minecraft.getInstance().screen == gui, "Settings must be one native non-modal window");
        var settings = windows.getFirst();
        String work = Component.translatable("gui.mekanism_magic.settings.work").getString();
        var navigation = settings.children().stream().filter(element -> element instanceof MekanismButton button
                && button.getMessage().getString().equals(work)).toList();
        require(navigation.size() == 1, "Brewing work section is missing or duplicated");
        var nav = navigation.getFirst();
        dispatchMouseClick(gui, nav.getX() + nav.getWidth() / 2D, nav.getY() + nav.getHeight() / 2D);
        int controls = 0;
        for (String action : List.of("stir", "discard")) {
            String label = Component.translatable("gui.mekanism_magic.witch_vat." + action).getString();
            var buttons = settings.children().stream().filter(element -> element instanceof MekanismButton button
                    && button.getMessage().getString().equals(label)).toList();
            require(buttons.size() == 1, "Actual brewing control is missing from its work section: " + action);
            var button = buttons.getFirst();
            require(button.getHeight() == 14 && button.getRelativeX() >= settings.getRelativeX() + 3
                            && button.getRelativeX() + button.getWidth() <= settings.getRelativeX() + settings.getWidth() - 3
                            && button.getRelativeY() + button.getHeight() <= settings.getRelativeY() + settings.getHeight() - 3,
                    "Brewing work control is not compact or overlaps its native window border");
            // This acceptance world contains an empty pot; neither control can discard real user work.
            require(dispatchMouseClick(gui, button.getX() + button.getWidth() / 2D, button.getY() + button.getHeight() / 2D),
                    "Work control did not receive the actual screen-dispatched click");
            controls++;
        }
        closeSettingsViaMouse(gui, settings, "witch_brewing_vat");
        require(Minecraft.getInstance().screen == gui, "Closing settings replaced the machine screen");
        report.put("unifiedWorkControlsUsedScreenDispatcher", controls);
        report.put("settingsKeptMachineScreen", true);
    }

    private static void finish(Throwable failure) {
        if (stopping) return;
        stopping = true;
        renderedStep = null; renderedStepScreen = null;
        // Leave JEI/machine UI while its runtime still exists, before Minecraft.stop unloads the acceptance world.
        // Keep the primary assertion even if a secondary cleanup callback also fails.
        try { Minecraft.getInstance().setScreen(null); }
        catch (Throwable cleanup) { REPORT.put("screenCleanupFailure", cleanup.toString()); if (failure == null) failure = cleanup; else failure.addSuppressed(cleanup); }
        REPORT.put("status", failure == null ? "PASS" : "FAIL");
        REPORT.put("screens", SCREENS);
        REPORT.put("missingMachines", MISSING_MACHINES);
        if (failure != null) REPORT.put("failure", failure.toString());
        try {
            Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("extended-compat-ui.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
        } catch (Exception writeFailure) { throw new IllegalStateException(writeFailure); }
        if (failure != null) MekanismMagic.LOGGER.error("Extended compatibility client acceptance failed", failure);
        Minecraft.getInstance().stop();
    }
}
