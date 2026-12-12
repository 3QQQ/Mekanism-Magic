package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.container.RetainedSlotAccess;
import com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalFactoryContainer;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared item deck with paged controls for the actual workers. */
public final class UniversalFactoryScreen extends UniversalWorkbenchScreen<UniversalFactoryBlockEntity, UniversalFactoryContainer> {
    private static final UniversalPanelLayout PANEL = UniversalPanelLayout.FACTORY;
    private static final String GUI = "gui.mekanism_magic.universal.";

    private MekanismButton workers;

    public UniversalFactoryScreen(UniversalFactoryContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PANEL.height);
        imageWidth = PANEL.width;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }

    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected UniversalPanelLayout workbench() { return PANEL; }
    @Override protected UniversalMachineProfile workbenchProfile() { return getTileEntity().factoryProfile(); }
    @Override protected boolean showProgress() { return false; }
    @Override protected boolean showUpArrow() { return false; }


    @Override protected void prepareMachineGuiElements() {
        for (var slot : menu.slots) if (slot instanceof InventoryContainerSlot mekanism
                && menu.laneSlot(mekanism.getInventorySlot()) != null && slot instanceof RetainedSlotAccess access) {
            access.mekanismMagic$positionRetainedSlot(-10_000, -10_000, false);
        }
    }

    @Override protected void addMachineGuiElements() {
        var tile = getTileEntity();
        addRenderableWidget(UniversalPanelControls.recipeIcon(this, PANEL.selector(),
                () -> UniversalPanelControls.recipeHint(tile.factorySelection(), tile.rejectedOrder()),
                tile.factorySelection()::locked,
                () -> UniversalRecipePicker.toggle(this, PANEL.selector(), tile.factorySelection(), this::clickMenuButton)));
        addRenderableWidget(new UniversalPanelControls.Gauge(this, PANEL.magic(workbenchProfile()),
                () -> tile.getResource(UniversalMagicResources.COMMON), UniversalMagicResources.MAGIC_CAPACITY,
                0xFF996AD5, 0xFF7F7A8C, () -> Component.translatable(GUI + "magic_detail",
                        tile.getResource(UniversalMagicResources.COMMON), UniversalMagicResources.MAGIC_CAPACITY)));
        for (int i = 0; i < 3; i++) {
            final int tank = i;
            addRenderableWidget(UniversalPanelControls.fluid(this, PANEL.liquid(tank), tank, tile.fluids(), this::clickMenuButton));
        }
        var summary = PANEL.workerSummary();
        workers = addRenderableWidget(new MekanismButton(this, summary.x(), summary.y(), summary.width(),
                summary.height(), Component.empty(),
                (button, x, y) -> { UniversalFactoryWorkersWindow.toggle(this, this::clickMenuButton); return true; }, null));
        workers.setTooltip(Tooltip.create(Component.translatable(GUI + "factory.workers")));
        updateWorkerSummary();
        addRenderableWidget(new GuiProgress(this::workerProgress,
                ProgressType.TALL_RIGHT, this, PANEL.arrow().x(), PANEL.arrow().y()));
        trackWarning(WarningType.NO_SPACE_IN_OUTPUT, tile::hasPendingOutput);
        trackWarning(WarningType.NO_MATCHING_RECIPE, () -> !tile.rejectedOrder().isEmpty()
                || tile.getWorkStatus() == com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE);
    }

    @Override protected void addSlots() {
        super.addSlots();
        UniversalPanelControls.preserveVisibleBounds(children(), menu.slots);
    }

    @Override public void containerTick() {
        super.containerTick();
        updateWorkerSummary();
    }

    private void updateWorkerSummary() {
        if (workers == null) return;
        var tile = getTileEntity();
        int running = 0;
        for (int lane = 0; lane < tile.laneCount(); lane++) {
            if (tile.getLaneStatus(lane) == UniversalMagicMachineBlockEntity.WorkStatus.RUNNING) running++;
        }
        workers.setMessage(Component.translatable(GUI + "factory.running_workers", running, tile.laneCount()));
    }

    private double workerProgress() {
        var tile = getTileEntity();
        double progress = 0;
        int active = 0;
        for (int lane = 0; lane < tile.laneCount(); lane++) {
            if (tile.hasPaidTask(lane)) {
                progress += tile.getLaneProgress(lane);
                active++;
            }
        }
        return active == 0 ? 0 : progress / active;
    }

    @Override public void drawMachineHeader(GuiGraphics graphics, Component title, MagicGuiTheme.MachineStatus status, int width) {
        drawWorkbenchTitle(graphics, title);
    }

    @Override protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        super.drawForegroundText(graphics, mouseX, mouseY);
        UniversalPanelControls.drawReservations(graphics, menu.slots);
        if (getTileEntity().hasPendingOutput()) graphics.fill(206, 47, 210, 51, 0xFFFFFF59);
    }

}
