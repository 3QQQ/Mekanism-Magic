package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.astralsorcery.StarlightImmersionVatBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.StarlightImmersionVatContainer;
import com.example.mekanismmagic.integration.astralsorcery.StarlightImmersionLayout;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class StarlightImmersionVatScreen extends NativeMagicMachineScreen<StarlightImmersionVatBlockEntity, StarlightImmersionVatContainer> {
    public StarlightImmersionVatScreen(StarlightImmersionVatContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, StarlightImmersionVatBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{AstralSorceryRecipeViewerTypes.STARLIGHT_IMMERSION}; }
    @Override protected void addMachineGuiElements() {
        var tile = getTileEntity();
        addRenderableWidget(new GuiFluidGauge(tile::getInputTank, () -> List.<IExtendedFluidTank>of(tile.getInputTank()), GaugeType.SMALL, this, 86, 54, 16, 42));
        addRenderableWidget(new GuiProgress(() -> tile.getProgress() / (double) Math.max(1, tile.getProgressRequired()), ProgressType.BAR, this, StarlightImmersionLayout.ARROW_X, StarlightImmersionLayout.ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),
                        Component.translatable("gui.mekanism_magic.starlight_immersion_vat.progress", tile.getProgress(), tile.getProgressRequired()),
                        Component.translatable("tooltip.mekanism_magic.starlight_immersion_vat.source_equivalent")));
            }
        }.recipeViewerCategories(recipeViewerTypes()));
        addRenderableWidget(GuiMachineSummary.fullText(this, 106, 80, 46, 12, MagicGuiTheme::accentSource,
                () -> Component.literal(tile.getGrowthMaximum() > 0 ? tile.getGrowth() + "/" + tile.getGrowthMaximum() : "—"),
                () -> List.of(Component.translatable(tile.getStatusKey()), Component.translatable("gui.mekanism_magic.starlight_immersion_vat.growth", tile.getGrowth(), tile.getGrowthMaximum()))));
    }
}
