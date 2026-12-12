package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SpiritFocusingCrucibleBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritFocusingCrucibleContainer;
import com.example.mekanismmagic.integration.malum.SpiritFocusingLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class SpiritFocusingCrucibleScreen extends NativeMagicMachineScreen<SpiritFocusingCrucibleBlockEntity, SpiritFocusingCrucibleContainer> {
    public SpiritFocusingCrucibleScreen(SpiritFocusingCrucibleContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SpiritFocusingLayout.HEIGHT);
        imageWidth = SpiritFocusingLayout.WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{MalumRecipeViewerTypes.SPIRIT_FOCUSING}; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiProgress(getTileEntity()::getFocusingFraction, ProgressType.BAR, this,
                SpiritFocusingLayout.PROGRESS_X, SpiritFocusingLayout.PROGRESS_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) { setTooltip(TooltipUtils.create(getTileEntity().getFocusingTooltip())); }
        }.recipeViewerCategories(recipeViewerTypes()));
    }
}
