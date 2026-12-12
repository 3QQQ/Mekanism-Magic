package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class CursedInfusionChamberContainer extends MekanismTileContainer<CursedInfusionChamberBlockEntity> {
    public CursedInfusionChamberContainer(int id, Inventory inventory, CursedInfusionChamberBlockEntity tile) {
        super(GoetyRegistries.CURSED_INFUSION_CHAMBER_CONTAINER, id, inventory, tile);
    }

    @Override
    protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(GoetyCompactLayout.CURSED_HEIGHT);
    }
}
