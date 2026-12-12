package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeScanner;
import com.example.mekanismmagic.integration.naturesaura.OfferingProcessorBlockEntity;
import com.example.mekanismmagic.integration.naturesaura.OfferingRecipeBridge;
import com.example.mekanismmagic.integration.naturesaura.OfferingRecipeBridge.OfferingRecipeView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.CONVERSION;

/** One real trigger pays for all complete groups in the offered stack. Roses are optional retained media. */
final class UniversalNatureOfferingProcesses {
    private static final int ROSES = OfferingProcessorBlockEntity.WITHER_ROSES_FOR_BONUS;

    private UniversalNatureOfferingProcesses() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var offers = NatureAuraRecipeScanner.scanOfferings(level.getRecipeManager());
        for (var offer : offers) {
            if (offer.inputAmount() > 64) continue;
            var one = OfferingRecipeBridge.toMachineRecipe(offer, offer.inputAmount(), 0, 1).orElse(null);
            if (one == null) continue;
            var needs = List.of(new UniversalProcessRecipe.Need(offer.input(), offer.inputAmount()),
                    new UniversalProcessRecipe.Need(offer.startItem(), 1));
            var recipe = new UniversalProcessRecipe(CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    needs, List.of(), List.of(), one.output(), FluidStack.EMPTY, one.duration(), 0);
            out.add(new RecipeHolder<>(offer.id(), recipe.resolvingWith(new Resolver(offer, offers))));
        }
    }

    static ItemStack previewBonus(Level level, ItemStackHandler stock, MachineRecipeResult recipe) {
        return roseCount(stock) >= ROSES && NatureAuraRecipeScanner.findOffering(level.getRecipeManager(), recipe.id()).isPresent()
                ? new ItemStack(Items.BLACK_DYE, 8) : ItemStack.EMPTY;
    }

    private static int roseCount(ItemStackHandler stock) {
        var context = stock.getStackInSlot(CONTEXT_SLOT);
        return context.is(Items.WITHER_ROSE) ? context.getCount() : 0;
    }

    private record Resolver(OfferingRecipeView offer, List<OfferingRecipeView> catalog) implements UniversalProcessRecipe.PaidResolver {
        @Override public boolean hasFixedPrimaryResult() { return true; }
        @Override public boolean supportsFixedPattern() { return true; }
        @Override public boolean acceptsOptionalMedium(ItemStack stack) { return stack.is(Items.WITHER_ROSE); }

        @Override public Optional<Map<Integer, Integer>> reserveMedia(ItemStackHandler stock, IntUnaryOperator occupied,
                Supplier<Optional<Map<Integer, Integer>>> declared) {
            int count = roseCount(stock);
            if (count < ROSES) return declared.get();
            return count - occupied.applyAsInt(CONTEXT_SLOT) < ROSES
                    ? Optional.empty() : Optional.of(Map.of(CONTEXT_SLOT, ROSES));
        }

        @Override public Optional<List<InputUse>> matchItems(ItemStackHandler stock, Supplier<Optional<List<InputUse>>> declared) {
            return plan(stock, catalog).map(Batch::inputs);
        }

        @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> paid, ItemStack declared) {
            int amount = paid.stream().mapToInt(InputUse::count).sum() - 1;
            return declared.copyWithCount(amount / offer.inputAmount() * declared.getCount());
        }

        @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                List<InputUse> paid, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
            return plan(stock, NatureAuraRecipeScanner.scanOfferings(server.getRecipeManager()))
                    .filter(batch -> batch.inputs().equals(paid))
                    .map(batch -> {
                        ItemStack bonus = held.getOrDefault(CONTEXT_SLOT, 0) == ROSES
                                ? new ItemStack(Items.BLACK_DYE, 4 + server.random.nextInt(5)) : ItemStack.EMPTY;
                        return new UniversalPaidOutcome(batch.operation().output(), bonus, batch.operation().duration(), List.of());
                    });
        }

        private Optional<Batch> plan(ItemStackHandler stock, List<OfferingRecipeView> recipes) {
            var context = stock.getStackInSlot(CONTEXT_SLOT);
            if (!context.isEmpty() && !acceptsOptionalMedium(context)) return Optional.empty();
            for (int input = 0; input < 9; input++) {
                var main = stock.getStackInSlot(input);
                if (main.isEmpty() || !offer.input().test(main)) continue;
                for (int trigger = 0; trigger < 9; trigger++) {
                    if (input == trigger) continue;
                    var batch = match(recipes, main, stock.getStackInSlot(trigger), input, trigger);
                    if (batch.isPresent()) return batch;
                }
                // AE merges identical keys. One item in a combined stack can still be the trigger.
                if (main.getCount() > 1) {
                    var combined = match(recipes, main.copyWithCount(main.getCount() - 1), main, input, -1);
                    if (combined.isPresent()) return combined;
                }
            }
            return Optional.empty();
        }

        private Optional<Batch> match(List<OfferingRecipeView> recipes, ItemStack main, ItemStack starter, int input, int trigger) {
            if (starter.isEmpty() || !offer.startItem().test(starter)) return Optional.empty();
            return OfferingRecipeBridge.findInCatalog(recipes, main, starter)
                    .filter(current -> current.id().equals(offer.id()) && current.signature().equals(offer.signature()))
                    .flatMap(current -> OfferingRecipeBridge.toMachineRecipe(current, main.getCount(), input, trigger))
                    .map(operation -> {
                        var offered = operation.inputs().getFirst();
                        var costs = trigger < 0 ? List.of(new InputUse(input, offered.count() + 1))
                                : List.of(offered, new InputUse(trigger, 1));
                        return new Batch(operation, costs);
                    });
        }
    }

    private record Batch(MachineRecipeResult operation, List<InputUse> inputs) { }
}
