package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class WitchBrewingVatContainer extends MekanismTileContainer<WitchBrewingVatBlockEntity> {
    public static final int STIR = 60, DISCARD = 61;
    public WitchBrewingVatContainer(int id, Inventory inventory, WitchBrewingVatBlockEntity tile) {
        super(GoetyRegistries.WITCH_BREWING_VAT_CONTAINER, id, inventory, tile);
        if (!inventory.player.level().isClientSide) tile.rememberOperator(inventory.player);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(WitchBrewingVatLayout.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(WitchBrewingVatLayout.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        if (id == STIR) return getTileEntity().stir(player);
        if (id == DISCARD) return getTileEntity().discard(player);
        return super.clickMenuButton(player, id);
    }
}
