package com.example.mekanismmagic.integration.universal;

import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class UniversalProductionControls {
    private UniversalProductionControls() { }

    static boolean canChangeMode(MekanismTileContainer<?> menu, Player player) {
        var tile = menu.getTileEntity();
        var level = tile.getLevel();
        return player instanceof ServerPlayer && level != null && !level.isClientSide()
                && player.level() == level && player.containerMenu == menu
                && menu.stillValid(player) && menu.canPlayerAccess(player)
                && player.distanceToSqr(Vec3.atCenterOf(tile.getBlockPos())) <= 64.0
                && level.getBlockEntity(tile.getBlockPos()) == tile;
    }
}
