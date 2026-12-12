package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class UnchainedTransmuterContainer extends MekanismTileContainer<UnchainedTransmuterBlockEntity> {
    public static final int WORK_BUTTON_BASE = 60;
    public static final int MODE_BUTTON = WORK_BUTTON_BASE + 1;
    public UnchainedTransmuterContainer(int id, Inventory inventory, UnchainedTransmuterBlockEntity tile) { super(MalumRegistries.UNCHAINED_TRANSMUTER_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(UnchainedTransmuterBlockEntity.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(UnchainedTransmuterBlockEntity.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        if (id >= WORK_BUTTON_BASE && id < WORK_BUTTON_BASE + 4) return getTileEntity().workAction(player, id - WORK_BUTTON_BASE);
        return super.clickMenuButton(player, id);
    }
}
