package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.malum.MalumMachineLayout;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SpiritInfusionChamberBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritInfusionChamberContainer;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The shared title/status header, side panels and upgrade controls remain identical to other native machines. */
public final class SpiritInfusionChamberScreen extends NativeMagicMachineScreen<SpiritInfusionChamberBlockEntity, SpiritInfusionChamberContainer> {
    public SpiritInfusionChamberScreen(SpiritInfusionChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SpiritInfusionChamberBlockEntity.SCREEN_HEIGHT);
        imageWidth = MalumMachineLayout.GRID_WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }

    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected int workProgressX() { return MalumMachineLayout.PROGRESS_X; }
    @Override protected int workProgressY() { return MalumMachineLayout.PROGRESS_Y; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{MalumRecipeViewerTypes.SPIRIT_INFUSION};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiMalumProgress(this, getTileEntity(), workProgressX(), workProgressY(),
                null, recipeViewerTypes()));
    }
}
