package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.goety.CursedInfusionChamberBlockEntity;
import com.example.mekanismmagic.integration.goety.CursedInfusionChamberContainer;
import com.example.mekanismmagic.integration.goety.GoetyCompactLayout;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CursedInfusionChamberScreen
        extends NativeMagicMachineScreen<CursedInfusionChamberBlockEntity, CursedInfusionChamberContainer> {
    public CursedInfusionChamberScreen(CursedInfusionChamberContainer container, Inventory inventory, Component title) {
        super(container, inventory, title, GoetyCompactLayout.CURSED_HEIGHT);
    }

    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected int workProgressX() { return GoetyCompactLayout.CURSED_ARROW_X; }
    @Override protected int workProgressY() { return GoetyCompactLayout.CURSED_ARROW_Y; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiProgress(
                () -> getTileEntity().getProgress() / (double) Math.max(1, getTileEntity().getProgressRequired()),
                progressType(), this, workProgressX(), workProgressY())
                .warning(WarningType.INPUT_DOESNT_PRODUCE_OUTPUT,
                        getTileEntity()::hasInputDoesntProduceOutputWarning)
                .recipeViewerCategories(recipeViewerTypes()));
    }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.CURSED_INFUSION};
    }
}
