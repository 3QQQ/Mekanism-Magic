package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class UniversalMagicMatrixContainer extends MekanismTileContainer<UniversalMagicMatrixBlockEntity> {
    public UniversalMagicMatrixContainer(int id, Inventory inventory, UniversalMagicMatrixBlockEntity tile) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_CONTAINER, id, inventory, tile);
    }

    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(UniversalMachineProfile.MATRIX.screenHeight());
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        return UniversalMagicRecipeControls.isRecipeButton(id) ? UniversalMagicRecipeControls.handle(this, player, id)
                : super.clickMenuButton(player, id);
    }
}
