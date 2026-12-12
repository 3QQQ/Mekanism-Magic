package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.malum.MalumMachineLayout;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/** Native progress, warnings and recipe area with work ticks converted to the required 0..1 fraction. */
public final class GuiMalumProgress extends GuiProgress {
    private final Supplier<Component> status;

    public GuiMalumProgress(IGuiWrapper gui, NativeMagicMachineBlockEntity tile, int x, int y,
                            Supplier<Component> status, IRecipeViewerRecipeType<?>... recipeTypes) {
        super(() -> MalumMachineLayout.progressFraction(tile.getProgress(), tile.getProgressRequired()),
                ProgressType.BAR, gui, x, y);
        this.status = status;
        warning(WarningType.INPUT_DOESNT_PRODUCE_OUTPUT, tile::hasInputDoesntProduceOutputWarning);
        recipeViewerCategories(recipeTypes);
    }

    @Override public void updateTooltip(int mouseX, int mouseY) {
        super.updateTooltip(mouseX, mouseY);
        if (status != null) setTooltip(TooltipUtils.create(status.get()));
    }
}
