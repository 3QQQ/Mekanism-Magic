package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.malum.MalumWorldRecipeBridge;
import com.sammy.malum.common.recipe.VoidFavorRecipe;
import com.sammy.malum.registry.common.item.MalumItems;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** The well transforms one owned stack one-for-one, regardless of the native result template's count. */
final class UniversalMalumVoidFavor {
    private static final int TICKS = 80;

    private UniversalMalumVoidFavor() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.VOID_FAVOR.get())) {
            var nativeRecipe = holder.value();
            if (nativeRecipe.getClass() != VoidFavorRecipe.class || nativeRecipe.result.isEmpty()) continue;
            var id = holder.id();
            var input = NativeProcessProjection.strictVariants(nativeRecipe.input, stack -> !stack.is(MalumItems.BLIGHTED_GUNK)
                    && MalumWorldRecipeBridge.favor(level, stack).filter(winner -> winner.id().equals(id)).isPresent());
            if (input.isEmpty()) continue;
            var result = nativeRecipe.result.copyWithCount(1);
            var recipe = new UniversalProcessRecipe(UniversalMachineProfile.CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    List.of(new UniversalProcessRecipe.Need(input, 1)), List.of(), List.of(), result, FluidStack.EMPTY, TICKS, 0);
            out.add(new RecipeHolder<>(id, recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean hasFixedPrimaryResult() { return true; }
                @Override public boolean supportsFixedPattern() { return true; }

                @Override public Optional<List<InputUse>> matchItems(ItemStackHandler stock,
                        Supplier<Optional<List<InputUse>>> declared) {
                    for (int slot = 0; slot < 9; slot++) {
                        var stack = stock.getStackInSlot(slot);
                        if (!stack.isEmpty() && stack.getCount() <= stack.getMaxStackSize() && input.test(stack)) {
                            return Optional.of(List.of(new InputUse(slot, stack.getCount())));
                        }
                    }
                    return Optional.empty();
                }

                @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> used, ItemStack declared) {
                    return declared.copyWithCount(used.getFirst().count());
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> consumed, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                    if (consumed.size() != 1) return Optional.empty();
                    var use = consumed.getFirst();
                    var stack = stock.getStackInSlot(use.slot());
                    if (stack.getCount() != use.count() || !input.test(stack)) return Optional.empty();
                    return MalumWorldRecipeBridge.favor(server, stack)
                            .filter(winner -> winner.id().equals(id) && ItemStack.isSameItemSameComponents(winner.value().result, result))
                            .map(winner -> new UniversalPaidOutcome(result.copyWithCount(use.count()), ItemStack.EMPTY, TICKS, List.of()));
                }
            })));
        }
    }
}
