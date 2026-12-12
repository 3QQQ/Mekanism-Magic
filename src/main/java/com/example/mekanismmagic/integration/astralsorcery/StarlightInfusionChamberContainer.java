package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class StarlightInfusionChamberContainer extends MekanismTileContainer<StarlightInfusionChamberBlockEntity> {
    public StarlightInfusionChamberContainer(int id, Inventory inventory, StarlightInfusionChamberBlockEntity tile) {
        super(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_CONTAINER, id, inventory, tile);
    }

    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(StarlightInfusionChamberBlockEntity.SCREEN_HEIGHT);
    }
}
