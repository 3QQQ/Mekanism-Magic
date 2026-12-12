package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class SpiritRepairChamberContainer extends MekanismTileContainer<SpiritRepairChamberBlockEntity> {
    public SpiritRepairChamberContainer(int id, Inventory inventory, SpiritRepairChamberBlockEntity tile) {
        super(MalumRegistries.SPIRIT_REPAIR_CHAMBER_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(MalumMachineLayout.GRID_WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SpiritRepairChamberBlockEntity.SCREEN_HEIGHT); }
}
