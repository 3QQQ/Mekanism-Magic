package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** Native pentacle material catalog with reusable physical chalk in the ritual machine. */
final class UniversalOccultismPentacles {
    private static final int DURATION = 100;

    private UniversalOccultismPentacles() { }

    static ResourceLocation processId(ResourceLocation pentacle) {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                "mini_pentacle/" + pentacle.getNamespace() + "/" + pentacle.getPath());
    }

    static boolean hasMediaProcess(Level level, ItemStackHandler stock, ItemStack output) {
        return OccultismRecipeBridge.miniRitualPentacle(output)
                .flatMap(pentacle -> UniversalProcessRecipe.find(level, processId(pentacle)))
                .filter(recipe -> recipe.reserveMedia(stock, ignored -> 0).isPresent())
                .flatMap(recipe -> recipe.prepare(UniversalProcessRecipe.DEFAULT_BRANCH, stock, null)).isPresent();
    }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var chalks = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(OccultismRecipeBridge::isAnyChalk).toList();
        for (var row : OccultismRecipeBridge.pentacleJeiRecipes(level)) {
            var needs = new ArrayList<UniversalProcessRecipe.Need>();
            for (var alternatives : row.materialAlternatives()) {
                var variants = alternatives.stream().map(stack -> DataComponentIngredient.of(true, stack.copyWithCount(1)))
                        .toArray(Ingredient[]::new);
                var ingredient = variants.length == 1 ? variants[0] : CompoundIngredient.of(variants);
                for (int left = alternatives.getFirst().getCount(); left > 0; left -= 64) {
                    needs.add(new UniversalProcessRecipe.Need(ingredient, Math.min(64, left)));
                }
            }
            if (needs.isEmpty() || needs.size() > RITUAL.stockSize()) continue;
            var media = row.chalkColors().size() > UniversalMediaRef.DEDICATED.length
                    ? List.of(new UniversalProcessRecipe.Need(Ingredient.of(chalks.stream().filter(OccultismRecipeBridge::isUniversalChalk)), 1))
                    : row.chalkColors().stream().map(color -> new UniversalProcessRecipe.Need(Ingredient.of(
                            chalks.stream().filter(stack -> OccultismRecipeBridge.isChalkForColor(stack, color))), 1)).toList();
            if (media.stream().anyMatch(need -> need.ingredient().isEmpty())) continue;
            var expectedDyes = row.materials().stream().map(ItemStack::getItem).filter(DyeItem.class::isInstance).collect(Collectors.toSet());
            var recipe = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH, needs, media,
                    List.of(), row.output(), FluidStack.EMPTY, DURATION, 1);
            out.add(new RecipeHolder<>(processId(row.pentacleId()), recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean supportsFixedPattern() { return true; }
                @Override public boolean hasFixedPrimaryResult() { return true; }

                @Override public boolean accepts(ItemStackHandler stock, List<InputUse> consumed) {
                    var actualDyes = new HashSet<Item>();
                    for (int slot = 0; slot < RITUAL.stockSize(); slot++) {
                        if (stock.getStackInSlot(slot).getItem() instanceof DyeItem dye) actualDyes.add(dye);
                    }
                    return expectedDyes.equals(actualDyes);
                }

                @Override public Optional<Map<Integer, Integer>> reserveMedia(ItemStackHandler stock, IntUnaryOperator occupied,
                        Supplier<Optional<Map<Integer, Integer>>> declared) {
                    if (media.isEmpty()) return declared.get();
                    for (int slot : UniversalMediaRef.DEDICATED) {
                        var chalk = stock.getStackInSlot(slot);
                        if (chalk.getCount() > occupied.applyAsInt(slot) && OccultismRecipeBridge.isUniversalChalk(chalk)) {
                            return Optional.of(Map.of(slot, 1));
                        }
                    }
                    return declared.get();
                }

                @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                        Supplier<Optional<Map<Integer, Integer>>> reserve) {
                    return reserve.get().isPresent();
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel level, ItemStackHandler stock,
                        List<InputUse> consumed, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                    return Optional.of(new UniversalPaidOutcome(row.output(), ItemStack.EMPTY, DURATION, List.of()));
                }
            })));
        }
    }
}
