package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.goety.NecroticFabricationLayout;
import com.example.mekanismmagic.integration.goety.NecroticFabricatorBlockEntity;
import com.example.mekanismmagic.integration.goety.NecroticFabricatorContainer;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class NecroticFabricatorScreen extends NativeMagicMachineScreen<NecroticFabricatorBlockEntity, NecroticFabricatorContainer> {
    public NecroticFabricatorScreen(NecroticFabricatorContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, NecroticFabricationLayout.HEIGHT); imageWidth = NecroticFabricationLayout.WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showProgress() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.NECROTIC_FABRICATION}; }
    @Override protected void addMachineGuiElements() {
        var tile = getTileEntity();
        addRenderableWidget(new GuiProgress(() -> tile.getProgress() / (double)Math.max(1, tile.getProgressRequired()),
                ProgressType.BAR, this, NecroticFabricationLayout.ARROW_X, NecroticFabricationLayout.ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),
                        Component.translatable("gui.mekanism_magic.necrotic.progress", tile.getProgress(), tile.getProgressRequired()),
                        Component.translatable("gui.mekanism_magic.necrotic.deep_dark")));
            }
        }.recipeViewerCategories(recipeViewerTypes()));
    }
    @Override protected void addSlots() {
        super.addSlots();
        for (var child : children()) if (child instanceof GuiSlot slot && isGuiSlotForInventory(slot, getTileEntity().getSoulSourceSlot()))
            slot.hover(ignored -> List.of(Component.translatable("gui.mekanism_magic.necrotic.soul_source")));
    }
}
