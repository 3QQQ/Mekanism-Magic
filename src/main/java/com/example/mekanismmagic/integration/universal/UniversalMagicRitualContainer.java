package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class UniversalMagicRitualContainer extends MekanismTileContainer<UniversalMagicRitualBlockEntity> {
    public UniversalMagicRitualContainer(int id, Inventory inventory, UniversalMagicRitualBlockEntity tile) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_CONTAINER, id, inventory, tile);
    }

    @Override
    protected int getInventoryXOffset() {
        return MachinePanelLayout.inventoryX(UniversalMachineProfile.RITUAL.panel().width);
    }

    @Override
    protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(UniversalMachineProfile.RITUAL.screenHeight());
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (UniversalMagicRecipeControls.isRecipeButton(buttonId)) {
            return UniversalMagicRecipeControls.handle(this, player, buttonId);
        }
        return super.clickMenuButton(player, buttonId);
    }
}
