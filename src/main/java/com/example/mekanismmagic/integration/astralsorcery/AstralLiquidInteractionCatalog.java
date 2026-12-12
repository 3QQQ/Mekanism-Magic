package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.interaction.LiquidInteractionRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.interaction.result.LiquidInteractionResultDropItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Live item-result whitelist. Entity and custom world effects are reported, never converted from JEI previews. */
public final class AstralLiquidInteractionCatalog {
    private static final Map<RecipeManager, Snapshot> CATALOGS = new WeakHashMap<>();
    private AstralLiquidInteractionCatalog() { }
    public static synchronized Snapshot snapshot(RecipeManager manager) {
        return CATALOGS.computeIfAbsent(manager, AstralLiquidInteractionCatalog::read);
    }
    public static List<Entry> scan(RecipeManager manager) {
        return manager == null ? List.of() : snapshot(manager).recipes();
    }
    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, read(manager));
    }
    public static List<Oriented> eligible(RecipeManager manager, FluidStack fluidA, FluidStack fluidB) {
        if (hasUnsupportedEligible(manager, fluidA, fluidB)) return List.of();
        return scan(manager).stream().map(entry -> orient(entry, fluidA, fluidB))
                .flatMap(Optional::stream).toList();
    }
    public static boolean hasUnsupportedEligible(RecipeManager manager, FluidStack fluidA, FluidStack fluidB) {
        return manager != null && snapshot(manager).unsupportedResults().stream()
                .anyMatch(recipe -> commonInputsMatch(recipe, fluidA, fluidB));
    }
    /** Do not execute an unaudited subclass's matches override merely to decide whether it blocks a pool. */
    private static boolean commonInputsMatch(LiquidInteractionRecipe recipe, FluidStack fluidA, FluidStack fluidB) {
        return satisfies(fluidA, recipe.getReactantA()) && satisfies(fluidB, recipe.getReactantB())
                || satisfies(fluidA, recipe.getReactantB()) && satisfies(fluidB, recipe.getReactantA());
    }
    public static Optional<Entry> byId(RecipeManager manager, String id) {
        return scan(manager).stream().filter(entry -> entry.id().toString().equals(id)).findFirst();
    }
    private static Optional<Oriented> orient(Entry entry, FluidStack fluidA, FluidStack fluidB) {
        var recipe = entry.recipe();
        if (satisfies(fluidA, recipe.getReactantA()) && satisfies(fluidB, recipe.getReactantB())) {
            return Optional.of(new Oriented(entry, false, recipe.getReactantA().amount(), recipe.getReactantB().amount(),
                    recipe.getChanceConsumeA(), recipe.getChanceConsumeB()));
        }
        if (satisfies(fluidA, recipe.getReactantB()) && satisfies(fluidB, recipe.getReactantA())) {
            return Optional.of(new Oriented(entry, true, recipe.getReactantB().amount(), recipe.getReactantA().amount(),
                    recipe.getChanceConsumeB(), recipe.getChanceConsumeA()));
        }
        return Optional.empty();
    }
    private static boolean satisfies(FluidStack fluid, SizedFluidIngredient required) {
        return !fluid.isEmpty() && fluid.getAmount() >= required.amount() && required.ingredient().test(fluid);
    }
    /** Check only the originally selected assignment, never fall back to the opposite direction. */
    public static boolean matchesOrientation(Entry entry, boolean reversed, FluidStack savedA, FluidStack savedB) {
        return satisfies(savedA, reversed ? entry.recipe().getReactantB() : entry.recipe().getReactantA())
                && satisfies(savedB, reversed ? entry.recipe().getReactantA() : entry.recipe().getReactantB());
    }
    private static Snapshot read(RecipeManager manager) {
        List<Entry> supported = new ArrayList<>();
        Map<ResourceLocation, String> excluded = new LinkedHashMap<>();
        List<LiquidInteractionRecipe> unsupported = new ArrayList<>();
        manager.getAllRecipesFor(RecipeTypesAS.LIQUID_INTERACTION_TYPE.get()).stream()
                .sorted(Comparator.comparing(holder -> holder.id().toString())).forEach(holder -> {
                    var recipe = holder.value();
                    String reason = null;
                    if (recipe.getClass() != LiquidInteractionRecipe.class) {
                        reason = "Unaudited liquid interaction recipe subclass: " + recipe.getClass().getName();
                    } else if (recipe.getResult().getClass() != LiquidInteractionResultDropItem.class) {
                        reason = "Unsupported real world result: " + recipe.getResult().getClass().getName();
                    } else if (recipe.getWeight() <= 0 || recipe.getReactantA().amount() <= 0 || recipe.getReactantB().amount() <= 0
                            || !validProbability(recipe.getChanceConsumeA()) || !validProbability(recipe.getChanceConsumeB())) {
                        reason = "Invalid or inactive reaction weight, amounts or probability";
                    } else if (((LiquidInteractionResultDropItem) recipe.getResult()).getOutput().isEmpty()) {
                        reason = "Empty item result";
                    }
                    if (reason != null) {
                        excluded.put(holder.id(), reason);
                        // Every removed positive-weight branch is a pool blocker,
                        // including empty items and invalid probabilities. Omitting
                        // any such branch would bias the surviving item weights.
                        if (recipe.getWeight() > 0) unsupported.add(recipe);
                    }
                    else supported.add(new Entry(holder.id(), recipe));
                });
        if (!excluded.isEmpty()) MekanismMagic.LOGGER.warn("Dual fluid reactor excludes {} live recipes: {}",
                excluded.size(), excluded);
        return new Snapshot(List.copyOf(supported), Map.copyOf(excluded), List.copyOf(unsupported));
    }
    private static boolean validProbability(float chance) {
        return Float.isFinite(chance) && chance >= 0 && chance <= 1;
    }
    public record Snapshot(List<Entry> recipes, Map<ResourceLocation, String> excluded,
                           List<LiquidInteractionRecipe> unsupportedResults) { }
    public record Entry(ResourceLocation id, LiquidInteractionRecipe recipe) {
        public ItemStack output() { return ((LiquidInteractionResultDropItem) recipe.getResult()).getOutput(); }
        public String signature(HolderLookup.Provider registries) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            JsonObject signed = new JsonObject();
            signed.add("recipe", LiquidInteractionRecipe.CODEC.codec().encodeStart(ops, recipe).getOrThrow());
            signed.add("predicate_a", predicateSignature(recipe.getReactantA(), registries));
            signed.add("predicate_b", predicateSignature(recipe.getReactantB(), registries));
            return signed.toString();
        }
    }
    private static JsonObject predicateSignature(SizedFluidIngredient required, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonObject signature = new JsonObject();
        signature.addProperty("implementation", required.ingredient().getClass().getName());
        signature.add("predicate", SizedFluidIngredient.NESTED_CODEC.encodeStart(ops, required).getOrThrow());
        JsonArray expanded = new JsonArray();
        // Ingredient display arrays can cache old tag membership. Probe the live
        // predicate over the fluid registry instead of trusting those arrays.
        BuiltInRegistries.FLUID.stream().sorted(Comparator.comparing(fluid -> BuiltInRegistries.FLUID.getKey(fluid).toString()))
                .forEach(fluid -> {
                    FluidStack probe = new FluidStack(fluid, required.amount());
                    if (!probe.isEmpty() && required.ingredient().test(probe)) {
                        expanded.add(BuiltInRegistries.FLUID.getKey(fluid).toString());
                    }
                });
        signature.add("live_default_matches", expanded);
        JsonArray examples = new JsonArray();
        for (FluidStack example : required.getFluids()) {
            if (example.isEmpty()) continue;
            JsonObject entry = new JsonObject();
            entry.add("fluid", FluidStack.CODEC.encodeStart(ops, example).getOrThrow());
            entry.addProperty("matches", required.ingredient().test(example));
            examples.add(entry);
        }
        signature.add("component_examples", examples);
        return signature;
    }
    public record Oriented(Entry entry, boolean reversed, int requiredA, int requiredB, float chanceA, float chanceB) {
        public DualFluidReactionMath.Candidate probability() {
            return new DualFluidReactionMath.Candidate(entry.recipe().getWeight(), chanceA, chanceB);
        }
    }
}
