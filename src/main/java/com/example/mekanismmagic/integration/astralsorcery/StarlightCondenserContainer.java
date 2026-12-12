package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class StarlightCondenserContainer extends MekanismTileContainer<StarlightCondenserBlockEntity> {
    public StarlightCondenserContainer(int id, Inventory inventory, StarlightCondenserBlockEntity tile) {
        super(AstralSorceryRegistries.STARLIGHT_CONDENSER_CONTAINER, id, inventory, tile);
    }

    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(StarlightCondenserBlockEntity.SCREEN_HEIGHT);
    }
}
