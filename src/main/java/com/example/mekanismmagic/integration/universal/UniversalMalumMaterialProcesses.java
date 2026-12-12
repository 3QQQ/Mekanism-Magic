package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.malum.Malum182Bridge;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe.Demand;
import com.example.mekanismmagic.integration.malum.MalumRecipeCatalog;
import com.example.mekanismmagic.integration.malum.MalumRunicRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/** Projects Malum's ordered primary and pooled auxiliary roles through the universal payment path. */
final class UniversalMalumMaterialProcesses {
    private UniversalMalumMaterialProcesses() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        List<MalumInfusionRecipe> infusions;
        List<MalumRunicRecipe> runes;
        if (level.isClientSide()) {
            infusions = Malum182Bridge.read(level.getRecipeManager(), level.registryAccess()).recipes();
            runes = Malum182Bridge.readRuneworking(level.getRecipeManager(), level.registryAccess()).recipes();
        } else {
            var catalog = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
            infusions = catalog.recipes();
            runes = catalog.runicRecipes();
        }
        for (var recipe : runes) {
            add(out, recipe.id(), UniversalMachineProfile.ASSEMBLY, recipe.primary(), List.of(recipe.secondary()),
                    recipe.output(), MalumRunicRecipe.DURATION, false, recipe::allocate, (levelIn, stack) -> recipe.output());
        }
        for (var recipe : infusions) {
            var auxiliary = new ArrayList<>(recipe.extras());
            auxiliary.addAll(recipe.spirits());
            add(out, recipe.id(), UniversalMachineProfile.RITUAL, recipe.primary(), auxiliary,
                    recipe.displayOutput(), recipe.duration(), recipe.carriesComponents(), recipe::allocate, recipe::resolveOutput);
        }
    }

    private static void add(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id, UniversalMachineProfile profile,
            Demand primary, List<Demand> auxiliary, ItemStack result, int duration, boolean inherits,
            Function<ItemStackHandler, Optional<List<InputUse>>> allocate, MalumInfusionRecipe.OutputResolver output) {
        var demands = new ArrayList<Demand>();
        demands.add(primary);
        demands.addAll(auxiliary);
        var needs = new ArrayList<UniversalProcessRecipe.Need>();
        for (var demand : demands) {
            if (demand.displayIngredient().isEmpty()) return;
            int count = demand.count();
            // Each demand retains its true total; split only the displayed stacks.
            if (count > profile.stockSize() * 64) return;
            for (int left = count; left > 0; left -= 64) {
                needs.add(new UniversalProcessRecipe.Need(demand.displayIngredient(), Math.min(64, left)));
            }
        }
        if (needs.size() > profile.stockSize() || duration <= 0 || duration > NativeProcessProjection.MAX_DURATION) return;
        var projected = new UniversalProcessRecipe(profile, UniversalProcessRecipe.DEFAULT_BRANCH, needs, List.of(), List.of(),
                result, FluidStack.EMPTY, duration, 0);
        out.add(new RecipeHolder<>(id, projected.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean supportsFixedPattern() { return !inherits; }
            @Override public boolean supportsComponentPattern() { return inherits; }
            @Override public boolean hasFixedPrimaryResult() { return !inherits; }

            @Override public Optional<List<InputUse>> matchItems(ItemStackHandler stock, Supplier<Optional<List<InputUse>>> fallback) {
                return plan(stock, profile, primary, allocate).map(Plan::uses);
            }

            @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel level, ItemStackHandler stock,
                    List<InputUse> consumed) {
                return resolvedOutput(level, stock, consumed)
                        .flatMap(actual -> UniversalPaidOutcome.pack(List.of(actual), duration, List.of()));
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel level, ItemStackHandler stock,
                    List<InputUse> paid, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                return componentPatternProducts(level, stock, paid);
            }

            private Optional<ItemStack> resolvedOutput(ServerLevel level, ItemStackHandler stock, List<InputUse> consumed) {
                return plan(stock, profile, primary, allocate).filter(plan -> plan.uses().equals(consumed)).map(plan ->
                        output.resolve(level, stock.getStackInSlot(plan.primary()).copyWithCount(primary.count())))
                        .filter(actual -> !actual.isEmpty() && actual.getCount() <= actual.getMaxStackSize()
                                && (inherits || ItemStack.matches(result, actual)));
            }
        })));
    }

    private static Optional<Plan> plan(ItemStackHandler stock, UniversalMachineProfile profile, Demand primary,
            Function<ItemStackHandler, Optional<List<InputUse>>> allocate) {
        for (int index = 0; index < profile.stockSize(); index++) {
            var candidate = stock.getStackInSlot(index);
            if (candidate.getCount() < primary.count() || !primary.accepts(candidate)) continue;
            var view = new ItemStackHandler(16);
            for (int i = 0; i < profile.stockSize(); i++) view.setStackInSlot(i, stock.getStackInSlot(swap(i, index)));
            var match = allocate.apply(view);
            if (match.isEmpty()) continue;
            int selected = index;
            var used = match.get().stream().map(use -> new InputUse(swap(use.slot(), selected), use.count())).toList();
            return Optional.of(new Plan(selected, used));
        }
        return Optional.empty();
    }

    private static int swap(int slot, int primary) { return slot == 0 ? primary : slot == primary ? 0 : slot; }

    private record Plan(int primary, List<InputUse> uses) { }
}
