package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.astralsorcery.StarlightInfusionChamberBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.StarlightInfusionChamberContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralWorkAreaLayout;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class StarlightInfusionChamberScreen extends NativeMagicMachineScreen<
        StarlightInfusionChamberBlockEntity, StarlightInfusionChamberContainer> {
    public StarlightInfusionChamberScreen(StarlightInfusionChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, StarlightInfusionChamberBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{AstralSorceryRecipeViewerTypes.STARLIGHT_INFUSION};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(AstralSorceryRecipeViewerTypes.recipeButton(this, AstralWorkAreaLayout.RECIPE_BUTTON_X, AstralWorkAreaLayout.RECIPE_BUTTON_Y, recipeViewerTypes()));
        addRenderableWidget(new GuiFluidGauge(() -> getTileEntity().getInputTank(),
                () -> List.<IExtendedFluidTank>of(getTileEntity().getInputTank()),
                GaugeType.SMALL, this, AstralWorkAreaLayout.INFUSION_GAUGE_X, 21, 16, 58));
        // The retained working material and output share one horizontal native processing axis.
        var tile = getTileEntity();
        addRenderableWidget(new GuiProgress(() -> tile.getProgress()
                / (double) Math.max(1, tile.getProgressRequired()), ProgressType.BAR, this, AstralWorkAreaLayout.INFUSION_ARROW_X, AstralWorkAreaLayout.INFUSION_ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),
                        Component.translatable("gui.mekanism_magic.starlight_infusion_chamber.progress",
                                tile.getProgress(), tile.getProgressRequired())));
            }
        }.warning(WarningType.NOT_ENOUGH_ENERGY, tile::hasNotEnoughEnergyWarning)
                .recipeViewerCategories(recipeViewerTypes()));
    }
    @Override protected void addSlots() {
        super.addSlots();
        for (var child : children()) {
            if (child instanceof GuiSlot slot && isGuiSlotForInventory(slot, getTileEntity().getWorkingMaterial())) {
                slot.hover(ignored -> List.of(Component.translatable("tooltip.mekanism_magic.starlight_infusion_chamber.working")));
                slot.active = false;
            }
        }
    }
}
