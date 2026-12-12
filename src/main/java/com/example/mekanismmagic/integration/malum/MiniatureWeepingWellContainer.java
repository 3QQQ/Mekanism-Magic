package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class MiniatureWeepingWellContainer extends MekanismTileContainer<MiniatureWeepingWellBlockEntity> {
    public static final int WORK_BUTTON_BASE = 60;
    public MiniatureWeepingWellContainer(int id, Inventory inventory, MiniatureWeepingWellBlockEntity tile) { super(MalumRegistries.MINIATURE_WEEPING_WELL_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(MiniatureWeepingWellBlockEntity.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(MiniatureWeepingWellBlockEntity.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        if (id >= WORK_BUTTON_BASE && id < WORK_BUTTON_BASE + 4) return getTileEntity().workAction(player, id - WORK_BUTTON_BASE);
        return super.clickMenuButton(player, id);
    }
}
