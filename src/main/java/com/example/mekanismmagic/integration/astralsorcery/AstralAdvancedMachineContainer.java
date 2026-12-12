package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class AstralAdvancedMachineContainer extends MekanismTileContainer<AstralAdvancedMachineBlockEntity> {
    public static final int START = 70, HARVEST = 71, NEXT_LUMEN = 72, AUTO_HARVEST = 73, STOP = 74, MODE = 75;
    public AstralAdvancedMachineContainer(int id, Inventory inventory, AstralAdvancedMachineBlockEntity tile) {
        super(AstralAdvancedRegistries.menu(tile.kind()), id, inventory, tile);
        if (!inventory.player.level().isClientSide) tile.rememberOperator(inventory.player);
    }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(AstralAdvancedMachineKind.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(getTileEntity().kind().height()); }
    @Override public boolean clickMenuButton(Player player, int id) {
        return stillValid(player) && player.containerMenu == this && id >= START && id <= MODE
                ? getTileEntity().control(player, id) : super.clickMenuButton(player, id);
    }
}
