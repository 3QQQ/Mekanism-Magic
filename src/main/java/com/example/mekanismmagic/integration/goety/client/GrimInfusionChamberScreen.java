package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.goety.GrimInfusionChamberBlockEntity;
import com.example.mekanismmagic.integration.goety.GrimInfusionChamberContainer;
import com.example.mekanismmagic.integration.goety.GrimInfusionLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Compact 2x2 work cells with the unchanged native BAR sprite and actual per-lane progress. */
public final class GrimInfusionChamberScreen extends NativeMagicMachineScreen<GrimInfusionChamberBlockEntity, GrimInfusionChamberContainer> {
    public GrimInfusionChamberScreen(GrimInfusionChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, GrimInfusionLayout.HEIGHT);
        imageWidth = GrimInfusionLayout.WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.GRIM_INFUSION};
    }
    @Override protected void addMachineGuiElements() {
        for (int lane = 0; lane < GrimInfusionLayout.LANES; lane++) {
            final int index = lane;
            addRenderableWidget(new GuiProgress(() -> getTileEntity().getLaneProgress(index), ProgressType.BAR,
                    this, GrimInfusionLayout.arrowX(lane), GrimInfusionLayout.arrowY(lane)) {
                @Override public void updateTooltip(int mouseX, int mouseY) {
                    setTooltip(TooltipUtils.create(Component.translatable("gui.mekanism_magic.grim_infusion.lane",
                            index + 1, getTileEntity().getLaneTicks(index), getTileEntity().getLaneRequired(index)),
                            Component.translatable("jei.mekanism_magic.grim_infusion.parallel", GrimInfusionLayout.LANES),
                            Component.translatable("gui.mekanism_magic.grim_parallel_design")));
                }
            }.warning(WarningType.INPUT_DOESNT_PRODUCE_OUTPUT, () -> getTileEntity().hasLaneInvalidInput(index))
                    .recipeViewerCategories(recipeViewerTypes()));
        }
    }
}
