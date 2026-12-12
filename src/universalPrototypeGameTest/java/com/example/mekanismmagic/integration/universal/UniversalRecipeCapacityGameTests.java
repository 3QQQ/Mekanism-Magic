package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UniversalRecipeCapacityGameTests {
    private UniversalRecipeCapacityGameTests() { }

    private record Sample(int slots, String id) { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void installedRecipeIngredientsFitTheirMachine(GameTestHelper helper) {
        var catalog = UniversalProcessRecipe.all(helper.getLevel());
        var largest = new EnumMap<UniversalMachineProfile, Sample>(UniversalMachineProfile.class);
        var totals = new EnumMap<UniversalMachineProfile, Integer>(UniversalMachineProfile.class);
        int missingExamples = 0;
        var failures = new ArrayList<String>();
        for (var entry : catalog) {
            var recipe = entry.value();
            int slots = exampleStacks(recipe.items());
            int media = exampleStacks(recipe.media());
            if (slots < 0 || media < 0) {
                missingExamples++;
                continue;
            }
            var profile = recipe.profile();
            totals.merge(profile, 1, Integer::sum);
            var sample = new Sample(slots, entry.id().toString());
            largest.merge(profile, sample, (first, second) -> first.slots() < second.slots() ? second : first);
            if (slots > profile.stockSize() || media > UniversalMediaRef.DEDICATED.length || recipe.fluids().size() > 2) {
                failures.add(entry.id() + " (" + profile + ": " + slots + " item, " + media + " media, "
                        + recipe.fluids().size() + " fluid)");
            }
        }
        MekanismMagic.LOGGER.info("Universal recipe capacity: totals={}, maximum={}, empty ingredients={}, excess={}",
                totals, largest, missingExamples, failures);
        helper.assertTrue(!totals.isEmpty() && failures.isEmpty(), "Recipes exceed machine capacity: " + failures);
        helper.succeed();
    }

    private static int exampleStacks(List<UniversalProcessRecipe.Need> needs) {
        List<ItemStack> stacks = new ArrayList<>();
        for (var need : needs) {
            var first = java.util.Arrays.stream(need.ingredient().getItems())
                    .max(Comparator.comparingInt(ItemStack::getMaxStackSize)).orElse(ItemStack.EMPTY);
            if (first.isEmpty()) return -1;
            int left = need.count();
            for (var existing : stacks) {
                if (left == 0) break;
                if (!ItemStack.isSameItemSameComponents(existing, first)) continue;
                int merged = Math.min(left, existing.getMaxStackSize() - existing.getCount());
                existing.grow(merged);
                left -= merged;
            }
            while (left > 0) {
                int count = Math.min(left, first.getMaxStackSize());
                stacks.add(first.copyWithCount(count));
                left -= count;
            }
        }
        return stacks.size();
    }
}
