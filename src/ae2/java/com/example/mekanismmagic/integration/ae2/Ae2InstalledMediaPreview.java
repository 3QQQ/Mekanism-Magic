package com.example.mekanismmagic.integration.ae2;

import appeng.api.AECapabilities;
import appeng.api.networking.security.IActionHost;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ae2.Ae2UniversalPatternRequest.Preview;
import com.example.mekanismmagic.integration.universal.UniversalOrderHost;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import mekanism.api.security.IBlockSecurityUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A read-only forecast. The client never supplies a machine position, a medium or a promised output. */
final class Ae2InstalledMediaPreview {
    private Ae2InstalledMediaPreview() { }

    static Preview resolve(ServerPlayer player, IPatternTerminalMenuHost terminal,
            ResourceLocation id, UniversalProcessRecipe recipe, List<ItemStack> items, List<FluidStack> fluids) {
        var node = terminal instanceof IActionHost host ? host.getActionableNode() : null;
        var level = player.serverLevel();
        if (node == null || !node.isActive() || node.getGrid() == null || !recipe.patternUsesInstalledMedia()) {
            return Preview.failed("media_machine_missing");
        }
        var grid = node.getGrid();
        Set<NativeMagicMachineBlockEntity> targets = new LinkedHashSet<>();
        // Use AE2's class index, not a world scan. A machine can be wired both directly and through a provider.
        for (var type : grid.getMachineClasses()) {
            if (type != Ae2DirectOutputProvider.class && type != Ae2MachineResourceProvider.class
                    && !PatternProviderLogicHost.class.isAssignableFrom(type)) continue;
            for (var member : grid.getMachineNodes(type)) {
                if (member.getLevel() != level || !member.isActive()) continue;
                if (member.getOwner() instanceof Ae2DirectOutputProvider direct) {
                    add(targets, direct.tile(), id, recipe);
                } else if (member.getOwner() instanceof Ae2MachineResourceProvider resources) {
                    add(targets, resources.tile(), id, recipe);
                } else if (member.getOwner() instanceof PatternProviderLogicHost provider) {
                    var block = provider.getBlockEntity();
                    if (block == null || block.isRemoved() || block.getLevel() != level) continue;
                    for (var side : provider.getTargets()) {
                        var pos = block.getBlockPos().relative(side);
                        if (!level.hasChunkAt(pos)) continue;
                        var neighbor = level.getBlockEntity(pos);
                        if (neighbor instanceof UniversalOrderHost
                                && level.getCapability(AECapabilities.CRAFTING_MACHINE, pos, side.getOpposite()) instanceof Ae2ExternalPatternMachine) {
                            add(targets, neighbor, id, recipe);
                        }
                    }
                }
            }
        }
        List<ItemStack> products = null;
        boolean accessible = false;
        for (var tile : targets) {
            var pos = tile.getBlockPos();
            if (tile.getLevel() != level || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != tile
                    || !IBlockSecurityUtils.INSTANCE.canAccess(player, level, pos, tile)) continue;
            accessible = true;
            if (recipe.requiresEnvironment() && !tile.ignoresMagicEnvironment()) continue;
            var forecast = recipe.exactPatternItems(level, items, fluids, tile).orElse(List.of());
            if (forecast.isEmpty()) continue;
            if (products != null && !sameProducts(products, forecast)) return Preview.failed("media_conflict");
            products = forecast;
        }
        if (products == null) return Preview.failed(accessible ? "media_uncertain" : "media_machine_missing");
        return Preview.exact(products);
    }

    private static void add(Set<NativeMagicMachineBlockEntity> targets, BlockEntity block,
            ResourceLocation id, UniversalProcessRecipe recipe) {
        if (block instanceof NativeMagicMachineBlockEntity tile && !tile.isRemoved() && tile instanceof UniversalOrderHost host
                && host.orderProfile() == recipe.profile() && host.orderSelection().locked()
                && host.orderSelection().accepts(id, recipe.branch())) targets.add(tile);
    }

    private static boolean sameProducts(List<ItemStack> first, List<ItemStack> second) {
        if (first.size() != second.size()) return false;
        for (int i = 0; i < first.size(); i++) if (!ItemStack.matches(first.get(i), second.get(i))) return false;
        return true;
    }
}
