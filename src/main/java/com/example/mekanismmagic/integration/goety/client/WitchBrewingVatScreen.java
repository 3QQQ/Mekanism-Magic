package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.GuiMachineInstrument;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatBlockEntity;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatContainer;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatLayout;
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

public final class WitchBrewingVatScreen extends NativeMagicMachineScreen<WitchBrewingVatBlockEntity, WitchBrewingVatContainer> {
    public WitchBrewingVatScreen(WitchBrewingVatContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WitchBrewingVatLayout.HEIGHT); imageWidth = WitchBrewingVatLayout.WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.WITCH_BREWING_VAT}; }
    @Override protected void addMachineGuiElements() {
        var tile = getTileEntity();
        addRenderableWidget(new GuiFluidGauge(tile::getWaterTank, () -> List.<IExtendedFluidTank>of(tile.getWaterTank()),
                GaugeType.SMALL, this, 29, 25, 16, 58).setLabel(Component.translatable("gui.mekanism_magic.witch_vat.water_reserve")));
        addRenderableWidget(GuiMachineInstrument.line(this, new MachinePanelLayout.Box(52, 50, 112, 14),
                () -> Component.translatable("gui.mekanism_magic.witch_vat.water"), () -> Component.literal(tile.getWaterLevel() + "/3"),
                MagicGuiTheme::accentSource, () -> List.of(Component.translatable("gui.mekanism_magic.witch_vat.water_details"))));
        addRenderableWidget(new GuiProgress(() -> tile.getProgress() / (double)Math.max(1, tile.getProgressRequired()),
                ProgressType.BAR, this, WitchBrewingVatLayout.ARROW_X, WitchBrewingVatLayout.ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),
                        Component.translatable("gui.mekanism_magic.witch_vat.heat", tile.getHeatTicks(), WitchBrewingVatBlockEntity.HEAT_TICKS),
                        Component.translatable("gui.mekanism_magic.witch_vat.souls", tile.getSoulTime(), tile.getSoulCost()),
                        Component.translatable("gui.mekanism_magic.witch_vat.capacity", tile.getBatchCapacityUsed(), tile.getBatchCapacity()),
                        Component.translatable("gui.mekanism_magic.witch_vat.preparation")));
            }
        }.warning(WarningType.NOT_ENOUGH_ENERGY, tile::hasNotEnoughEnergyWarning).recipeViewerCategories(recipeViewerTypes()));
    }
    @Override protected void addSlots() {
        super.addSlots(); var tile = getTileEntity();
        for (var child : children()) if (child instanceof GuiSlot visual) {
            String key = isGuiSlotForInventory(visual, tile.getFeedSlot()) ? "feed"
                    : isGuiSlotForInventory(visual, tile.getTakeWithSlot()) ? "take_with"
                    : isGuiSlotForInventory(visual, tile.getSoulSourceSlot()) ? "soul_source"
                    : isGuiSlotForInventory(visual, tile.getWaterVesselSlot()) ? "water_details"
                    : isGuiSlotForInventory(visual, tile.getReturnSlot()) ? "returns" : null;
            if (key == null) for (int i = 0; i < 3; i++) if (isGuiSlotForInventory(visual, tile.getPoleSlot(i))) key = "poles";
            if (key != null) { String role = key; visual.hover(ignored -> List.of(Component.translatable("gui.mekanism_magic.witch_vat." + role))); }
        }
    }
}
