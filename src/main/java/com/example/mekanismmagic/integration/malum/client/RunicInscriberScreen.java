package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.malum.RunicInscriberBlockEntity;
import com.example.mekanismmagic.integration.malum.RunicInscriberContainer;
import com.example.mekanismmagic.integration.malum.MalumMachineLayout;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RunicInscriberScreen extends NativeMagicMachineScreen<RunicInscriberBlockEntity, RunicInscriberContainer> {
    public RunicInscriberScreen(RunicInscriberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RunicInscriberBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected int workProgressX() { return MalumMachineLayout.RUNIC_PROGRESS_X; }
    @Override protected int workProgressY() { return MalumMachineLayout.RUNIC_PROGRESS_Y; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{MalumRecipeViewerTypes.RUNEWORKING};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiMalumProgress(this, getTileEntity(), workProgressX(), workProgressY(),
                null, recipeViewerTypes()));
    }
}
