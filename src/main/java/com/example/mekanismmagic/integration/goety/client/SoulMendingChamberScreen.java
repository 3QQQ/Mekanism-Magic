package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.goety.SoulMendingChamberBlockEntity;
import com.example.mekanismmagic.integration.goety.SoulMendingChamberContainer;
import com.example.mekanismmagic.integration.goety.GoetyCompactLayout;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.client.gui.element.slot.GuiSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;

/** Real source/status and native step price; all details stay in readout hover text. */
public final class SoulMendingChamberScreen extends NativeMagicMachineScreen<SoulMendingChamberBlockEntity, SoulMendingChamberContainer> {
    public SoulMendingChamberScreen(SoulMendingChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SoulMendingChamberBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.SOUL_MENDING};
    }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(GoetyRecipeViewerTypes.recipeButton(this, GoetyCompactLayout.MENDING_RECIPE_X,
                GoetyCompactLayout.MENDING_RECIPE_Y, recipeViewerTypes()));
        var source = GoetyCompactLayout.SOURCE;
        addRenderableWidget(GuiMachineSummary.fullText(this, source.x(), source.y(), source.width(), source.height(), MagicGuiTheme::accentSource,
                () -> Component.translatable("gui.mekanism_magic.soul_mending.status."
                        + getTileEntity().getMendingStatus().name().toLowerCase(Locale.ROOT)),
                () -> List.of(Component.translatable("gui.mekanism_magic.soul_mending.source_details"))));
        var step = GoetyCompactLayout.MENDING_STEP;
        addRenderableWidget(GuiMachineSummary.fullText(this, step.x(), step.y(), step.width(), step.height(), MagicGuiTheme::accentSource,
                () -> Component.translatable("gui.mekanism_magic.soul_mending.mode." + getTileEntity().getTargetMode(),
                        getTileEntity().getNominalFee(), getTileEntity().getInterval()),
                () -> List.of(Component.translatable("gui.mekanism_magic.soul_mending.step_details"))));
    }
    @Override protected void addSlots() {
        super.addSlots();
        for (var child : children()) {
            if (!(child instanceof GuiSlot slot)) continue;
            if (isGuiSlotForInventory(slot, getTileEntity().getTargetSlot())) {
                slot.hover(ignored -> List.of(Component.translatable("gui.mekanism_magic.soul_mending.target"),
                        Component.translatable("jei.mekanism_magic.soul_mending.original_components")));
            } else if (isGuiSlotForInventory(slot, getTileEntity().getSourceSlot())) {
                slot.hover(ignored -> List.of(Component.translatable("gui.mekanism_magic.soul_mending.source"),
                        Component.translatable("gui.mekanism_magic.soul_mending.source_details")));
            }
        }
    }
}
