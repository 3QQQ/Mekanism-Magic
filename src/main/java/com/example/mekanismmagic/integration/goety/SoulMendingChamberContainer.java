package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class SoulMendingChamberContainer extends MekanismTileContainer<SoulMendingChamberBlockEntity> {
    public SoulMendingChamberContainer(int id, Inventory inventory, SoulMendingChamberBlockEntity tile) {
        super(GoetyRegistries.SOUL_MENDING_CHAMBER_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SoulMendingChamberBlockEntity.SCREEN_HEIGHT); }
}
