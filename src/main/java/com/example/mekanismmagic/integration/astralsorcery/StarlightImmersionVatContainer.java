package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class StarlightImmersionVatContainer extends MekanismTileContainer<StarlightImmersionVatBlockEntity> {
    public StarlightImmersionVatContainer(int id, Inventory inventory, StarlightImmersionVatBlockEntity tile) {
        super(AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(StarlightImmersionLayout.HEIGHT); }
}
