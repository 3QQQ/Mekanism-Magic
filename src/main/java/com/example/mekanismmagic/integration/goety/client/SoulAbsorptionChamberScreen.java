package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.goety.SoulAbsorptionChamberBlockEntity;
import com.example.mekanismmagic.integration.goety.SoulAbsorptionChamberContainer;
import com.example.mekanismmagic.integration.goety.GoetyCompactLayout;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.client.gui.element.GuiElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;

/** Binding and nominal rate are synchronized by the server, never guessed from the local player. */
public final class SoulAbsorptionChamberScreen extends NativeMagicMachineScreen<SoulAbsorptionChamberBlockEntity, SoulAbsorptionChamberContainer> {
    public SoulAbsorptionChamberScreen(SoulAbsorptionChamberContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SoulAbsorptionChamberBlockEntity.SCREEN_HEIGHT);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() {
        return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.SOUL_ABSORPTION};
    }
    @Override protected void addMachineGuiElements() {
        // This process awards the real owner rather than filling an item output slot.
        // Keep its actual work progress in the readout, not in an orphan item arrow.
        addRenderableWidget(GoetyRecipeViewerTypes.recipeButton(this, GoetyCompactLayout.ABSORPTION_RECIPE_X,
                GoetyCompactLayout.ABSORPTION_RECIPE_Y, recipeViewerTypes()));
        var source = GoetyCompactLayout.SOURCE;
        addRenderableWidget(GuiMachineSummary.fullText(this, source.x(), source.y(), source.width(), source.height(), MagicGuiTheme::accentSource,
                () -> Component.translatable("gui.mekanism_magic.soul_absorption.status."
                        + getTileEntity().getBindingStatus().name().toLowerCase(Locale.ROOT), getTileEntity().getBoundOwnerName()),
                () -> List.of(Component.translatable("gui.mekanism_magic.soul_absorption.binding"),
                        Component.translatable("gui.mekanism_magic.soul_absorption.owner", getTileEntity().getBoundOwnerName()))));
        var rate = GoetyCompactLayout.ABSORPTION_RATE;
        addRenderableWidget(GuiMachineSummary.fullText(this, rate.x(), rate.y(), rate.width(), rate.height(), MagicGuiTheme::accentSource,
                () -> Component.translatable("gui.mekanism_magic.soul_absorption.mode." + getTileEntity().getTransferMode(), getTileEntity().getNominalSouls()),
                () -> List.of(Component.translatable("gui.mekanism_magic.soul_absorption.rate"),
                        Component.translatable("gui.mekanism_magic.soul_absorption.native_settlement"))));
        var progress = GoetyCompactLayout.ABSORPTION_PROGRESS;
        addRenderableWidget(new GuiElement(this, progress.x(), progress.y(), progress.width(), progress.height()) {
            { active = false; }
            @Override public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                double ratio = getTileEntity().getProgress() / (double) Math.max(1, getTileEntity().getProgressRequired());
                int filled = Double.isFinite(ratio) ? (int) (width * Math.clamp(ratio, 0, 1)) : 0;
                graphics.fill(relativeX, relativeY, relativeX + width, relativeY + height, MagicGuiTheme.readoutTrack());
                if (filled > 0) graphics.fill(relativeX, relativeY, relativeX + filled, relativeY + height, MagicGuiTheme.accentSource());
            }
            @Override public boolean mouseClicked(double x, double y, int button) { return false; }
            @Override public boolean isMouseOver(double x, double y) { return false; }
        });
    }
}
