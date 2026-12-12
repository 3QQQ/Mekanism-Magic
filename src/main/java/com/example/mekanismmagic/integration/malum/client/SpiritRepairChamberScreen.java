package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.malum.MalumMachineLayout;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SpiritRepairChamberBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritRepairChamberContainer;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.client.gui.element.slot.GuiSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class SpiritRepairChamberScreen extends NativeMagicMachineScreen<SpiritRepairChamberBlockEntity, SpiritRepairChamberContainer> {
    public SpiritRepairChamberScreen(SpiritRepairChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SpiritRepairChamberBlockEntity.SCREEN_HEIGHT);
        imageWidth = MalumMachineLayout.GRID_WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected int workProgressX() { return MalumMachineLayout.PROGRESS_X; }
    @Override protected int workProgressY() { return MalumMachineLayout.PROGRESS_Y; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{MalumRecipeViewerTypes.SPIRIT_REPAIR};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiMalumProgress(this, getTileEntity(), workProgressX(), workProgressY(),
                getTileEntity()::getRepairStatusText, recipeViewerTypes()));
    }
    @Override protected void addSlots() {
        super.addSlots();
        // The output's native slot carries the detailed pause reason. No extra
        // information panel or overlapping click target is needed in the work deck.
        for (var child : children()) {
            if (child instanceof GuiSlot slot && isGuiSlotForInventory(slot, getTileEntity().getNativeOutputSlot())) {
                slot.hover(ignored -> getTileEntity().getNativeOutputSlot().isEmpty()
                        ? List.of(getTileEntity().getRepairStatusText()) : List.of());
                slot.active = false;
            }
        }
    }
}
