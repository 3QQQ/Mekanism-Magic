package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.pattern.AEProcessingPattern;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class MohistCrafting {
    private MohistCrafting() { }

    static Map<AEKey, Long> declaredInputs(IPatternDetails pattern) {
        Map<AEKey, Long> amounts = new LinkedHashMap<>();
        if (!(pattern instanceof AEProcessingPattern)) return amounts;
        for (var input : pattern.getInputs()) {
            var possible = input.getPossibleInputs();
            if (possible.length != 1 || possible[0].amount() <= 0 || input.getMultiplier() <= 0) return Map.of();
            amounts.merge(possible[0].what(), Math.multiplyExact(possible[0].amount(), input.getMultiplier()), Math::addExact);
        }
        return amounts;
    }

    static boolean acceptsDelivery(IPatternDetails pattern, KeyCounter[] offered) {
        if (offered == null || offered.length != pattern.getInputs().length) return false;
        for (int index = 0; index < offered.length; index++) {
            if (offered[index] == null || offered[index].size() != 1) return false;
            var possible = pattern.getInputs()[index].getPossibleInputs();
            if (possible.length != 1) return false;
            var sent = offered[index].iterator().next();
            if (!possible[0].what().equals(sent.getKey()) || sent.getLongValue() != Math.multiplyExact(
                    possible[0].amount(), pattern.getInputs()[index].getMultiplier())) return false;
        }
        return true;
    }

    /** Only the matching definition is cached. A new delivery must still pass the live recipe's component checks. */
    record Route(IPatternDetails pattern, Optional<UniversalProcessRecipe> declaration) {
        Map<AEKey, Long> recheck(ServerLevel level) {
            var request = read(pattern);
            if (request == null) return Map.of();
            boolean matches = declaration.isPresent() ? request.matches(level, declaration.get()) : request.dynamic(level);
            return matches ? request.expected() : Map.of();
        }
    }

    static Optional<Route> route(ServerLevel level, IPatternDetails pattern) {
        var request = read(pattern);
        if (request == null) return Optional.empty();
        for (var entry : UniversalProcessRecipe.all(level)) {
            if (request.matches(level, entry.value())) return Optional.of(new Route(pattern, Optional.of(entry.value())));
        }
        return request.dynamic(level) ? Optional.of(new Route(pattern, Optional.empty())) : Optional.empty();
    }

    static Map<AEKey, Long> resolve(ServerLevel level, IPatternDetails pattern) {
        return route(level, pattern).map(route -> amounts(route.pattern().getOutputs())).orElse(Map.of());
    }

    @org.jetbrains.annotations.Nullable
    private static Request read(IPatternDetails pattern) {
        var provided = declaredInputs(pattern);
        if (provided.isEmpty()) return null;
        var expected = amounts(pattern.getOutputs());
        if (expected.isEmpty()) return null;
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (var input : provided.entrySet()) {
            if (input.getValue() <= 0 || input.getValue() > Integer.MAX_VALUE) return null;
            if (input.getKey() instanceof AEItemKey item) items.add(item.toStack(input.getValue().intValue()));
            else if (input.getKey() instanceof AEFluidKey fluid) fluids.add(fluid.toStack(input.getValue().intValue()));
            else return null;
        }
        return new Request(items, fluids, expected);
    }

    private record Request(List<ItemStack> items, List<FluidStack> fluids, Map<AEKey, Long> expected) {
        boolean matches(ServerLevel level, UniversalProcessRecipe recipe) {
            // The native result type is stable even when its components are inherited.
            if (!recipe.result().isEmpty() && !containsItem(recipe.result())) return false;
            if (!recipe.fluidResult().isEmpty() && !expected.containsKey(AEFluidKey.of(recipe.fluidResult()))) return false;
            var result = recipe.simulateCraft(level, items, fluids).orElse(null);
            if (result == null) return false;
            Map<AEKey, Long> actual = new LinkedHashMap<>();
            for (var output : result.items()) actual.merge(AEItemKey.of(output), (long) output.getCount(), Math::addExact);
            if (!result.fluid().isEmpty()) actual.merge(AEFluidKey.of(result.fluid()), (long) result.fluid().getAmount(), Math::addExact);
            // Equivalent input/output contracts are interchangeable in a process with no setup requirements.
            return actual.equals(expected);
        }

        private boolean containsItem(ItemStack stack) {
            for (var key : expected.keySet()) if (key instanceof AEItemKey item && stack.is(item.getItem())) return true;
            return false;
        }

        boolean dynamic(ServerLevel level) {
            if (!fluids.isEmpty() || expected.size() != 1) return false;
            var product = expected.entrySet().iterator().next();
            return product.getKey() instanceof AEItemKey item && product.getValue() <= Integer.MAX_VALUE
                    && UniversalRecipeCatalog.matchesDynamicSimulation(level, items, item.toStack(product.getValue().intValue()));
        }
    }

    private static Map<AEKey, Long> amounts(List<GenericStack> stacks) {
        Map<AEKey, Long> amounts = new LinkedHashMap<>();
        for (var stack : stacks) {
            if (stack == null || stack.amount() <= 0) return Map.of();
            amounts.merge(stack.what(), stack.amount(), Math::addExact);
        }
        return amounts;
    }
}
