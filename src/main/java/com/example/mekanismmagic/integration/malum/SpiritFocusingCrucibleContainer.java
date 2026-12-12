package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class SpiritFocusingCrucibleContainer extends MekanismTileContainer<SpiritFocusingCrucibleBlockEntity> {
    public SpiritFocusingCrucibleContainer(int id, Inventory inventory, SpiritFocusingCrucibleBlockEntity tile) {
        super(MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(SpiritFocusingLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SpiritFocusingLayout.HEIGHT); }
}
