package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SoulbindingFurnaceBlockEntity;
import com.example.mekanismmagic.integration.malum.SoulbindingFurnaceContainer;
import com.example.mekanismmagic.integration.malum.MalumWorldWorkLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class SoulbindingFurnaceScreen extends NativeMagicMachineScreen<SoulbindingFurnaceBlockEntity, SoulbindingFurnaceContainer> {
    public SoulbindingFurnaceScreen(SoulbindingFurnaceContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SoulbindingFurnaceBlockEntity.HEIGHT);
        imageWidth = SoulbindingFurnaceBlockEntity.WIDTH; inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(GuiMachineSummary.fullText(this, MalumWorldWorkLayout.BINDING_SUMMARY_X,
                MalumWorldWorkLayout.BINDING_SUMMARY_Y, MalumWorldWorkLayout.BINDING_SUMMARY_WIDTH, 12,
                () -> MagicGuiTheme.accentRitual(),
                () -> getTileEntity().getWorkStatusText().copy().append(" · ").append(getTileEntity().getWorkValue()),
                () -> List.of(getTileEntity().getWorkStatusText(), getTileEntity().getWorkValue())));
    }
}
