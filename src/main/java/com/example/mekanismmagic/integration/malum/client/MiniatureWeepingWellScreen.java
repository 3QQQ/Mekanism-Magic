package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.MiniatureWeepingWellBlockEntity;
import com.example.mekanismmagic.integration.malum.MiniatureWeepingWellContainer;
import com.example.mekanismmagic.integration.malum.MalumWorldWorkLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class MiniatureWeepingWellScreen extends NativeMagicMachineScreen<MiniatureWeepingWellBlockEntity, MiniatureWeepingWellContainer> {
    public MiniatureWeepingWellScreen(MiniatureWeepingWellContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, MiniatureWeepingWellBlockEntity.HEIGHT);
        imageWidth = MiniatureWeepingWellBlockEntity.WIDTH; inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiProgress(getTileEntity()::getWorkFraction, ProgressType.BAR, this,
                MalumWorldWorkLayout.WELL_PROGRESS_X, MalumWorldWorkLayout.WELL_PROGRESS_Y)
                .recipeViewerCategories(MalumRemainingRecipeViewerTypes.WELL));
        addRenderableWidget(GuiMachineSummary.fullText(this, MalumWorldWorkLayout.WELL_SUMMARY_X,
                MalumWorldWorkLayout.WELL_SUMMARY_Y, MalumWorldWorkLayout.WELL_SUMMARY_WIDTH, 12,
                () -> MagicGuiTheme.accentRitual(),
                () -> getTileEntity().getWorkStatusText().copy().append(" · ").append(getTileEntity().getWorkValue()),
                () -> List.of(getTileEntity().getWorkStatusText(), getTileEntity().getWorkValue())));
    }
}
