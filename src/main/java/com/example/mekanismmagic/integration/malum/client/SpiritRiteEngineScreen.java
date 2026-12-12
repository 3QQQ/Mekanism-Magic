package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.malum.SpiritRiteEngineBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritRiteEngineContainer;
import com.example.mekanismmagic.integration.malum.MalumWorldWorkLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class SpiritRiteEngineScreen extends NativeMagicMachineScreen<SpiritRiteEngineBlockEntity, SpiritRiteEngineContainer> {
    public SpiritRiteEngineScreen(SpiritRiteEngineContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SpiritRiteEngineBlockEntity.HEIGHT);
        imageWidth = SpiritRiteEngineBlockEntity.WIDTH; inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected void addMachineGuiElements() {
        addRenderableWidget(GuiMachineSummary.fullText(this, MalumWorldWorkLayout.RITE_SUMMARY_X,
                MalumWorldWorkLayout.RITE_SUMMARY_Y, MalumWorldWorkLayout.RITE_SUMMARY_WIDTH, 12,
                () -> MagicGuiTheme.accentRitual(), getTileEntity()::getWorkValue,
                () -> List.of(getTileEntity().getWorkStatusText(), getTileEntity().getWorkValue())));
    }
}
