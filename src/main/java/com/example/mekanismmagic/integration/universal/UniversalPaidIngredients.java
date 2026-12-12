package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.BoundedSlotMatcher;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Assigns the exact paid units to native roles before component-sensitive crafting. */
final class UniversalPaidIngredients {
    private UniversalPaidIngredients() { }

    static Optional<List<ItemStack>> assign(ItemStackHandler stock, List<InputUse> consumed, List<Ingredient> roles) {
        var counts = new int[consumed.size()];
        for (int i = 0; i < consumed.size(); i++) counts[i] = consumed.get(i).count();
        if (Arrays.stream(counts).sum() != roles.size()) return Optional.empty();
        var match = new boolean[roles.size()][consumed.size()];
        for (int role = 0; role < roles.size(); role++) for (int column = 0; column < consumed.size(); column++) {
            match[role][column] = roles.get(role).test(stock.getStackInSlot(consumed.get(column).slot()));
        }
        return BoundedSlotMatcher.assign(match, counts).map(plan -> Arrays.stream(plan.ingredientSlots())
                .mapToObj(column -> stock.getStackInSlot(consumed.get(column).slot()).copyWithCount(1)).toList());
    }
}
