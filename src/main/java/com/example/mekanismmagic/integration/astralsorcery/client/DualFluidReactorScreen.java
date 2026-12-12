package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.astralsorcery.DualFluidReactorBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.DualFluidReactorContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralWorkAreaLayout;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class DualFluidReactorScreen extends NativeMagicMachineScreen<DualFluidReactorBlockEntity, DualFluidReactorContainer> {
    public DualFluidReactorScreen(DualFluidReactorContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, DualFluidReactorBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{AstralSorceryRecipeViewerTypes.DUAL_FLUID_REACTION};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiFluidGauge(() -> getTileEntity().getTankA(),
                () -> List.<IExtendedFluidTank>of(getTileEntity().getTankA(), getTileEntity().getTankB()),
                GaugeType.SMALL, this, AstralWorkAreaLayout.DUAL_GAUGE_A_X, AstralWorkAreaLayout.DUAL_GAUGE_Y, 16, AstralWorkAreaLayout.DUAL_GAUGE_HEIGHT)
                .setLabel(Component.translatable("gui.mekanism_magic.dual_fluid_reactor.tank_a")));
        addRenderableWidget(new GuiFluidGauge(() -> getTileEntity().getTankB(),
                () -> List.<IExtendedFluidTank>of(getTileEntity().getTankA(), getTileEntity().getTankB()),
                GaugeType.SMALL, this, AstralWorkAreaLayout.DUAL_GAUGE_B_X, AstralWorkAreaLayout.DUAL_GAUGE_Y, 16, AstralWorkAreaLayout.DUAL_GAUGE_HEIGHT)
                .setLabel(Component.translatable("gui.mekanism_magic.dual_fluid_reactor.tank_b")));
        addRenderableWidget(AstralSorceryRecipeViewerTypes.recipeButton(this, AstralWorkAreaLayout.DUAL_RECIPE_X, AstralWorkAreaLayout.DUAL_RECIPE_Y, recipeViewerTypes()));
        // The native reaction axis sits to the right of both fluid-container columns.
        var tile = getTileEntity();
        addRenderableWidget(new GuiProgress(() -> tile.getProgress()
                / (double) Math.max(1, tile.getProgressRequired()), ProgressType.BAR, this, AstralWorkAreaLayout.DUAL_ARROW_X, AstralWorkAreaLayout.DUAL_ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),
                        Component.translatable("gui.mekanism_magic.dual_fluid_reactor.progress",
                                tile.getProgress(), tile.getProgressRequired())));
            }
        }.warning(WarningType.NOT_ENOUGH_ENERGY, tile::hasNotEnoughEnergyWarning)
                .recipeViewerCategories(recipeViewerTypes()));
    }
}
