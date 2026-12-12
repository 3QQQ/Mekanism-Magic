package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

public final class UniversalMagicResourceContainer extends MekanismTileContainer<UniversalMagicResourceBlockEntity> {
    public static final int SCREEN_HEIGHT = UniversalPanelLayout.RESOURCE.height;

    public UniversalMagicResourceContainer(int id, Inventory inventory, UniversalMagicResourceBlockEntity tile) {
        super(UniversalProductionRegistries.RESOURCE_CONTAINER, id, inventory, tile);
    }

    @Override
    protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(SCREEN_HEIGHT);
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (slotId >= 0 && slotId < slots.size() && !UniversalMediaSlot.permitsMenuClick(slots.get(slotId), getCarried(), type)) return;
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotId) {
        if (slotId >= 0 && slotId < slots.size()
                && !UniversalMediaSlot.permitsMenuClick(slots.get(slotId), getCarried(), ClickType.QUICK_MOVE)) return ItemStack.EMPTY;
        return super.quickMoveStack(player, slotId);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (UniversalMagicResourceBlockEntity.isProductionButton(buttonId)) {
            return UniversalProductionControls.canChangeMode(this, player) && tile.handleProductionButton(buttonId);
        }
        return super.clickMenuButton(player, buttonId);
    }
}
