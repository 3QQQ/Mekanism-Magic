package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class NecroticFabricatorContainer extends MekanismTileContainer<NecroticFabricatorBlockEntity> {
    public NecroticFabricatorContainer(int id, Inventory inventory, NecroticFabricatorBlockEntity tile) {
        super(GoetyRegistries.NECROTIC_FABRICATOR_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(NecroticFabricationLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(NecroticFabricationLayout.HEIGHT); }
}
