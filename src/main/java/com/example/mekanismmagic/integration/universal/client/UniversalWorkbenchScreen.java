package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachineFrameLayout;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

/** Common controls inside the early machines' existing frame. */
abstract class UniversalWorkbenchScreen<T extends NativeMagicMachineBlockEntity, C extends MekanismTileContainer<T>>
        extends NativeMagicMachineScreen<T, C> {

    private static final net.minecraft.resources.ResourceLocation SETTINGS = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
            "mekanism_magic", "gui_style/icons/settings/mekanism.png");
    private final WorkshopSidebars sidebars = new WorkshopSidebars();

    @Override protected void init() {
        super.init();
        if (workbench() != null) sidebars.arrange(this);
    }

    UniversalWorkbenchScreen(C menu, Inventory inventory, Component title, int height) {
        super(menu, inventory, title, height);
    }

    protected abstract @Nullable UniversalPanelLayout workbench();
    protected UniversalMachineProfile workbenchProfile() { return UniversalMachineProfile.CONVERSION; }

    @Override
    public final boolean hasInlineMachineSettings() { return workbench() != null; }

    @Override
    protected final void positionMachineFrame() {
        if (workbench() != null) topPos = MachineFrameLayout.workbenchTop(height, imageHeight);
    }

    @Override
    protected final void addWorkGuiElements() {
        var panel = workbench();
        if (panel == null) {
            super.addWorkGuiElements();
            return;
        }
        T tile = getTileEntity();
        addPowerReadout(panel.power(workbenchProfile()));
        addRenderableWidget(new GuiEnergyTab(this, tile.getNativeEnergyContainer(), tile::getLastProcessingEnergyUsed));
        trackWarning(WarningType.NOT_ENOUGH_ENERGY, tile::hasNotEnoughEnergyWarning);
        trackWarning(WarningType.NOT_ENOUGH_ENERGY_REDUCED_RATE, tile::hasReducedEnergyWarning);
        trackWarning(WarningType.INPUT_DOESNT_PRODUCE_OUTPUT, tile::hasInputDoesntProduceOutputWarning);
        addRenderableWidget(UniversalPanelControls.icon(this, panel.settings(), () -> SETTINGS,
                () -> Component.translatable("gui.mekanism_magic.settings.title"), () -> GuiMachineSettingsWindow.open(this, tile)));
    }

    protected void addPowerReadout(Box box) {
        T tile = getTileEntity();
        addRenderableWidget(new UniversalPanelControls.EnergyGauge(this, box,
                tile.getNativeEnergyContainer(), tile::getLastProcessingEnergyUsed));
    }

    protected WorkshopGuiSkin.Process workshopProcess() {
        return switch (workbenchProfile()) {
            case ASSEMBLY -> WorkshopGuiSkin.Process.ASSEMBLY;
            case RITUAL -> WorkshopGuiSkin.Process.RITUAL;
            default -> WorkshopGuiSkin.Process.CONVERSION;
        };
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        var panel = workbench();
        if (panel != null) {
            WorkshopGuiSkin.frame(graphics, leftPos, topPos, imageWidth, imageHeight, inventoryLabelY,
                    panel, workshopProcess(), getTileEntity().getActive());
        }
    }

    protected final void drawWorkbenchTitle(GuiGraphics graphics, Component title) {
        drawScrollingString(graphics, title, MagicGuiTheme.MACHINE_TITLE_X, MagicGuiTheme.MACHINE_TITLE_Y,
                TextAlignment.LEFT, WorkshopGuiSkin.titleColor(), workbenchTitleWidth(), 0, false);
    }

    protected final int workbenchTitleWidth() {
        var panel = workbench();
        return panel == null ? imageWidth - 20 : panel.settings().x() - MagicGuiTheme.MACHINE_TITLE_X - 21;
    }
}
