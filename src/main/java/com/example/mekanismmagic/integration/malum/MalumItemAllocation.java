package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A pinned primary role plus a shared auxiliary pool; all quantity accounting goes through the existing allocator. */
final class MalumItemAllocation {
    private MalumItemAllocation() { }

    static Optional<List<InputUse>> allocate(ItemStackHandler inventory, int primaryCount,
                                              List<MalumInfusionRecipe.Demand> demands) {
        if (inventory.getStackInSlot(0).getCount() < primaryCount) return Optional.empty();
        int[] capacities = new int[15];
        int[] amounts = new int[demands.size()];
        boolean[][] matches = new boolean[demands.size()][15];
        for (int demand = 0; demand < demands.size(); demand++) {
            amounts[demand] = demands.get(demand).count();
            for (int slot = 0; slot < capacities.length; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot + 1);
                capacities[slot] = stack.getCount();
                matches[demand][slot] = demands.get(demand).accepts(stack);
            }
        }
        return MalumInputAllocator.allocate(capacities, amounts, matches).map(allocated -> {
            List<InputUse> uses = new ArrayList<>();
            uses.add(new InputUse(0, primaryCount));
            for (int slot = 0; slot < allocated.length; slot++) if (allocated[slot] > 0) uses.add(new InputUse(slot + 1, allocated[slot]));
            return List.copyOf(uses);
        });
    }
}
