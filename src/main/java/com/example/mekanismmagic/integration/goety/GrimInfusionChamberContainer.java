package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class GrimInfusionChamberContainer extends MekanismTileContainer<GrimInfusionChamberBlockEntity> {
    public GrimInfusionChamberContainer(int id, Inventory inventory, GrimInfusionChamberBlockEntity tile) {
        super(GoetyRegistries.GRIM_INFUSION_CHAMBER_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(GrimInfusionLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(GrimInfusionLayout.HEIGHT); }
}
