package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme.MachineStatus;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import com.example.mekanismmagic.integration.universal.UniversalMagicCollectorBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicCollectorContainer;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;

public final class UniversalCollectorScreen
        extends UniversalWorkbenchScreen<UniversalMagicCollectorBlockEntity, UniversalMagicCollectorContainer> {
    private static final UniversalPanelLayout PANEL = UniversalPanelLayout.A1;
    private static final String GUI = "gui.mekanism_magic.collector.";

    public UniversalCollectorScreen(UniversalMagicCollectorContainer container, Inventory inventory, Component title) {
        super(container, inventory, title, UniversalMagicCollectorContainer.SCREEN_HEIGHT);
    }

    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected UniversalPanelLayout workbench() { return PANEL; }
    @Override protected WorkshopGuiSkin.Process workshopProcess() { return WorkshopGuiSkin.Process.COLLECTOR; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }


    @Override
    protected void addMachineGuiElements() {
        UniversalMagicCollectorBlockEntity tile = getTileEntity();
        addRenderableWidget(new GuiProgress(() -> (double) tile.getProgress() / Math.max(1, tile.getProgressRequired()),
                ProgressType.TALL_RIGHT, this, PANEL.arrow().x(), PANEL.arrow().y()));
        addRenderableWidget(UniversalPanelControls.cancel(this, PANEL.cancel(), 0, this::clickMenuButton, tile::canCancelHarvest));
        addRenderableWidget(new UniversalPanelControls.Gauge(this, PANEL.magic(UniversalMachineProfile.CONVERSION), tile::getCommonMagicStored,
                com.example.mekanismmagic.integration.universal.UniversalMagicResources.MAGIC_CAPACITY,
                0xFF996AD5, 0xFF7F7A8C, () -> text("magic_balance", tile.getCommonMagicStored())));
        addRenderableWidget(new mekanism.client.gui.element.GuiInnerScreen(this, PANEL.collectorBanner().x(), PANEL.collectorBanner().y(),
                PANEL.collectorBanner().width(), PANEL.collectorBanner().height(), () -> List.of(tile.getWorkStatus() == UniversalMagicCollectorBlockEntity.WorkStatus.RUNNING
                        ? Component.translatable(tile.getMode().caption()) : text("input.auto"))));
    }

    @Override
    public void drawMachineHeader(net.minecraft.client.gui.GuiGraphics graphics, Component title, MachineStatus status, int width) {
        drawWorkbenchTitle(graphics, title);
    }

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
    protected void prepareMachineGuiElements() {
        for (var slot : menu.slots) if (slot instanceof mekanism.common.inventory.container.slot.InventoryContainerSlot inventory
                && slot instanceof com.example.mekanismmagic.container.RetainedSlotAccess access) {
            var tile = getTileEntity();
            var physical = inventory.getInventorySlot();
            if (physical == tile.getLogicalSlot(8)) access.mekanismMagic$positionRetainedSlot(-10_000, -10_000, false);
            for (int i = 4; i < 9; i++) if (physical == tile.getLogicalSlot(
                    com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.OUTPUT_SLOT + i)) {
                access.mekanismMagic$positionRetainedSlot(-10_000, -10_000, false);
            }
        }
    }

    @Override
    protected void addSlots() {
        super.addSlots();
        UniversalPanelControls.preserveVisibleBounds(children(), menu.slots);
        for (var child : children()) {
            if (!(child instanceof GuiSlot visual)) continue;
            for (int index = 0; index < 9; index++) {
                var slot = getTileEntity().getLogicalSlot(index);
                if (slot == null || !isGuiSlotForInventory(visual, slot)) continue;
                visual.hover(ignored -> slot.isEmpty() ? List.of(text("input.auto")) : List.of());
                break;
            }
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(GUI + key, args);
    }
}
