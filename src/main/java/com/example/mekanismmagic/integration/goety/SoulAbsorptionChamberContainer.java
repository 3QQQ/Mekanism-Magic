package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class SoulAbsorptionChamberContainer extends MekanismTileContainer<SoulAbsorptionChamberBlockEntity> {
    public SoulAbsorptionChamberContainer(int id, Inventory inventory, SoulAbsorptionChamberBlockEntity tile) {
        super(GoetyRegistries.SOUL_ABSORPTION_CHAMBER_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SoulAbsorptionChamberBlockEntity.SCREEN_HEIGHT); }
}
