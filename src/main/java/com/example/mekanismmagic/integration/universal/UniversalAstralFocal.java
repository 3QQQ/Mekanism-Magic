package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralInternalBlockPredicates;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.item.base.BlockItemCustom;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.focal.drop.FocalCombineRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static com.example.mekanismmagic.integration.universal.NativeProcessProjection.counted;
import static com.example.mekanismmagic.integration.universal.NativeProcessProjection.ordinaryBlock;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** The inventory form of native focal recipes. World predicates are never evaluated against a fabricated level. */
final class UniversalAstralFocal {
    private UniversalAstralFocal() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var manager = level.getRecipeManager();
        for (var holder : manager.getAllRecipesFor(RecipeTypesAS.FOCAL_COMBINE_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != FocalCombineRecipe.class) continue;
            var products = recipe.getOutputs();
            add(out, holder.id(), counted(recipe.getInputs()), recipe.getRequiredConstellation(), false,
                    products, recipe.getDuration(), true, ignored -> products.getFirst().copy());
        }
        for (var holder : manager.getAllRecipesFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != FocalTransmutationRecipe.class || recipe.getOutputStates().isEmpty()) continue;
            long weight = 0;
            boolean supported = true;
            for (var choice : recipe.getOutputStates()) {
                if (choice.getWeight().asInt() <= 0 || itemForState(choice.data()).isEmpty()) {
                    supported = false;
                    break;
                }
                weight += choice.getWeight().asInt();
            }
            if (!supported || weight > Integer.MAX_VALUE) continue;
            var predicate = AstralInternalBlockPredicates.inventoryPredicate(level.registryAccess(), recipe.getInputPredicates());
            if (predicate.isEmpty()) continue;
            // InputDisplay may list one illustration for a full block tag, e.g. iron ore and sand.
            var ingredient = Ingredient.of(BuiltInRegistries.BLOCK.stream().map(block -> block.defaultBlockState())
                    .filter(predicate.get()).map(UniversalAstralFocal::itemForState).filter(stack -> !stack.isEmpty()));
            if (ingredient.isEmpty()) continue;
            var exactItems = NativeProcessProjection.strictVariants(ingredient, stack -> true);
            var example = itemForState(recipe.getOutputStates().getFirst().data());
            add(out, holder.id(), counted(List.of(exactItems)), recipe.getRequiredConstellation(), recipe.requiresFocusedStarlight(),
                    List.of(example), recipe.getDuration(), recipe.getOutputStates().size() == 1,
                    server -> itemForState(recipe.getOutputState(server.random)));
        }
    }

    private static ItemStack itemForState(BlockState state) {
        var output = new ItemStack(state.getBlock());
        // Astral's exact BlockItemCustom is a BlockItem with a creative-tab marker.
        boolean representable = ordinaryBlock(output) || ordinaryBlock(output, BlockItemCustom.class);
        return state == state.getBlock().defaultBlockState() && representable ? output : ItemStack.EMPTY;
    }

    private static void add(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id,
            List<UniversalProcessRecipe.Need> items, Optional<BaseConstellation> required, boolean focused,
            List<ItemStack> products, int ticks, boolean fixed, Function<ServerLevel, ItemStack> output) {
        var lens = new UniversalProcessRecipe.Need(Ingredient.of(BlocksAS.LENS.get()), 1);
        boolean needsFocus = focused || required.isPresent();
        if (!needsFocus && fixed) {
            NativeProcessProjection.outputs(out, id, RITUAL, items, List.of(lens), List.of(), products, ticks, 1, false);
            return;
        }
        if (items.isEmpty() || items.size() > RITUAL.stockSize() || products.isEmpty() || products.size() > 2
                || products.stream().anyMatch(stack -> stack.isEmpty() || stack.getCount() > stack.getMaxStackSize())
                || ticks <= 0 || ticks > NativeProcessProjection.MAX_DURATION) return;
        Ingredient focus = needsFocus ? focusIngredient(required, focused) : Ingredient.EMPTY;
        if (needsFocus && focus.isEmpty()) return;
        var media = needsFocus ? List.of(lens, new UniversalProcessRecipe.Need(focus, 1)) : List.of(lens);
        var secondary = products.size() == 2 ? products.get(1) : ItemStack.EMPTY;
        var recipe = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH,
                items, media, List.of(), products.getFirst(), FluidStack.EMPTY, ticks, 1, needsFocus, secondary);
        out.add(new RecipeHolder<>(id, recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean supportsFixedPattern() { return fixed; }
            @Override public boolean hasFixedPrimaryResult() { return fixed; }

            @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                    java.util.function.Supplier<Optional<Map<Integer, Integer>>> reserve) {
                return reserve.get().filter(held -> validFocus(stock, held)).isPresent();
            }

            private boolean validFocus(ItemStackHandler stock, Map<Integer, Integer> held) {
                return !needsFocus || held.keySet().stream().map(stock::getStackInSlot).anyMatch(stack ->
                        focus.test(stack) && !stack.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                                CrystalAttributesComponent.defaultEmpty()).isEmpty());
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                if (!validFocus(stock, held)) return Optional.empty();
                var result = output.apply(server);
                return result.isEmpty() ? Optional.empty()
                        : Optional.of(new UniversalPaidOutcome(result, secondary, ticks, List.of()));
            }
        })));
    }

    static Ingredient focusIngredient(Optional<BaseConstellation> required, boolean focused) {
        ItemLike[] candidates = focused
                ? new ItemLike[] {ItemsAS.BLOCK_STARLIGHT_FOCUS_ROCK_CRYSTAL.get(), ItemsAS.BLOCK_STARLIGHT_FOCUS_CELESTIAL_CRYSTAL.get()}
                : new ItemLike[] {ItemsAS.ATTUNED_ROCK_CRYSTAL.get(), ItemsAS.ATTUNED_CELESTIAL_CRYSTAL.get()};
        if (required.isPresent()) return tuned(candidates, required.get());
        var choices = RegistriesAS.REGISTRY_CONSTELLATIONS.stream().map(constellation -> tuned(candidates, constellation))
                .toArray(Ingredient[]::new);
        return switch (choices.length) {
            case 0 -> Ingredient.EMPTY;
            case 1 -> choices[0];
            default -> CompoundIngredient.of(choices);
        };
    }

    private static Ingredient tuned(ItemLike[] items, BaseConstellation constellation) {
        return DataComponentIngredient.of(false, DataComponentsAS.ATTUNED_CONSTELLATION.get(),
                new AttunedConstellationComponent(constellation), items);
    }
}
