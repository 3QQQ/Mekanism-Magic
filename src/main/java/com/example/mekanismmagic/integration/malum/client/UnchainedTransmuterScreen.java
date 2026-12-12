package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.UnchainedTransmuterBlockEntity;
import com.example.mekanismmagic.integration.malum.UnchainedTransmuterContainer;
import com.example.mekanismmagic.integration.malum.MalumWorldWorkLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class UnchainedTransmuterScreen extends NativeMagicMachineScreen<UnchainedTransmuterBlockEntity, UnchainedTransmuterContainer> {
    public UnchainedTransmuterScreen(UnchainedTransmuterContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, UnchainedTransmuterBlockEntity.HEIGHT);
        imageWidth = UnchainedTransmuterBlockEntity.WIDTH; inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{MalumRemainingRecipeViewerTypes.TRANSMUTATION}; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(new GuiProgress(() -> getTileEntity().getProgress() / 100D, ProgressType.BAR, this,
                MalumWorldWorkLayout.TRANSMUTER_PROGRESS_X, MalumWorldWorkLayout.TRANSMUTER_PROGRESS_Y) {
            @Override public void updateTooltip(int x, int y) { setTooltip(TooltipUtils.create(getTileEntity().getWorkStatusText(), getTileEntity().getModeText())); }
        }.recipeViewerCategories(recipeViewerTypes()));
        addRenderableWidget(GuiMachineSummary.fullText(this, MalumWorldWorkLayout.TRANSMUTER_SUMMARY_X,
                MalumWorldWorkLayout.TRANSMUTER_SUMMARY_Y, MalumWorldWorkLayout.TRANSMUTER_SUMMARY_WIDTH, 12,
                () -> MagicGuiTheme.accentRitual(),
                () -> Component.translatable("gui.mekanism_magic.unchained.mode_progress", getTileEntity().getModeText(), getTileEntity().getProgress()),
                () -> List.of(getTileEntity().getWorkStatusText(), getTileEntity().getModeText(),
                        Component.translatable("gui.mekanism_magic.unchained.internal_limits"))));
    }
}
