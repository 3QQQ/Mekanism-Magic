package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.client.gui.MagicGuiTextures;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import com.example.mekanismmagic.integration.universal.client.WorkshopSidebars;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.tab.GuiRedstoneControlTab;
import mekanism.client.gui.element.tab.window.GuiSideConfigurationTab;
import mekanism.client.gui.element.tab.window.GuiTransporterConfigTab;
import mekanism.client.gui.element.tab.window.GuiUpgradeWindowTab;
import mekanism.client.gui.element.window.GuiSideConfiguration;
import mekanism.client.gui.element.window.GuiTransporterConfig;
import mekanism.client.gui.element.window.GuiUpgradeWindow;
import com.example.mekanismmagic.config.MagicClientConfig;
import com.example.mekanismmagic.config.MagicClientConfig.GuiStyle;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Optional contact sheet and real menu checks in the existing isolated Mohist client. */
final class DevelopmentWorkshopGallery {
    private static final List<String> SINGLES = List.of("universal_magic_machine", "universal_magic_assembly",
            "universal_magic_ritual", "universal_magic_resource", "universal_magic_collector");
    private static final List<String> TIERS = List.of("basic", "advanced", "elite", "ultimate",
            "absolute", "supreme", "cosmic", "infinite");
    private static final List<String> IDS = ids();
    private static final String LEGACY = "source_generator";
    private static final String MEK_SINGLE = "mekanism:enrichment_chamber", MEK_FACTORY = "mekanism:basic_enriching_factory";
    private final Map<String, WorkshopMekReference> nativeScreens = new java.util.LinkedHashMap<>();
    private static final ResourceLocation INPUT = ResourceLocation.parse("mekanism:gui/slot/input.png");

    private record View(String id, GuiStyle style, String name) { }
    private enum Stage {
        SETUP, MOVE_MODEL, RECORD_MODEL, MOVE_MENU, OPEN_MENU, RECORD_MENU, PROBE_MENU,
        SIDE_OPEN, TRANSPORT_OPEN, UPGRADE_OPEN, PICKER_UPGRADE_OPEN, DONE
    }

    private final List<View> menus = new ArrayList<>();
    private final List<String> checked = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private final List<String> checkedDocks = new ArrayList<>();
    private static final boolean DOCKS_ONLY = Boolean.getBoolean("mekanism_magic.development_workshop_docks_only");
    private Stage stage = Stage.SETUP;
    private CompletableFuture<Integer> serverProperties;
    private int baseProperties, syncedWindows;
    private int index, wait;
    private int oldFov;
    private boolean oldHud;
    private GuiStyle oldStyle;

    private static List<String> ids() {
        var result = new ArrayList<>(SINGLES);
        for (String family : List.of("conversion", "assembly")) {
            for (String tier : TIERS) result.add(tier + "_universal_" + family + "_factory");
        }
        result.addAll(List.of("mohist_core", "mohist_pattern_vault", "mohist_base", "mohist_axis", "mohist_arc"));
        return List.copyOf(result);
    }

    private static Block block(String name) {
        var id = name.contains(":") ? ResourceLocation.parse(name) : ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, name);
        return BuiltInRegistries.BLOCK.getOptional(id).orElseThrow();
    }

    private static BlockPos position(int i) { return new BlockPos(105 + i % 6 * 8, 92, -23 + i / 6 * 9); }
    private static BlockPos position(String id) {
        if (id.equals(LEGACY)) return position(IDS.size());
        if (id.equals(MEK_SINGLE)) return position(IDS.size()+1);
        if (id.equals(MEK_FACTORY)) return position(IDS.size()+2);
        return position(IDS.indexOf(id));
    }

    String tick(Minecraft mc, Map<String, Object> report) {
        if (wait-- > 0) return null;
        switch (stage) {
            case SETUP -> {
                if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
                oldFov = mc.options.fov().get();
                oldHud = mc.options.hideGui;
                oldStyle = MagicClientConfig.guiStyle();
                mc.options.fov().set(43);
                mc.options.hideGui = true;
                mc.gui.getChat().clearMessages(false);
                menus.add(new View(MEK_SINGLE, GuiStyle.MEKANISM, "mek-single-reference"));
                menus.add(new View(MEK_FACTORY, GuiStyle.MEKANISM, "mek-factory-reference"));
                for (String id : IDS) {
                    if (SINGLES.contains(id) || id.endsWith("_factory")) menus.add(new View(id, GuiStyle.MEKANISM, id));
                }
                menus.add(new View("universal_magic_resource", GuiStyle.MAGIC, "resource-magic"));
                menus.add(new View("universal_magic_resource", GuiStyle.AE, "resource-ae"));
                menus.add(new View(LEGACY, GuiStyle.MEKANISM, "legacy-reference"));
                DevelopmentMohistClient.server(mc, DevelopmentWorkshopGallery::setUp);
                stage = DOCKS_ONLY ? Stage.MOVE_MENU : Stage.MOVE_MODEL;
                wait = 12;
            }
            case MOVE_MODEL -> {
                var pos = position(index);
                DevelopmentMohistClient.server(mc, player -> {
                    player.connection.teleport(pos.getX() + 1.97, pos.getY() + .02, pos.getZ() - 1.95, 31, 21);
                });
                stage = Stage.RECORD_MODEL;
                wait = 7;
            }
            case RECORD_MODEL -> {
                String id = IDS.get(index);
                var pos = position(index);
                if (mc.screen != null || !mc.level.getBlockState(pos).is(block(id)) || !mc.levelRenderer.isSectionCompiled(pos)
                        || mc.player.distanceToSqr(pos.getCenter()) > 20) return null;
                verifyBaked(mc, id);
                checked.add(id);
                index++;
                if (index == IDS.size()) {
                    stage = Stage.MOVE_MENU;
                    index = 0;
                } else stage = Stage.MOVE_MODEL;
                return "workshop-model-" + id + ".png";
            }
            case MOVE_MENU -> {
                mc.options.fov().set(oldFov);
                mc.options.hideGui = false;
                if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
                var view = menus.get(index);
                MagicClientConfig.setGuiStyle(view.style());
                var pos = position(view.id());
                DevelopmentMohistClient.server(mc, player -> player.connection.teleport(
                        pos.getX() + .5, pos.getY() + .05, pos.getZ() - 1.55, 0, 13));
                stage = Stage.OPEN_MENU;
                wait = 6;
            }
            case OPEN_MENU -> {
                var view = menus.get(index);
                var pos = position(view.id());
                if (!(mc.level.getBlockEntity(pos) instanceof TileEntityMekanism)) return null;
                DevelopmentMohistClient.server(mc, player -> ((TileEntityMekanism) player.serverLevel().getBlockEntity(pos)).openGui(player));
                stage = Stage.RECORD_MENU;
                wait = 7;
            }
            case RECORD_MENU -> {
                if (!(mc.screen instanceof AbstractContainerScreen<?> screen) || !(screen.getMenu() instanceof MekanismTileContainer<?> menu)) return null;
                var view = menus.get(index);
                if (!position(view.id()).equals(menu.getTileEntity().getBlockPos())) return null;
                boolean nativeMek = view.id().startsWith("mekanism:");
                boolean custom = !nativeMek && !view.id().equals(LEGACY);
                var name = block(view.id()).getName().getString();
                require(screen.getTitle().getString().equals(name), "GUI title mismatch for " + view.id() + ": " + screen.getTitle().getString());
                if (custom) require(Component.translatable("jei.mekanism_magic." + view.id()).getString().equals(name), "JEI title mismatch: " + view.id());
                boolean workshop = MagicGuiTextures.resolve(INPUT).getPath().startsWith("textures/gui/workshop/");
                require(workshop == (custom && view.style() != GuiStyle.AE), "Unexpected art routing for " + view);
                var gui = (GuiMekanism<?>) screen;
                if (nativeMek) {
                    nativeScreens.put(view.id(), WorkshopMekReference.capture(gui));
                } else if (custom) {
                    nativeScreens.get(view.id().endsWith("_factory") ? MEK_FACTORY : MEK_SINGLE).verify(gui);
                } else {
                    var redstone = findTab(gui, GuiRedstoneControlTab.class);
                    require(redstone.getRelativeY() == com.example.mekanismmagic.container.MachineSidebarLayout.redstoneY(gui.getYSize()),
                            "Legacy redstone layout changed");
                    require(WorkshopSidebars.networkPort(gui, 0, 0) == null, "Legacy ME dock was rerouted");
                }
                opened.add(view.name());
                stage = Stage.PROBE_MENU;
                wait = 3;
                return "workshop-ui-" + view.name() + ".png";
            }
            case PROBE_MENU -> {
                var view = menus.get(index);
                if (view.id().equals(LEGACY) || view.id().startsWith("mekanism:")) {
                    nextMenu();
                } else {
                    var gui = (GuiMekanism<?>) mc.screen;
                    baseProperties = propertyCount(gui.getMenu());
                    openTracked(gui, GuiSideConfigurationTab.class, GuiSideConfiguration.class, Stage.SIDE_OPEN);
                }
            }
            case SIDE_OPEN, TRANSPORT_OPEN, UPGRADE_OPEN, PICKER_UPGRADE_OPEN -> {
                var gui = (GuiMekanism<?>) mc.screen;
                if (serverProperties == null) {
                    var server = mc.getSingleplayerServer();
                    var playerId = mc.player.getUUID();
                    int menuId = gui.getMenu().containerId;
                    serverProperties = server.submit(() -> {
                        var menu = server.getPlayerList().getPlayer(playerId).containerMenu;
                        require(menu.containerId == menuId, "The server switched menus before the tab was synchronized");
                        return propertyCount(menu);
                    });
                    wait = 2;
                    return null;
                }
                if (!serverProperties.isDone()) return null;
                int remote = serverProperties.join();
                serverProperties = null;
                int local = propertyCount(gui.getMenu());
                require(local > baseProperties && local == remote,
                        menus.get(index).name() + " " + stage + " properties: client=" + local + ", server=" + remote);
                syncedWindows++;
                for (var window : List.copyOf(gui.getWindows())) window.close();
                require(propertyCount(gui.getMenu()) == baseProperties, "Closing a tab left stale trackers");
                nextControl(gui, menus.get(index));
            }
            case DONE -> {
                if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
                MagicClientConfig.setGuiStyle(oldStyle);
                mc.options.hideGui = oldHud;
                report.put("workshopModels", List.copyOf(checked));
                report.put("workshopScreens", List.copyOf(opened));
                report.put("nativeSidebarReferences", nativeScreens.toString());
                report.put("workshopDockClicksWithJei", List.copyOf(checkedDocks));
                report.put("synchronizedWorkshopWindows", syncedWindows);
            }
        }
        return null;
    }

    boolean complete(Map<String, Object> report) { return report.containsKey("workshopScreens"); }

    private static GuiElement findTab(GuiMekanism<?> gui, Class<?> type) {
        return gui.children().stream().filter(type::isInstance).map(GuiElement.class::cast).findFirst().orElseThrow();
    }

    private static void clickTab(GuiMekanism<?> gui, Class<?> type) {
        var tab=findTab(gui,type);
        DevelopmentMigrationClient.click(gui, tab.getX()+tab.getWidth()/2, tab.getY()+tab.getHeight()/2);
    }

    private static int propertyCount(AbstractContainerMenu menu) {
        try {
            var field = MekanismContainer.class.getDeclaredField("trackedData");
            field.setAccessible(true);
            return ((List<?>) field.get(menu)).size();
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot compare Mekanism menu trackers", failure);
        }
    }

    private void openTracked(GuiMekanism<?> gui, Class<?> type, Class<?> expected, Stage next) {
        clickTab(gui, type);
        require(gui.getWindows().stream().anyMatch(expected::isInstance), "Click did not open " + expected.getSimpleName());
        // A native Mek tab requests its initial values from the server. Keep its trackers alive for that reply.
        stage = next;
        wait = 4;
    }

    private void nextControl(GuiMekanism<?> gui, View view) {
        if (stage == Stage.SIDE_OPEN) {
            openTracked(gui, GuiTransporterConfigTab.class, GuiTransporterConfig.class, Stage.TRANSPORT_OPEN);
            return;
        }
        if (stage == Stage.TRANSPORT_OPEN) {
            var gear = UniversalPanelLayout.settings(gui.getXSize());
            DevelopmentMigrationClient.click(gui, gui.getGuiLeft() + gear.x() + gear.width() / 2, gui.getGuiTop() + gear.y() + gear.height() / 2);
            gui.getWindows().stream().filter(GuiMachineSettingsWindow.class::isInstance).findFirst().orElseThrow(
                    () -> new IllegalStateException("Upper-right settings gear failed")).close();
            openTracked(gui, GuiUpgradeWindowTab.class, GuiUpgradeWindow.class, Stage.UPGRADE_OPEN);
            return;
        }
        if (stage == Stage.UPGRADE_OPEN) {
            clickTab(gui, GuiRedstoneControlTab.class);
            boolean resource = view.id().equals("universal_magic_resource");
            if (resource || view.id().endsWith("_factory")) {
                var button = resource ? UniversalPanelLayout.RESOURCE.selector() : UniversalPanelLayout.FACTORY.workerSummary();
                DevelopmentMigrationClient.click(gui, gui.getGuiLeft() + button.x() + button.width() / 2, gui.getGuiTop() + button.y() + button.height() / 2);
                String name = resource ? "UniversalResourceExchangeWindow" : "UniversalFactoryWorkersWindow";
                require(gui.getWindows().stream().anyMatch(w -> w.getClass().getSimpleName().equals(name)), "Missing " + name);
                if (resource) {
                    openTracked(gui, GuiUpgradeWindowTab.class, GuiUpgradeWindow.class, Stage.PICKER_UPGRADE_OPEN);
                    return;
                }
                for (var window : List.copyOf(gui.getWindows())) window.close();
            }
        }
        checkedDocks.add(view.name());
        nextMenu();
    }

    private void nextMenu() {
        index++;
        stage = index == menus.size() ? Stage.DONE : Stage.MOVE_MENU;
        wait = 4;
    }

    private static void setUp(ServerPlayer player) {
        var level = player.serverLevel();
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        var entries = new ArrayList<>(IDS);
        entries.addAll(List.of(LEGACY, MEK_SINGLE, MEK_FACTORY));
        for (int i = 0; i < entries.size(); i++) {
            var pos = position(i);
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) level.setBlock(pos.offset(x,-1,z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = 0; y < 5; y++) level.setBlock(pos.offset(x,y,3), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(pos.offset(-1,1,-1), Blocks.LIGHT.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(pos.offset(1,1,-1), Blocks.LIGHT.defaultBlockState(), Block.UPDATE_CLIENTS);
            var state = block(entries.get(i)).defaultBlockState();
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            else if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, Direction.NORTH);
            level.setBlockAndUpdate(pos, state);
        }
        for (int i = 0; i < SINGLES.size(); i++) player.getInventory().setItem(i, new ItemStack(block(SINGLES.get(i))));
        for (int i = 0; i < 2; i++) {
            var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, i == 0 ? "ritual_substrate" : "environment_upgrade");
            player.getInventory().setItem(6 + i, new ItemStack(BuiltInRegistries.ITEM.get(id)));
        }
    }

    private static void verifyBaked(Minecraft mc, String id) {
        var tile = block(id);
        var state = tile.defaultBlockState();
        if (!id.equals("mohist_base")) require(!state.canOcclude(), "Open case hides the adjacent block face: " + id);
        var rest = sprites(mc, mc.getBlockRenderer().getBlockModel(state), state, id);
        sprites(mc, mc.getItemRenderer().getModel(new ItemStack(tile), mc.level, mc.player, 0), null, "item " + id);
        if (tile.getStateDefinition().getProperty("active") instanceof BooleanProperty active) {
            var working = state.setValue(active, true);
            var lit = sprites(mc, mc.getBlockRenderer().getBlockModel(working), working, "active " + id);
            require(!rest.equals(lit), "Working state has no distinct baked material: " + id);
        }
    }

    private static Set<ResourceLocation> sprites(Minecraft mc, BakedModel model, BlockState state, String id) {
        require(model != mc.getModelManager().getMissingModel(), "Missing model: " + id);
        Set<ResourceLocation> found = new HashSet<>();
        for (int i = -1; i < Direction.values().length; i++) {
            var side = i < 0 ? null : Direction.values()[i];
            var random = RandomSource.create(42);
            for (var quad : model.getQuads(state, side, random)) found.add(quad.getSprite().contents().name());
        }
        require(!found.isEmpty() && !found.contains(ResourceLocation.withDefaultNamespace("missingno")), "Invalid baked faces: " + id);
        return found;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
