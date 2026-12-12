package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.gui.GuiMachineReadout;
import com.example.mekanismmagic.client.gui.GuiMachineInstrument;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondensationMath;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondenserBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondenserContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralWorkAreaLayout;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One shared machine header; locked catalyst and real fluid contents remain visible. */
public final class StarlightCondenserScreen
        extends NativeMagicMachineScreen<StarlightCondenserBlockEntity, StarlightCondenserContainer> {
    public StarlightCondenserScreen(StarlightCondenserContainer container, Inventory inventory, Component title) {
        super(container, inventory, title, StarlightCondenserBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{AstralSorceryRecipeViewerTypes.STARLIGHT_CONDENSATION};
    }

    @Override protected void addMachineGuiElements() {
        addRenderableWidget(AstralSorceryRecipeViewerTypes.recipeButton(this, AstralWorkAreaLayout.RECIPE_BUTTON_X, AstralWorkAreaLayout.RECIPE_BUTTON_Y, recipeViewerTypes()));
        addRenderableWidget(new GuiFluidGauge(() -> getTileEntity().getOutputTank(),
                () -> List.<IExtendedFluidTank>of(getTileEntity().getOutputTank()),
                GaugeType.SMALL, this, 138, 21, 16, 58));
        addRenderableWidget(GuiMachineInstrument.line(this, new MachinePanelLayout.Box(30, 63, 75, 16),
                () -> Component.translatable("gui.mekanism_magic.starlight_condenser.fluid"),
                () -> Component.literal(GuiMachineReadout.compact(getTileEntity().getOutputTank().getFluidAmount())),
                () -> 0xFF99C9F4, this::details));
    }

    private List<Component> details() {
        var tile = getTileEntity();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(tile.getStatusKey()));
        lines.add(Component.translatable("gui.mekanism_magic.starlight_condenser.stored",
                tile.getOutputTank().getFluidAmount(), tile.getOutputTank().getCapacity()));
        tile.getDisplayedRecipe().ifPresent(entry -> {
            ItemStack catalyst = tile.getWorkingCatalyst().isEmpty()
                    ? tile.getCatalystFeed().getStack() : tile.getWorkingCatalyst().getStack();
            double mean = StarlightCondensationMath.meanYield(StarlightCondenserBlockEntity.crystalTierCount(catalyst),
                    entry.recipe().getProductionMultiplier());
            lines.add(Component.translatable("gui.mekanism_magic.starlight_condenser.mean",
                    String.format(Locale.ROOT, "%.3f", mean)));
        });
        return lines;
    }

    @Override protected void addSlots() {
        super.addSlots();
        for (var child : children()) {
            if (!(child instanceof GuiSlot slot)) continue;
            if (isGuiSlotForInventory(slot, getTileEntity().getCatalystFeed())) {
                slot.hover(ignored -> List.of(Component.translatable("tooltip.mekanism_magic.starlight_condenser.feed")));
                slot.active = false;
            } else if (isGuiSlotForInventory(slot, getTileEntity().getWorkingCatalyst())) {
                slot.hover(ignored -> List.of(Component.translatable("tooltip.mekanism_magic.starlight_condenser.locked")));
                slot.active = false;
            }
        }
    }
}
