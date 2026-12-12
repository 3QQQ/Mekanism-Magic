package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class PulverizationActuatorContainer extends MekanismTileContainer<PulverizationActuatorBlockEntity> {
    public static final int TOGGLE = 60, MODE = 61;
    public PulverizationActuatorContainer(int id, Inventory inventory, PulverizationActuatorBlockEntity tile) { super(GoetyRegistries.PULVERIZATION_ACTUATOR_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(PulverizationLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(PulverizationLayout.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        return id == TOGGLE ? getTileEntity().toggle(player) : id == MODE ? getTileEntity().toggleMode(player) : super.clickMenuButton(player, id);
    }
}
