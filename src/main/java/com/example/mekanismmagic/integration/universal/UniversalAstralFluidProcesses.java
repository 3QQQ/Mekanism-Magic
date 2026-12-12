package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralInfusionRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog;
import com.example.mekanismmagic.integration.astralsorcery.DualFluidReactionMath;
import com.example.mekanismmagic.integration.astralsorcery.StarlightInfusionMath;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.recipe.infusion.InfusionRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.NativeProcessProjection.MAX_DURATION;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.ASSEMBLY;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.CONVERSION;

/** Rolls fluid costs and item-only reaction results before any materials are removed. */
final class UniversalAstralFluidProcesses {
    private UniversalAstralFluidProcesses() { }

    static void infusion(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var entry : AstralInfusionRecipeCatalog.scan(level.getRecipeManager())) {
            var recipe = entry.recipe();
            if (recipe.getClass() != InfusionRecipe.class || recipe.getDuration() <= 0 || recipe.getDuration() > MAX_DURATION) continue;
            var items = NativeProcessProjection.counted(List.of(recipe.getItemInput()));
            if (items.isEmpty()) continue;
            var stock = new FluidStack(recipe.getFluidInput(), StarlightInfusionMath.POOL_WORKING_VOLUME);
            if (recipe.acceptChaliceInput()) {
                int cost = entry.fixedFluidCost();
                NativeProcessProjection.add(out, entry.id(), CONVERSION, items, List.of(),
                        List.of(liquid(stock.copyWithAmount(Math.max(1, cost)), cost > 0 ? 10_000 : 0)),
                        recipe.getOutput(), recipe.getDuration(), 1);
            }
            float chance = recipe.getFluidConsumptionChance();
            var id = recipe.acceptChaliceInput() ? ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                    "astral_infusion_pool/" + entry.id().getNamespace() + "/" + entry.id().getPath()) : entry.id();
            var projected = new UniversalProcessRecipe(CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    items, List.of(), List.of(liquid(stock, 0)), recipe.getOutput(), FluidStack.EMPTY, recipe.getDuration(), 1);
            out.add(new RecipeHolder<>(id, projected.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean hasFixedPrimaryResult() { return true; }
                @Override public boolean supportsFixedPattern() { return true; }
                @Override public boolean patternRequiresWorkingFluid() { return true; }
                @Override public boolean requiresSelection() { return recipe.acceptChaliceInput(); }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler inventory,
                        List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory fluids) {
                    var plan = StarlightInfusionMath.planPool(server.random, chance, recipe.consumeMultipleFluids(),
                            MAX_DURATION - recipe.getDuration());
                    return Optional.of(new UniversalPaidOutcome(recipe.getOutput(), ItemStack.EMPTY, recipe.getDuration() + plan.delay(),
                            List.of(), null, List.of(new UniversalFluidInventory.Portion(stock, plan.fluidCost()))));
                }
            })));
        }
    }

    static void reactions(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var manager = level.getRecipeManager();
        var pairs = new LinkedHashMap<String, Pair>();
        for (var entry : AstralLiquidInteractionCatalog.scan(manager)) {
            var recipe = entry.recipe();
            for (var first : recipe.getReactantA().getFluids()) for (var second : recipe.getReactantB().getFluids()) {
                if (!plain(first) || !plain(second) || first.getFluid() == second.getFluid()) continue;
                var link = new Pair(first.getFluid(), second.getFluid());
                if (fluidPath(link.first()).compareTo(fluidPath(link.second())) > 0) link = new Pair(link.second(), link.first());
                pairs.putIfAbsent(link.path(), link);
            }
        }
        for (var pair : pairs.values()) {
            var first = new FluidStack(pair.first(), UniversalFluidInventory.CAPACITY);
            var second = new FluidStack(pair.second(), UniversalFluidInventory.CAPACITY);
            var pool = AstralLiquidInteractionCatalog.eligible(manager, first, second);
            if (pool.isEmpty() || pool.stream().mapToLong(row -> row.entry().recipe().getWeight()).sum() > Integer.MAX_VALUE) continue;
            if (pool.size() == 1) {
                var variant = pool.getFirst();
                var recipe = variant.entry().recipe();
                if (recipe.getReactantA().getFluids().length == 1 && recipe.getReactantB().getFluids().length == 1) {
                    NativeProcessProjection.add(out, variant.entry().id(), ASSEMBLY, List.of(), List.of(), List.of(
                            liquid(first.copyWithAmount(variant.requiredA()), Math.round(variant.chanceA() * 10_000F)),
                            liquid(second.copyWithAmount(variant.requiredB()), Math.round(variant.chanceB() * 10_000F))),
                            variant.entry().output(), 40, 1);
                    continue;
                }
            }
            var minimum = List.of(liquid(first.copyWithAmount(pool.stream()
                            .mapToInt(AstralLiquidInteractionCatalog.Oriented::requiredA).min().orElseThrow()), 0),
                    liquid(second.copyWithAmount(pool.stream()
                            .mapToInt(AstralLiquidInteractionCatalog.Oriented::requiredB).min().orElseThrow()), 0));
            var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic", "astral_reaction_pool/" + pair.path());
            var projected = new UniversalProcessRecipe(ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH,
                    List.of(), List.of(), minimum, pool.getFirst().entry().output(), FluidStack.EMPTY, 40, 1);
            out.add(new RecipeHolder<>(id, projected.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean acceptsFluids(UniversalFluidInventory fluids) {
                    return !pair.eligible(manager, fluids).isEmpty();
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler inventory,
                        List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory fluids) {
                    var eligible = pair.eligible(server.getRecipeManager(), fluids);
                    if (eligible.isEmpty()) return Optional.empty();
                    var roll = DualFluidReactionMath.choose(server.random.nextLong(),
                            eligible.stream().map(AstralLiquidInteractionCatalog.Oriented::probability).toList());
                    var row = eligible.get(roll.selectedIndex());
                    return Optional.of(new UniversalPaidOutcome(row.entry().output(), ItemStack.EMPTY, 40, List.of(), null,
                            List.of(new UniversalFluidInventory.Portion(first.copyWithAmount(row.requiredA()), roll.consumeA() ? row.requiredA() : 0),
                                    new UniversalFluidInventory.Portion(second.copyWithAmount(row.requiredB()), roll.consumeB() ? row.requiredB() : 0))));
                }
            })));
        }
    }

    private static boolean plain(FluidStack stack) {
        return !stack.isEmpty() && FluidStack.isSameFluidSameComponents(stack, new FluidStack(stack.getFluid(), 1));
    }

    private static String fluidPath(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid).toString().replace(':', '/');
    }

    private static UniversalProcessRecipe.Liquid liquid(FluidStack stock, int chance) {
        return new UniversalProcessRecipe.Liquid(stock, chance);
    }

    private record Pair(Fluid first, Fluid second) {
        String path() {
            var idA = BuiltInRegistries.FLUID.getKey(first).toString();
            var idB = BuiltInRegistries.FLUID.getKey(second).toString();
            return idA.replace(":", "/") + "/" + idB.replace(":", "/") + "/pair_" + idA.length();
        }

        List<AstralLiquidInteractionCatalog.Oriented> eligible(RecipeManager manager, UniversalFluidInventory fluids) {
            if (fluids == null) return List.of();
            var left = fluids.stack(0);
            var right = fluids.stack(1);
            if (!plain(left) || !plain(right)) return List.of();
            if (left.getFluid() == second && right.getFluid() == first) {
                var swap = left;
                left = right;
                right = swap;
            }
            return left.getFluid() == first && right.getFluid() == second
                    ? AstralLiquidInteractionCatalog.eligible(manager, left, right) : List.of();
        }
    }
}
