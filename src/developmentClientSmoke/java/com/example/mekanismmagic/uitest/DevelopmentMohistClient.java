package com.example.mekanismmagic.uitest;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.core.definitions.AEItems;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.ae2.mohist.MohistContent;
import com.example.mekanismmagic.integration.ae2.mohist.MohistCoreBlockEntity;
import com.example.mekanismmagic.integration.ae2.mohist.MohistMenu;
import com.example.mekanismmagic.integration.ae2.mohist.MohistStructure;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.client.UniversalMachineScreen;
import com.example.mekanismmagic.integration.universal.client.UniversalResourceScreen;
import com.google.gson.GsonBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = MekanismMagic.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
@SuppressWarnings("removal")
public final class DevelopmentMohistClient {
    static final String FLAG = "mekanism_magic.development_mohist";
    private static final int WINDOW_WIDTH = Integer.getInteger("mekanism_magic.development_mohist_width", 854);
    private static final BlockPos CORE = new BlockPos(38, 91, 26);
    private static final BlockPos RESOURCE = new BlockPos(36, 91, 23);
    private static final BlockPos RITUAL = new BlockPos(36, 91, 22);
    private static final BlockPos EXPANSION = CORE.offset(6, 0, 8);
    private static final BlockPos AUTO_BUILD_TARGET = MohistStructure.worldPos(CORE, Direction.NORTH, MohistStructure.cells().stream()
            .filter(cell -> cell.part() == MohistStructure.Part.ARC).findFirst().orElseThrow());
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static Path root;
    private static long deadline;
    private static final DevelopmentWorkshopGallery GALLERY = Boolean.getBoolean("mekanism_magic.development_workshop_art")
            ? new DevelopmentWorkshopGallery() : null;
    private static int step, hold, slotClicks, settingClicks, projectionClicks;
    private static boolean recordedPlan;
    private static CompoundTag initialSettings;
    private static boolean stopped;
    private static volatile Throwable failure;
    private static String screenshot;

    private DevelopmentMohistClient() { }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        String work = System.getProperty(FLAG);
        if (work == null) return;
        event.enqueueWork(() -> {
            try {
                root = Path.of(work).toRealPath();
                var mc = Minecraft.getInstance();
                require(mc.gameDirectory.toPath().toRealPath().equals(root.resolve("client").toRealPath()), "Unsafe game directory");
                require(Files.isRegularFile(root.resolve("client/saves/mohist-fixture/level.dat")), "Missing isolated fixture");
                GLFW.glfwHideWindow(mc.getWindow().getWindow());
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), WINDOW_WIDTH, 480);
                mc.options.guiScale().set(2);
                mc.options.pauseOnLostFocus = false;
                mc.options.onboardAccessibility = false;
                deadline = System.nanoTime() + (GALLERY == null ? 310_000_000_000L : 430_000_000_000L);
                NeoForge.EVENT_BUS.addListener(DevelopmentMohistClient::tick);
                NeoForge.EVENT_BUS.addListener(DevelopmentMohistClient::screenRendered);
                NeoForge.EVENT_BUS.addListener(DevelopmentMohistClient::hudRendered);
                if (GALLERY != null) NeoForge.EVENT_BUS.addListener(DevelopmentMohistClient::workshopFrameRendered);
            } catch (Throwable rejected) {
                finish(rejected);
            }
        });
    }

    private static void tick(ClientTickEvent.Post event) {
        if (stopped) return;
        var mc = Minecraft.getInstance();
        try {
            if (failure != null) throw new IllegalStateException("Client fixture failed", failure);
            require(System.nanoTime() < deadline, "Client timed out at " + step);
            if (mc.getOverlay() != null || screenshot != null || hold-- > 0) return;
            switch (step) {
                case 0 -> {
                    if (!(mc.screen instanceof TitleScreen)) return;
                    step++;
                    mc.createWorldOpenFlows().openWorld("mohist-fixture", () -> failure = new IllegalStateException("Fixture failed to open"));
                }
                case 1 -> {
                    if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
                    step++;
                    hold = 10;
                    server(mc, DevelopmentMohistClient::place);
                }
                case 2 -> {
                    if (!(mc.level.getBlockEntity(CORE) instanceof MohistCoreBlockEntity)) return;
                    step++;
                    server(mc, player -> {
                        var core = (MohistCoreBlockEntity) player.serverLevel().getBlockEntity(CORE);
                        core.open(player, 0);
                    });
                    hold = 6;
                }
                case 3 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || !(gui.getMenu() instanceof MohistMenu)) return;
                    require(mc.getWindow().getScreenWidth() == WINDOW_WIDTH && mc.getWindow().getScreenHeight() == 480, "Unexpected test viewport");
                    require(active(gui) == 0, "The controller did not open at the overview");
                    mc.gui.getChat().clearMessages(false);
                    REPORT.put("overview", true);
                    screenshot = "mohist-overview.png";
                    step++;
                }
                case 4 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    push(gui, "patterns");
                    step++;
                    hold = 5;
                }
                case 5 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || active(gui) != MohistCoreBlockEntity.PATTERN_SLOTS + 36) return;
                    int lastPattern = MohistCoreBlockEntity.PATTERN_SLOTS - 1;
                    if (slotClicks == 0) {
                        clickSlot(gui, gui.getMenu().slots.size() - 1);
                        slotClicks++;
                        hold = 5;
                        return;
                    }
                    if (slotClicks == 1) {
                        require(!gui.getMenu().getCarried().isEmpty(), "Could not lift the pattern from the hotbar");
                        clickSlot(gui, lastPattern);
                        slotClicks++;
                        hold = 5;
                        return;
                    }
                    require(gui.getMenu().getCarried().isEmpty() && gui.getMenu().getSlot(lastPattern).hasItem(),
                            "The final visible vault slot did not accept the pattern");
                    server(mc, player -> require(player.containerMenu.getSlot(lastPattern).hasItem(), "Pattern did not reach slot 90 on the server"));
                    REPORT.put("lastVaultSlotClicked", true);
                    REPORT.put("patternSlots", active(gui) - 36);
                    screenshot = "mohist-patterns.png";
                    step++;
                }
                case 6 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    push(gui, "overview");
                    step++;
                    hold = 5;
                }
                case 7 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || active(gui) != 0) return;
                    push(gui, "resources");
                    step++;
                    hold = 5;
                }
                case 8 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || active(gui) != 0) return;
                    REPORT.put("resources", true);
                    screenshot = "mohist-resources.png";
                    step++;
                }
                case 9 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    var settings = List.of("interval", "rate", "limit", "toggle");
                    push(gui, settings.get(settingClicks++));
                    if (settingClicks == settings.size()) step++;
                    hold = 5;
                }
                case 10 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || active(gui) != 0) return;
                    server(mc, DevelopmentMohistClient::checkResourceControls);
                    REPORT.put("resourceControls", List.of("interval", "rate", "limit", "toggle"));
                    REPORT.put("resourceSlots", active(gui));
                    screenshot = "mohist-common-magic.png";
                    step++;
                }
                case 11 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    push(gui, "structure");
                    step++;
                    hold = 6;
                }
                case 12 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    require(mc.level.isEmptyBlock(AUTO_BUILD_TARGET), "Build fixture already placed the missing block");
                    if (!recordedPlan) {
                        screenshot = "mohist-structure-plan.png";
                        recordedPlan = true;
                        return;
                    }
                    if (projectionClicks < 2) {
                        push(gui, "projection");
                        projectionClicks++;
                        hold = 4;
                        return;
                    }
                    push(gui, "build");
                    step++;
                    hold = 12;
                }
                case 13 -> {
                    if (!mc.level.getBlockState(AUTO_BUILD_TARGET).is(MohistStructure.blockFor(MohistStructure.Part.ARC))) return;
                    REPORT.put("autoBuild", true);
                    screenshot = "mohist-auto-build.png";
                    step++;
                }
                case 14 -> {
                    if (mc.player == null) return;
                    mc.player.closeContainer();
                    server(mc, player -> {
                        player.serverLevel().setDayTime(6000);
                        player.connection.teleport(26.5, 99, 17.0, -34, 8);
                    });
                    step++;
                    hold = 12;
                }
                case 15 -> {
                    if (mc.screen != null || !coreState(mc, "formed")) return;
                    require(!coreState(mc, "active"), "The offline view was still connected to AE2");
                    REPORT.put("formedOffline", true);
                    mc.gui.getChat().clearMessages(false);
                    screenshot = "mohist-formed.png";
                    step++;
                }
                case 16 -> {
                    server(mc, player -> {
                        var level = player.serverLevel();
                        level.setBlockAndUpdate(CORE.north(), appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
                        level.setDayTime(17000);
                        player.connection.teleport(32.5, 96.5, 14, -16, 0);
                    });
                    step++;
                    hold = 20;
                }
                case 17 -> {
                    if (!coreState(mc, "active")) return;
                    require(coreState(mc, "formed"), "The connected core stopped being formed");
                    REPORT.put("formedOnline", true);
                    mc.gui.getChat().clearMessages(false);
                    screenshot = "mohist-powered.png";
                    step++;
                }
                case 18 -> {
                    server(mc, player -> player.connection.teleport(36.5, 91, 21.5, 0, 0));
                    step++;
                    hold = 8;
                }
                case 19 -> {
                    if (!(mc.level.getBlockEntity(RESOURCE) instanceof UniversalMagicResourceBlockEntity)) return;
                    server(mc, player -> ((UniversalMagicResourceBlockEntity) player.serverLevel().getBlockEntity(RESOURCE)).openGui(player));
                    step++;
                    hold = 8;
                }
                case 20 -> {
                    if (!(mc.screen instanceof UniversalResourceScreen gui)
                            || !(mc.level.getBlockEntity(RESOURCE) instanceof UniversalMagicResourceBlockEntity tile)) return;
                    if (tile.getNativeEnergyContainer().getEnergy() == 0 || tile.getCommonMagicStored() == 0) return;
                    require(gui.getGuiTop() >= 0, "Resource screen clipped in the test viewport");
                    var expectedMagic = UniversalMagicResources.MAGIC_CAPACITY / 3;
                    require(tile.getCommonMagicStored() == expectedMagic, "The resource gauge showed the wrong Common Magic balance");
                    REPORT.put("resourceMeters", true);
                    REPORT.put("displayedMagic", tile.getCommonMagicStored());
                    screenshot = "resource-meters.png";
                    step++;
                }
                case 21 -> {
                    if (!(mc.level.getBlockEntity(RITUAL) instanceof UniversalMagicMachineBlockEntity)) return;
                    mc.player.closeContainer();
                    server(mc, player -> ((UniversalMagicMachineBlockEntity) player.serverLevel().getBlockEntity(RITUAL)).openGui(player));
                    step++;
                    hold = 8;
                }
                case 22 -> {
                    if (!(mc.screen instanceof UniversalMachineScreen<?, ?> gui)
                            || !(mc.level.getBlockEntity(RITUAL) instanceof UniversalMagicMachineBlockEntity tile)) return;
                    require(gui.getGuiTop() >= 0 && gui.getGuiTop() + tile.getProfile().screenHeight() <= gui.height,
                            "Ritual deck clipped in the test viewport");
                    require(visibleRitualInputs(gui, tile) == 16, "The sixteen ritual slots are not all visible and active");
                    REPORT.put("ritualInputSlots", 16);
                    screenshot = "ritual-inputs.png";
                    step++;
                }
                case 23 -> {
                    mc.player.closeContainer();
                    server(mc, player -> player.connection.teleport(44.5, 91, 32.5, 0, 0));
                    step++;
                    hold = 12;
                }
                case 24 -> {
                    if (!mc.level.getBlockState(EXPANSION).is(MohistContent.VAULT_BLOCK.get())) return;
                    server(mc, player -> {
                        var hit = new net.minecraft.world.phys.BlockHitResult(EXPANSION.getCenter(), Direction.NORTH, EXPANSION, false);
                        player.gameMode.useItemOn(player, player.serverLevel(), net.minecraft.world.item.ItemStack.EMPTY,
                                net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                    });
                    step++;
                    hold = 10;
                }
                case 25 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || !(gui.getMenu() instanceof MohistMenu)
                            || active(gui) != MohistCoreBlockEntity.PATTERN_SLOTS + 36) return;
                    require(!gui.getMenu().getSlot(MohistCoreBlockEntity.PATTERN_SLOTS - 1).hasItem(),
                            "Expansion vault showed the primary bank's last slot");
                    REPORT.put("additionalVaultOpened", true);
                    screenshot = "mohist-expansion-vault.png";
                    step++;
                }
                case 26 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui)) return;
                    push(gui, "overview");
                    hold = 8;
                    step++;
                }
                case 27 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || active(gui) != 0) return;
                    screenshot = "mohist-online-overview.png";
                    step++;
                }
                case 28 -> {
                    mc.player.closeContainer();
                    server(mc, player -> player.connection.teleport(38.5, 93, 23.5, 0, 15));
                    hold = 8;
                    step++;
                }
                case 29 -> {
                    if (!(mc.level.getBlockEntity(CORE) instanceof MohistCoreBlockEntity)) return;
                    server(mc, player -> ((MohistCoreBlockEntity) player.serverLevel().getBlockEntity(CORE)).open(player, 0));
                    hold = 6;
                    step++;
                }
                case 30 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> gui) || !(gui.getMenu() instanceof MohistMenu) || active(gui) != 0) return;
                    screenshot = "mohist-core-ready.png";
                    REPORT.put("language", mc.getLanguageManager().getSelected());
                    step++;
                }
                case 31 -> {
                    if (GALLERY == null) finish(null);
                    else {
                        screenshot = GALLERY.tick(mc, REPORT);
                        if (GALLERY.complete(REPORT)) finish(null);
                    }
                }
                default -> throw new IllegalStateException("Unexpected step " + step);
            }
        } catch (Throwable rejected) {
            finish(rejected);
        }
    }

    private static void screenRendered(net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) {
        if (screenshot == null || worldScreenshot()) return;
        if (screenshot.startsWith("workshop-ui-") && event.getScreen() instanceof mekanism.client.gui.GuiMekanism<?>) {
            capture();
        } else if ("ritual-inputs.png".equals(screenshot)) {
            if (event.getScreen() instanceof UniversalMachineScreen<?, ?>) capture();
        } else if ("resource-meters.png".equals(screenshot)) {
            if (event.getScreen() instanceof UniversalResourceScreen) capture();
        } else if (event.getScreen() instanceof AbstractContainerScreen<?> gui && gui.getMenu() instanceof MohistMenu) {
            capture();
        }
    }

    private static void hudRendered(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event) {
        if (worldScreenshot() && Minecraft.getInstance().screen == null) capture();
    }

    private static void workshopFrameRendered(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        if (screenshot != null && screenshot.startsWith("workshop-model-") && Minecraft.getInstance().screen == null) capture();
    }

    private static boolean worldScreenshot() {
        return "mohist-formed.png".equals(screenshot) || "mohist-powered.png".equals(screenshot);
    }

    private static boolean coreState(Minecraft mc, String name) {
        var state = mc.level.getBlockState(CORE);
        return state.getBlock().getStateDefinition().getProperty(name) instanceof BooleanProperty property
                && state.getValue(property);
    }

    private static void capture() {
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, screenshot, mc.getMainRenderTarget(), ignored -> { });
        screenshot = null;
    }

    private static void place(ServerPlayer player) {
        var level = player.serverLevel();
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.connection.teleport(38.5, 93, 23.5, 0, 15);
        for (int x = 24; x <= 52; x++) {
            for (int z = 20; z <= 47; z++) {
                level.setBlock(new BlockPos(x, CORE.getY() - 2, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                        net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }
        level.setBlockAndUpdate(CORE, MohistContent.CORE_BLOCK.get().defaultBlockState());
        for (var cell : MohistStructure.cells()) {
            var pos = MohistStructure.worldPos(CORE, Direction.NORTH, cell);
            var state = pos.equals(AUTO_BUILD_TARGET) ? Blocks.AIR.defaultBlockState()
                    : MohistStructure.blockFor(cell.part()).defaultBlockState();
            level.setBlockAndUpdate(pos, state);
        }
        level.setBlockAndUpdate(CORE.north(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(CORE.offset(-6, 0, 8), Blocks.AIR.defaultBlockState());
        for (var pos : List.of(CORE.offset(-3, 0, 2), EXPANSION)) {
            level.setBlockAndUpdate(pos, MohistContent.VAULT_BLOCK.get().defaultBlockState());
        }

        stockVaultFixture(player);
        level.setBlockAndUpdate(RESOURCE, UniversalProductionRegistries.RESOURCE_BLOCK.get().defaultBlockState());
        var resource = (UniversalMagicResourceBlockEntity) level.getBlockEntity(RESOURCE);
        if (resource.isProductionEnabled()) resource.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_TOGGLE_BUTTON);
        var registries = level.registryAccess();
        var state = resource.saveWithoutMetadata(registries);
        var balances = state.getCompound("universal_magic_bank");
        balances.putInt(UniversalMagicResources.COMMON.toString(), UniversalMagicResources.MAGIC_CAPACITY / 3);
        state.put("universal_magic_bank", balances);
        resource.loadWithComponents(state, registries);
        var energy = resource.getNativeEnergyContainer();
        energy.setEnergy(energy.getMaxEnergy() * 2 / 3);

        var ritual = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_magic_ritual"));
        level.setBlockAndUpdate(RITUAL, ritual.defaultBlockState());
    }

    private static void clickSlot(AbstractContainerScreen<?> gui, int index) {
        var slot = gui.getMenu().getSlot(index);
        int x = gui.getGuiLeft() + slot.x + 8, y = gui.getGuiTop() + slot.y + 8;
        require(slot.isActive() && x >= 0 && x < gui.width && y >= 0 && y < gui.height, "Unreachable slot " + index);
        gui.mouseClicked(x, y, 0);
        gui.mouseReleased(x, y, 0);
    }

    private static ItemStack samplePattern(ServerPlayer player, String id) {
        var recipe = UniversalProcessRecipe.find(player.serverLevel(), ResourceLocation.parse(id)).orElseThrow();
        var inputs = new ArrayList<GenericStack>();
        for (var need : recipe.items()) inputs.add(new GenericStack(AEItemKey.of(need.ingredient().getItems()[0]), need.count()));
        for (var fluid : recipe.fluids()) inputs.add(new GenericStack(AEFluidKey.of(fluid.stock()), fluid.stock().getAmount()));
        return PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(new GenericStack(AEItemKey.of(recipe.result()), recipe.result().getCount())));
    }

    private static void stockVaultFixture(ServerPlayer player) {
        var core = (MohistCoreBlockEntity) player.serverLevel().getBlockEntity(CORE);
        var registries = player.registryAccess();
        var state = core.saveWithoutMetadata(registries);
        var samples = new ListTag();
        for (var id : List.of("ars_nouveau:imbuement_amethyst", "ars_nouveau:thread_spellpower",
                "malum:spirit_infusion/waveform_runewood_totem_base", "goety:cauldron/mushroom_stew")) {
            var slot = new CompoundTag();
            slot.putInt("slot", samples.size());
            slot.put("item", samplePattern(player, id).save(registries));
            samples.add(slot);
        }
        state.put("patterns", samples);
        // The expansion fixture also covers a fluid result and an undecodable legacy pattern.
        var fluid = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.WATER_BUCKET), 1)),
                List.of(new GenericStack(AEFluidKey.of(Fluids.WATER), 1000)));
        var extras = new ListTag();
        for (var pattern : List.of(fluid, new ItemStack(AEItems.PROCESSING_PATTERN.asItem()))) {
            var slot = new CompoundTag();
            slot.putInt("slot", extras.size());
            slot.put("item", pattern.save(registries));
            extras.add(slot);
        }
        var extraVaults = new CompoundTag();
        extraVaults.put("3", extras);
        state.put("extra_vaults", extraVaults);
        core.loadWithComponents(state, registries);
        initialSettings = state.getCompound("resources").copy();
        player.getInventory().setItem(8, samplePattern(player, "malum:spirit_infusion/arcane_charcoal"));
    }

    private static void checkResourceControls(ServerPlayer player) {
        var core = (MohistCoreBlockEntity) player.serverLevel().getBlockEntity(CORE);
        var settings = core.saveWithoutMetadata(player.registryAccess()).getCompound("resources");
        require(settings.getInt("rate") == (initialSettings.getInt("rate") + 1) % 4
                        && settings.getInt("interval") == (initialSettings.getInt("interval") + 1) % 4
                        && settings.getInt("limit") == (initialSettings.getInt("limit") + 1) % 6
                        && settings.getBoolean("enabled") != initialSettings.getBoolean("enabled"),
                "Resource controls did not reach the server with the selected values");
    }

    private static long visibleRitualInputs(AbstractContainerScreen<?> gui, UniversalMagicMachineBlockEntity tile) {
        return gui.getMenu().slots.stream().filter(net.minecraft.world.inventory.Slot::isActive)
                .filter(mekanism.common.inventory.container.slot.InventoryContainerSlot.class::isInstance)
                .map(mekanism.common.inventory.container.slot.InventoryContainerSlot.class::cast)
                .filter(slot -> java.util.stream.IntStream.range(0, tile.getProfile().inputCount()).anyMatch(index -> tile.getLogicalSlot(index) == slot.getInventorySlot()))
                .count();
    }

    private static long active(AbstractContainerScreen<?> gui) {
        return gui.getMenu().slots.stream().filter(net.minecraft.world.inventory.Slot::isActive).count();
    }

    private static void push(AbstractContainerScreen<?> gui, String name) {
        var widget = gui.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(candidate ->
                candidate.getMessage().getContents() instanceof TranslatableContents text
                        && (text.getKey().equals(name) || text.getKey().equals("gui.mekanism_magic.mohist." + name))).findFirst().orElseThrow();
        int x = widget.getX() + widget.getWidth() / 2;
        int y = widget.getY() + widget.getHeight() / 2;
        require(x >= 0 && x < gui.width && y >= 0 && y < gui.height, "Offscreen " + name);
        require(gui.mouseClicked(x, y, 0), "No click for " + name);
        gui.mouseReleased(x, y, 0);
    }

    static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        var playerId = mc.player.getUUID();
        server.execute(() -> {
            try {
                action.accept(server.getPlayerList().getPlayer(playerId));
            } catch (Throwable error) {
                failure = error;
            }
        });
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalStateException(reason);
    }

    private static void finish(Throwable rejected) {
        stopped = true;
        if (rejected != null) MekanismMagic.LOGGER.error("Mohist client fixture failed", rejected);
        REPORT.put("status", rejected == null ? "PASS" : "FAIL");
        REPORT.put("window", List.of(WINDOW_WIDTH, 480));
        if (rejected != null) REPORT.put("failure", rejected.toString());
        try {
            if (root != null) Files.writeString(root.resolve("mohist-client.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
        } catch (Exception error) {
            MekanismMagic.LOGGER.error("Cannot record Mohist client fixture", error);
        }
        Minecraft.getInstance().stop();
    }
}
