package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.client.gui.GuiMachineInstrument;
import com.example.mekanismmagic.client.gui.GuiMachineReadout;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.gui.MagicGuiTheme.MachineStatus;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicMatrixBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import mekanism.api.inventory.IInventorySlot;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.slot.SlotOverlay;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

/** Machine-specific work decks over the shared Mekanism controls and themes. */
public final class UniversalMachineScreen<TILE extends UniversalMagicMachineBlockEntity,
        CONTAINER extends MekanismTileContainer<TILE>> extends UniversalWorkbenchScreen<TILE, CONTAINER> {
    private static final String GUI = "gui.mekanism_magic.universal.";
    private final UniversalMachineProfile profile;
    private final List<RetainedMark> retainedMarks = new ArrayList<>();
    private MekanismButton productButton;

    public UniversalMachineScreen(CONTAINER container, Inventory inventory, Component title) {
        super(container, inventory, title, container.getTileEntity().getProfile().screenHeight());
        profile = container.getTileEntity().getProfile();
        if (profile != UniversalMachineProfile.MATRIX) imageWidth = profile.panel().width;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }

    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected @Nullable Component retainedModuleCaption() {
        return null;
    }
    @Override protected int workProgressX() { return profile.progressX(); }
    @Override protected int workProgressY() { return profile.progressY(); }
    @Override protected ProgressType progressType() { return profile == UniversalMachineProfile.MATRIX ? ProgressType.SMALL_RIGHT : ProgressType.TALL_RIGHT; }
    @Override protected boolean usesRetainedModule() { return profile == UniversalMachineProfile.MATRIX; }
    @Override protected @Nullable UniversalPanelLayout workbench() { return profile == UniversalMachineProfile.MATRIX ? null : profile.panel(); }
    @Override protected UniversalMachineProfile workbenchProfile() { return profile; }

    @Override protected int energyBarY() { return 16; }
    @Override protected int energyBarHeight() { return imageHeight - 120; }

    @Override
    protected MachineStatus machineStatus() {
        return switch (getTileEntity().getWorkStatus()) {
            case RUNNING -> MachineStatus.RUNNING;
            case NEEDS_POWER -> MachineStatus.NO_POWER;
            case IDLE -> MachineStatus.IDLE;
            default -> MachineStatus.WAITING;
        };
    }

    @Override
    protected void addMachineGuiElements() {
        UniversalMagicMachineBlockEntity tile = getTileEntity();
        addRenderableWidget(new GuiProgress(
                () -> (double) tile.getProgress() / tile.getProgressRequired(),
                progressType(), this, workProgressX(), workProgressY())
                .warning(WarningType.INPUT_DOESNT_PRODUCE_OUTPUT, tile::hasInputDoesntProduceOutputWarning)
                .recipeViewerCategories(UniversalRecipeViewerTypes.type(profile)));
        if (profile == UniversalMachineProfile.MATRIX) {
            addMatrixWidgets(tile);
            return;
        }
        var panel = profile.panel();
        addRenderableWidget(UniversalPanelControls.recipeIcon(this, panel.selector(),
                () -> UniversalPanelControls.recipeHint(tile.recipeSelection(), tile.rejectedOrder()),
                tile.recipeSelection()::locked,
                () -> UniversalRecipePicker.toggle(this, panel.selector(), tile.recipeSelection(), this::clickMenuButton)));
        addRenderableWidget(new UniversalPanelControls.Gauge(this, panel.magic(profile),
                () -> tile.getResource(UniversalMagicResources.COMMON), tile.getResourceCapacity(UniversalMagicResources.COMMON),
                0xFF996AD5, 0xFF7F7A8C, () -> Component.translatable(GUI + "magic_detail",
                        tile.getResource(UniversalMagicResources.COMMON), tile.getResourceCapacity(UniversalMagicResources.COMMON))));
        for (int i = 0; i < 3; i++) {
            final int tank = i;
            addRenderableWidget(UniversalPanelControls.fluid(this, panel.liquid(tank), tank, tile.fluids(), this::clickMenuButton));
        }
        addRenderableWidget(UniversalPanelControls.cancel(this, panel.cancel(), 0, this::clickMenuButton, tile::hasPaidTask));
        trackWarning(WarningType.NO_MATCHING_RECIPE, () -> tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE
                || !tile.rejectedOrder().isEmpty());
        trackWarning(WarningType.NO_SPACE_IN_OUTPUT, () -> tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.OUTPUT_BLOCKED);
        trackWarning(WarningType.NOT_ENOUGH_ENERGY, () -> tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.NEEDS_MAGIC);
    }

    private void addProductControls(boolean matrix) {
        if (matrix) addRecipeLine(9, 20, 97, 14);
        productButton = addRenderableWidget(new MekanismButton(this, matrix ? 111 : 100, matrix ? 20 : profile.resultY() + 20,
                matrix ? 45 : 27, 14, Component.translatable(GUI + (matrix ? "select_product" : "pick_short")), (element, x, y) -> {
                    if (getTileEntity() instanceof UniversalMagicMatrixBlockEntity core) {
                        UniversalProductWindow.open(this, core::selectionForLane, UniversalMagicMatrixBlockEntity.WORKSTATIONS, 0, true, this::clickMenuButton);
                    } else {
                        UniversalProductWindow.open(this, lane -> getTileEntity().recipeSelection(), 1, 0, true, this::clickMenuButton,
                                ignored -> getTileEntity().hasPaidTask());
                    }
                    return true;
                }, null));
        productButton.setTooltip(Tooltip.create(Component.translatable(GUI + "select_product")));
        updateProductButton();
    }

    private void addMatrixWidgets(UniversalMagicMachineBlockEntity tile) {
        addProductControls(true);
        addRenderableWidget(GuiMachineInstrument.line(this, new MachinePanelLayout.Box(8, 117, 148, 13),
                () -> Component.translatable(GUI + "state"),
                this::workState, this::workStateColor, List::of));
        addRenderableWidget(GuiMachineReadout.line(this, 8, 130, 75, 12,
                () -> Component.translatable(GUI + "rate"),
                () -> Component.translatable(GUI + "rate_value", tile.getSpeedMultiplier(), tile.getBatchSize()),
                MagicGuiTheme::accentSource,
                () -> List.of(Component.translatable(GUI + "rate_detail", tile.getSpeedMultiplier(),
                        UniversalMagicMachineBlockEntity.MATRIX_PARALLEL * UniversalMagicMatrixBlockEntity.WORKSTATIONS))));
        addRenderableWidget(GuiMachineInstrument.line(this, new MachinePanelLayout.Box(85, 130, 71, 12),
                () -> Component.translatable(GUI + "magic"),
                () -> Component.literal(GuiMachineReadout.compact(tile.getResource(UniversalMagicResources.COMMON))),
                MagicGuiTheme::accentRitual, this::magicTooltip));
        var guide = new MekanismButton(this, 115, 101, 42, 13,
                Component.translatable(GUI + "guide.open"), (element, mouseX, mouseY) -> {
                    UniversalMatrixGuideWindow.open(this, tile);
                    return true;
                }, null);
        guide.setTooltip(Tooltip.create(Component.translatable(GUI + "structure_detail")));
        addRenderableWidget(guide);
    }

    private void addRecipeLine(int x, int y, int width, int height) {
        addRenderableWidget(GuiMachineReadout.line(this, x, y, width, height,
                () -> Component.translatable("gui.mekanism_magic.panel.recipe"),
                this::recipePreview, MagicGuiTheme::accentRitual, List::of));
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateProductButton();
    }

    private void updateProductButton() {
        if (productButton == null) return;
        var tile = getTileEntity();
        productButton.visible = profile == UniversalMachineProfile.MATRIX || tile.hasPaidTask()
                || tile.recipeSelection().locked() || !tile.recipeSelection().options().isEmpty();
        boolean needsSelection = tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE;
        productButton.setTooltip(Tooltip.create(Component.translatable(GUI + (needsSelection ? "choose_or_lock" : "select_product"))));
    }

    @Override
    public void drawMachineHeader(GuiGraphics graphics, Component title, MachineStatus status, int width) {
        if (profile != UniversalMachineProfile.MATRIX) {
            drawWorkbenchTitle(graphics, title);
            return;
        }
        Component caption = getTileEntity().missingIngredient().isEmpty() ? workState()
                : Component.translatable(GUI + "missing", getTileEntity().missingIngredient().getHoverName());
        drawMachineHeader(graphics, title, status, caption, width);
    }

    private List<Component> magicTooltip() {
        UniversalMagicMachineBlockEntity tile = getTileEntity();
        var tooltip = new ArrayList<Component>();
        tooltip.add(Component.translatable(GUI + "magic_detail", tile.getResource(UniversalMagicResources.COMMON),
                tile.getResourceCapacity(UniversalMagicResources.COMMON)));
        if (profile == UniversalMachineProfile.ASSEMBLY && ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            tooltip.add(Component.translatable(GUI + "forge_tier", tile.getForgeTier()));
        }
        return tooltip;
    }

    @Override
    protected void addSlots() {
        super.addSlots();
        if (profile != UniversalMachineProfile.MATRIX) UniversalPanelControls.preserveVisibleBounds(children(), menu.slots);
        retainedMarks.clear();
        for (var child : children()) {
            if (!(child instanceof GuiSlot visual)) {
                continue;
            }
            if (profile.hasRitualSlots()) {
                bindRole(visual, NativeMagicMachineBlockEntity.RITUAL_SLOT, SlotOverlay.FORMULA, "ritual_selector");
                bindRole(visual, NativeMagicMachineBlockEntity.ACTIVATION_SLOT, SlotOverlay.POWER, "ritual_activation");
            }
            if (profile != UniversalMachineProfile.MATRIX) {
                var result = getTileEntity().getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
                if (isGuiSlotForInventory(visual, result)) {
                    visual.hover(ignored -> result.isEmpty() ? List.of(recipePreview()) : List.of());
                }
                bindRole(visual, UniversalMagicMachineBlockEntity.CONTEXT_SLOT, SlotOverlay.MODULE, "slot.context");
                bindRole(visual, UniversalMagicMachineBlockEntity.RETURN_SLOT, SlotOverlay.OUTPUT, "slot.return");
                bindRole(visual, UniversalMagicMachineBlockEntity.FUEL_SLOT, SlotOverlay.INPUT,
                        profile == UniversalMachineProfile.RITUAL ? "slot.sacrifice"
                                : profile == UniversalMachineProfile.ASSEMBLY ? "slot.forge_enhancer" : "slot.fuel");
                for (int index = 0; index <= UniversalMagicMachineBlockEntity.FUEL_SLOT; index++) {
                    IInventorySlot slot = getTileEntity().getLogicalSlot(index);
                    if (slot != null && isGuiSlotForInventory(visual, slot)) {
                        retainedMarks.add(new RetainedMark(index, slot, visual));
                        break;
                    }
                }
            }
        }
    }

    private void bindRole(GuiSlot visual, int index, SlotOverlay overlay, String tooltipKey) {
        IInventorySlot slot = getTileEntity().getLogicalSlot(index);
        if (slot != null && isGuiSlotForInventory(visual, slot)) {
            visual.hover(ignored -> slot.isEmpty() ? List.of(Component.translatable(GUI + tooltipKey)) : List.of());
            if (profile != UniversalMachineProfile.MATRIX) {
                visual.with(() -> slot.isEmpty() ? overlay : null);
            }
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        super.drawForegroundText(graphics, mouseX, mouseY);
        if (profile != UniversalMachineProfile.MATRIX) UniversalPanelControls.drawReservations(graphics, menu.slots);
        if (profile != UniversalMachineProfile.MATRIX && getTileEntity().getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT).isEmpty()) {
            var preview = getTileEntity().getRecipePreview();
            if (!preview.isEmpty()) {
                int x = profile.resultX(), y = profile.resultY();
                graphics.renderItem(preview, x, y);
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 160);
                graphics.fill(x, y, x + 16, y + 16, 0x5E32303F);
                graphics.pose().popPose();
            }
        }
        int mask = getTileEntity().getRetainedSlotMask();
        for (var mark : retainedMarks) {
            if (mark.visual().visible && (mask & 1 << mark.index()) != 0) {
                int x = mark.visual().getRelativeX() + 1;
                int y = mark.visual().getRelativeY() + 1;
                int color = MagicGuiTheme.accentRitual();
                graphics.fill(x, y, x + 4, y + 1, color);
                graphics.fill(x, y + 1, x + 1, y + 4, color);
            }
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> original = super.getTooltipFromContainerItem(stack);
        if (getSlotUnderMouse() instanceof InventoryContainerSlot hovered) {
            int mask = getTileEntity().getRetainedSlotMask();
            for (var mark : retainedMarks) {
                if (mark.slot() == hovered.getInventorySlot() && (mask & 1 << mark.index()) != 0) {
                    List<Component> lines = new ArrayList<>(original);
                    lines.add(Component.translatable(GUI + "slot.retained").withStyle(ChatFormatting.GRAY));
                    return lines;
                }
            }
        }
        return original;
    }

    private record RetainedMark(int index, IInventorySlot slot, GuiSlot visual) { }

    private Component recipePreview() {
        int target = getTileEntity().getPreviewForgeTier();
        if (target > 0) return Component.translatable(GUI + "forge_upgrade", target);
        if (getTileEntity().isTradePreview()) return Component.translatable(GUI + "spirit_trade");
        ItemStack result = getTileEntity().getRecipePreview();
        if (result.isEmpty()) {
            if (getTileEntity().getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE)
                return Component.translatable(GUI + "select_product");
            return Component.translatable(GUI + "no_recipe");
        }
        int count = getTileEntity().getRecipeOutputCount();
        return count > 1
                ? Component.translatable(GUI + "recipe_output", result.getHoverName(), count)
                : result.getHoverName();
    }

    private Component workState() {
        return Component.translatable(GUI + "state." + getTileEntity().getWorkStatus().name().toLowerCase(Locale.ROOT));
    }

    private int workStateColor() {
        return switch (getTileEntity().getWorkStatus()) {
            case RUNNING -> 0xFF59D98E;
            case IDLE -> 0xFF8398AA;
            default -> 0xFFE6B85C;
        };
    }
}
