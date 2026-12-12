package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class UniversalMagicAssemblyContainer extends MekanismTileContainer<UniversalMagicAssemblyBlockEntity> {
    public UniversalMagicAssemblyContainer(int id, Inventory inventory, UniversalMagicAssemblyBlockEntity tile) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_CONTAINER, id, inventory, tile);
    }

    @Override
    protected int getInventoryXOffset() {
        return MachinePanelLayout.inventoryX(UniversalPanelLayout.A2.width);
    }

    @Override
    protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(UniversalMachineProfile.ASSEMBLY.screenHeight());
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (UniversalMagicRecipeControls.isRecipeButton(buttonId)) {
            return UniversalMagicRecipeControls.handle(this, player, buttonId);
        }
        return super.clickMenuButton(player, buttonId);
    }
}
