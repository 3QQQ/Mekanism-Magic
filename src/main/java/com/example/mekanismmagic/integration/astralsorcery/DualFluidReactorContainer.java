package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class DualFluidReactorContainer extends MekanismTileContainer<DualFluidReactorBlockEntity> {
    public DualFluidReactorContainer(int id, Inventory inventory, DualFluidReactorBlockEntity tile) {
        super(AstralSorceryRegistries.DUAL_FLUID_REACTOR_CONTAINER, id, inventory, tile);
    }
    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(DualFluidReactorBlockEntity.SCREEN_HEIGHT);
    }
}
