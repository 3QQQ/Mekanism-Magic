package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class SoulbindingFurnaceContainer extends MekanismTileContainer<SoulbindingFurnaceBlockEntity> {
    public static final int WORK_BUTTON_BASE = 60;
    public SoulbindingFurnaceContainer(int id, Inventory inventory, SoulbindingFurnaceBlockEntity tile) { super(MalumRegistries.SOULBINDING_FURNACE_CONTAINER, id, inventory, tile); }
    @Override protected int getInventoryXOffset() { return MachinePanelLayout.inventoryX(SoulbindingFurnaceBlockEntity.WIDTH); }
    @Override protected int getInventoryYOffset() { return MachinePanelLayout.inventoryY(SoulbindingFurnaceBlockEntity.HEIGHT); }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || player.containerMenu != this) return false;
        if (id >= WORK_BUTTON_BASE && id < WORK_BUTTON_BASE + 4) return getTileEntity().workAction(player, id - WORK_BUTTON_BASE);
        return super.clickMenuButton(player, id);
    }
}
