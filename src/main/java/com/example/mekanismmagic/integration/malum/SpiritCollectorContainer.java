package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class SpiritCollectorContainer extends MekanismTileContainer<SpiritCollectorBlockEntity> {
    public static final int WORK_BUTTON_BASE = 60;
    public SpiritCollectorContainer(int id, Inventory inventory, SpiritCollectorBlockEntity tile) { super(MalumRegistries.SPIRIT_COLLECTOR_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(SpiritCollectorBlockEntity.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SpiritCollectorBlockEntity.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        if (id >= WORK_BUTTON_BASE && id < WORK_BUTTON_BASE + 4) return getTileEntity().workAction(player, id - WORK_BUTTON_BASE);
        return super.clickMenuButton(player, id);
    }
}
