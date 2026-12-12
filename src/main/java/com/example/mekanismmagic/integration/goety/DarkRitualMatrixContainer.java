package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class DarkRitualMatrixContainer extends MekanismTileContainer<DarkRitualMatrixBlockEntity> {
    public static final int START=60, CANCEL=61, MODE=62, PREVIOUS=63, NEXT=64, LIGHT=65, BIND=66, AUTO=67;
    public DarkRitualMatrixContainer(int id, Inventory inventory, DarkRitualMatrixBlockEntity tile) { super(GoetyRegistries.DARK_RITUAL_MATRIX_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(DarkRitualLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(DarkRitualLayout.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        return id >= START && id <= AUTO ? getTileEntity().configure(player,id) : super.clickMenuButton(player,id);
    }
}
