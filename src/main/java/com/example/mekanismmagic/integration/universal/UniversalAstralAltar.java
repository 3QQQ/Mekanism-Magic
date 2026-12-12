package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralAltarExecution;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarCraftingInput;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputCopyDataComponents;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputSetCrystalCount;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** Matches real materials to the original altar grid and applies only pure item effects. */
final class UniversalAstralAltar {
    private UniversalAstralAltar() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var altarItems = List.of(BlocksAS.ALTAR_ILLUMINATION.get(), BlocksAS.ALTAR_RESONANCE.get(),
                BlocksAS.ALTAR_LUMINANCE.get(), BlocksAS.ALTAR_RADIANCE.get());
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeTypesAS.ALTAR_CRAFTING_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != AltarRecipe.class || !recipe.getRequiredStarlight().isEmpty()
                    || recipe.getOutputs().isEmpty() || recipe.getOutputs().size() > 2
                    || recipe.getOutputs().stream().anyMatch(stack -> stack.isEmpty() || stack.getCount() > stack.getMaxStackSize())
                    || recipe.getOutputModifiers().stream().anyMatch(modifier -> !AstralAltarExecution.isInventoryModifier(modifier))) continue;
            var grid = recipe.getGrid().getInputs();
            var relays = recipe.getGrid().getRelayInputs();
            var roles = new ArrayList<Ingredient>();
            var liquids = new ArrayList<>(recipe.getRequiredFluid());
            int requiredLiquidCount = liquids.size();
            if (!collectGrid(grid, roles, liquids) || !collectGrid(relays, roles, liquids)) continue;
            // Item modifiers consume an actual grid, including slot positions. The
            // fixed recipes can use their tank costs in place of fluid placements.
            if (liquids.size() != requiredLiquidCount && !recipe.getOutputModifiers().isEmpty()) continue;
            var items = new ArrayList<>(NativeProcessProjection.counted(roles));
            if (items.isEmpty() && !roles.isEmpty()) continue;
            if (recipe.getRequiredAdditionalInputs().stream().anyMatch(part -> part.count() <= 0 || part.count() > 64
                    || part.ingredient().isEmpty() || NativeProcessProjection.returnsCraftingRemainders(part.ingredient()))) continue;
            for (var part : recipe.getRequiredAdditionalInputs()) {
                items.add(new UniversalProcessRecipe.Need(part.ingredient(), part.count()));
                for (int count = 0; count < part.count(); count++) roles.add(part.ingredient());
            }
            long points = 0;
            for (var raw : recipe.getRequiredLumen()) points += raw.getAmount();
            int tier = recipe.getRequiredType().ordinal();
            if (tier >= altarItems.size() || points > UniversalMagicResources.MAGIC_CAPACITY || items.size() > RITUAL.stockSize()) continue;
            var equipment = Ingredient.of(altarItems.subList(tier, altarItems.size()).stream().map(ItemStack::new));
            var media = new ArrayList<UniversalProcessRecipe.Need>();
            media.add(new UniversalProcessRecipe.Need(equipment, 1));
            var focus = recipe.getFocusConstellation().orElse(null);
            Ingredient focusIngredient = Ingredient.EMPTY;
            if (focus != null) {
                var options = Arrays.stream(Ingredient.of(TagsAS.Items.FUNCTIONAL_ALTAR_CONSTELLATION_ITEM).getItems())
                        .filter(item -> !item.isEmpty()).map(ItemStack::getItem).distinct().toArray(ItemLike[]::new);
                if (options.length == 0) continue;
                focusIngredient = DataComponentIngredient.of(false, DataComponentsAS.ATTUNED_CONSTELLATION.get(),
                        new AttunedConstellationComponent(focus), options);
                media.add(new UniversalProcessRecipe.Need(focusIngredient, 1));
            }
            var fluids = fluidRequirements(liquids);
            if (fluids == null) continue;
            boolean dynamic = focus != null || !recipe.getOutputModifiers().isEmpty();
            if (!dynamic) {
                NativeProcessProjection.outputs(out, holder.id(), RITUAL, items, media, fluids, recipe.getOutputs(),
                        recipe.getDuration(), (int) Math.max(1, points), recipe.isOnlyNight());
                continue;
            }

            if (items.isEmpty() && fluids.isEmpty() || recipe.getDuration() <= 0 || recipe.getDuration() > NativeProcessProjection.MAX_DURATION) continue;
            var projected = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH, items, media, fluids,
                    recipe.getOutputs().getFirst(), FluidStack.EMPTY, recipe.getDuration(), (int) Math.max(1, points), recipe.isOnlyNight(),
                    recipe.getOutputs().size() > 1 ? recipe.getOutputs().get(1) : ItemStack.EMPTY);
            var requiredFocus = focusIngredient;
            boolean predictableFocus = recipe.getBaseFocusShatterChance() == 0 || recipe.getBaseFocusShatterChance() == 1;
            boolean fixedFocus = predictableFocus && recipe.getOutputModifiers().isEmpty();
            boolean deterministicComponents = predictableFocus && !recipe.getOutputModifiers().isEmpty()
                    && recipe.getOutputModifiers().stream().allMatch(modifier -> modifier.getClass() == AltarOutputCopyDataComponents.class
                            || modifier.getClass() == AltarOutputSetCrystalCount.class);
            out.add(new RecipeHolder<>(holder.id(), projected.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean supportsFixedPattern() { return fixedFocus; }
                @Override public boolean supportsComponentPattern() { return deterministicComponents; }
                @Override public boolean acceptsPatternFocus(int index, ItemStack stack) {
                    for (var modifier : recipe.getOutputModifiers()) {
                        if (modifier instanceof AltarOutputCopyDataComponents copy) {
                            var source = switch (copy.getSlotType()) {
                                case ALTAR_GRID -> grid;
                                case RELAY_ITEM -> relays;
                            };
                            if (copy.getInputSlot() < 0 || copy.getInputSlot() >= source.size()) return false;
                            var input = source.get(copy.getInputSlot()).getIngredient();
                            if (!items.get(index).ingredient().equals(input)) return false;
                        }
                    }
                    return true;
                }

                @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> used) {
                    var output = products(server, stock, used, recipe, roles);
                    return output.isEmpty() ? Optional.empty() : UniversalPaidOutcome.pack(output, recipe.getDuration(), List.of());
                }

                @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                        java.util.function.Supplier<Optional<Map<Integer, Integer>>> reserve) {
                    return reserve.get().isPresent();
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> used, Map<Integer, Integer> held, UniversalFluidInventory tanks) {
                    return UniversalAstralAltar.resolve(server, stock, used, held, recipe, roles, requiredFocus);
                }
            })));
        }
    }

    static List<UniversalProcessRecipe.Liquid> fluidRequirements(List<FluidStack> required) {
        var combined = new ArrayList<FluidStack>();
        for (var stack : required) {
            if (stack.isEmpty() || stack.getAmount() > UniversalFluidInventory.CAPACITY) return null;
            var same = combined.stream().filter(other -> FluidStack.isSameFluidSameComponents(other, stack)).findFirst().orElse(null);
            if (same == null) {
                if (combined.size() == 2) return null;
                combined.add(stack.copy());
            } else {
                if (same.getAmount() + stack.getAmount() > UniversalFluidInventory.CAPACITY) return null;
                same.grow(stack.getAmount());
            }
        }
        return combined.stream().map(stack -> new UniversalProcessRecipe.Liquid(stack, 10_000)).toList();
    }

    static boolean collectGrid(List<IngredientBridge> grid, List<Ingredient> items, List<FluidStack> fluids) {
        for (var slot : grid) {
            if (slot.isEmpty()) continue;
            var liquid = slot.getFluidIngredient();
            if (liquid != null) {
                var variants = liquid.getFluids();
                if (variants.length != 1 || variants[0].isEmpty()) return false;
                fluids.add(variants[0].copyWithAmount(liquid.amount()));
            } else {
                var item = slot.getIngredient();
                if (item == null || item.isEmpty() || NativeProcessProjection.returnsCraftingRemainders(item)) return false;
                items.add(item);
            }
        }
        return true;
    }

    private static List<ItemStack> products(ServerLevel server, ItemStackHandler stock, List<InputUse> used,
            AltarRecipe recipe, List<Ingredient> roles) {
        var current = recipe.getOutputs();
        if (!recipe.getOutputModifiers().isEmpty()) {
            var assignment = UniversalPaidIngredients.assign(stock, used, roles);
            if (assignment.isEmpty()) return List.of();
            var paid = assignment.get().iterator();
            var matrix = grid(recipe.getGrid().getInputs(), paid);
            var relays = grid(recipe.getGrid().getRelayInputs(), paid);
            if (!recipe.getGrid().matches(matrix, relays)) return List.of();
            var input = AltarCraftingInput.createDisplay(recipe.getFocusConstellation().orElse(null), matrix, relays);
            for (var modifier : recipe.getOutputModifiers()) {
                var products = new ArrayList<ItemStack>();
                for (var item : current) {
                    var output = AstralAltarExecution.applyInventoryModifier(modifier, item.copy(), input, server, server.random);
                    if (!output.isEmpty()) products.add(output);
                }
                current = products;
            }
        }
        return current;
    }

    private static Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock, List<InputUse> used,
            Map<Integer, Integer> held, AltarRecipe recipe, List<Ingredient> roles, Ingredient focusIngredient) {
        var current = products(server, stock, used, recipe, roles);
        if (current.isEmpty()) return Optional.empty();
        var changes = new ArrayList<UniversalPaidOutcome.MediaChange>();
        if (!focusIngredient.isEmpty()) {
            var slot = held.keySet().stream().filter(index -> focusIngredient.test(stock.getStackInSlot(index))).findFirst();
            if (slot.isEmpty()) return Optional.empty();
            if (recipe.getBaseFocusShatterChance() > 0 && server.random.nextFloat() < recipe.getBaseFocusShatterChance()) {
                changes.add(new UniversalPaidOutcome.MediaChange(slot.get(), stock.getStackInSlot(slot.get()), ItemStack.EMPTY));
            }
        }
        return UniversalPaidOutcome.pack(current, recipe.getDuration(), changes);
    }

    private static List<ItemStack> grid(List<IngredientBridge> template, java.util.Iterator<ItemStack> paid) {
        var items = new ArrayList<>(Collections.nCopies(template.size(), ItemStack.EMPTY));
        for (int i = 0; i < template.size(); i++) if (!template.get(i).isEmpty()) items.set(i, paid.next());
        return items;
    }
}
