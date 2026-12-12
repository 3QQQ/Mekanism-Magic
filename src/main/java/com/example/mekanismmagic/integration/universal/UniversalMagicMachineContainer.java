package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class UniversalMagicMachineContainer extends MekanismTileContainer<UniversalMagicMachineBlockEntity> {
    public UniversalMagicMachineContainer(int id, Inventory inventory, UniversalMagicMachineBlockEntity tile) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_CONTAINER, id, inventory, tile);
    }

    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(UniversalMachineProfile.CONVERSION.screenHeight());
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        return UniversalMagicRecipeControls.isRecipeButton(id) ? UniversalMagicRecipeControls.handle(this, player, id)
                : super.clickMenuButton(player, id);
    }
}
