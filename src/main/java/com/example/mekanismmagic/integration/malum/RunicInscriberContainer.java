package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class RunicInscriberContainer extends MekanismTileContainer<RunicInscriberBlockEntity> {
    public RunicInscriberContainer(int id, Inventory inventory, RunicInscriberBlockEntity tile) {
        super(MalumRegistries.RUNIC_INSCRIBER_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(RunicInscriberBlockEntity.SCREEN_HEIGHT); }
}
