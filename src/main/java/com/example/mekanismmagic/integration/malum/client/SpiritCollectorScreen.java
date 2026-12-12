package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SpiritCollectorBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritCollectorContainer;
import com.example.mekanismmagic.integration.malum.MalumWorldWorkLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class SpiritCollectorScreen extends NativeMagicMachineScreen<SpiritCollectorBlockEntity, SpiritCollectorContainer> {
    public SpiritCollectorScreen(SpiritCollectorContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SpiritCollectorBlockEntity.HEIGHT);
        imageWidth = SpiritCollectorBlockEntity.WIDTH; inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(GuiMachineSummary.fullText(this, MalumWorldWorkLayout.COLLECTOR_SUMMARY_X,
                MalumWorldWorkLayout.COLLECTOR_SUMMARY_Y, MalumWorldWorkLayout.COLLECTOR_SUMMARY_WIDTH, 12,
                () -> MagicGuiTheme.accentRitual(),
                () -> getTileEntity().getWorkStatusText().copy().append(" · ").append(getTileEntity().getWorkValue()),
                () -> List.of(getTileEntity().getWorkStatusText(), getTileEntity().getWorkValue())));
    }
}
