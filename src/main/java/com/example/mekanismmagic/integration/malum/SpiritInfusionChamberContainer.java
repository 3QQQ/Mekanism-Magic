package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class SpiritInfusionChamberContainer extends MekanismTileContainer<SpiritInfusionChamberBlockEntity> {
    public SpiritInfusionChamberContainer(int id, Inventory inventory, SpiritInfusionChamberBlockEntity tile) {
        super(MalumRegistries.SPIRIT_INFUSION_CHAMBER_CONTAINER, id, inventory, tile);
    }

    @Override
    protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(MalumMachineLayout.GRID_WIDTH); }

    @Override
    protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SpiritInfusionChamberBlockEntity.SCREEN_HEIGHT); }
}
