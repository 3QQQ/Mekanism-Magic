package com.example.mekanismmagic.integration.universal;

import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Player;

public final class UniversalMagicRecipeControls {
    public static final int CANCEL_BUTTON = UniversalRecipeSelection.BUTTON_BASE - 1;
    public static final int DROPPER_BUTTON = CANCEL_BUTTON - 40;
    private UniversalMagicRecipeControls() { }

    static boolean isRecipeButton(int buttonId) {
        return isDropperButton(buttonId) || buttonId == CANCEL_BUTTON || buttonId >= UniversalRecipeSelection.BUTTON_BASE;
    }

    static boolean isCancelButton(int id) {
        return id <= CANCEL_BUTTON && id > CANCEL_BUTTON - 32;
    }

    static boolean isDropperButton(int id) { return id >= DROPPER_BUTTON && id < DROPPER_BUTTON + 3; }

    static boolean handle(MekanismTileContainer<? extends UniversalMagicMachineBlockEntity> menu,
                          Player player, int buttonId) {
        if (isDropperButton(buttonId)) {
            return !menu.getTileEntity().isMatrix() && UniversalProductionControls.canChangeMode(menu, player)
                    && menu.getTileEntity().fluids().useDropper(buttonId - DROPPER_BUTTON, menu);
        }
        return UniversalProductionControls.canChangeMode(menu, player)
                && menu.getTileEntity().handleRecipeButton(buttonId);
    }
}
