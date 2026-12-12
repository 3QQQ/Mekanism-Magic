package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.recipe.lightwell.LightwellRecipe;
import hellfirepvp.astralsorcery.common.recipe.lightwell.LightwellRecipeInput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Immutable live RecipeManager snapshots; no fixed copies of the nine bundled recipes. */
public final class AstralLightwellRecipeCatalog {
    private static final Map<RecipeManager, List<Entry>> CATALOGS = new WeakHashMap<>();
    private AstralLightwellRecipeCatalog() { }

    public static synchronized List<Entry> scan(RecipeManager manager) {
        return manager == null ? List.of() : CATALOGS.computeIfAbsent(manager,
                AstralLightwellRecipeCatalog::read);
    }

    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, read(manager));
    }

    public static boolean accepts(Level level, ItemStack stack) {
        return level != null && !stack.isEmpty() && scan(level.getRecipeManager()).stream()
                .anyMatch(entry -> entry.recipe().getInput().test(stack));
    }

    public static Optional<Entry> find(Level level, ItemStack stack, FluidStack fluid) {
        if (level == null || stack.isEmpty()) return Optional.empty();
        LightwellRecipeInput input = LightwellRecipeInput.of(stack, fluid);
        return scan(level.getRecipeManager()).stream()
                .filter(entry -> entry.recipe().matches(input, level)).findFirst();
    }

    private static List<Entry> read(RecipeManager manager) {
        return manager.getAllRecipesFor(RecipeTypesAS.LIGHTWELL_TYPE.get()).stream()
                .sorted(Comparator.comparing(holder -> holder.id().toString()))
                .map(holder -> new Entry(holder.id(), holder.value()))
                .filter(entry -> valid(entry.recipe())).toList();
    }

    private static boolean valid(LightwellRecipe recipe) {
        return Float.isFinite(recipe.getProductionMultiplier()) && recipe.getProductionMultiplier() > 0
                && Float.isFinite(recipe.getShatterMultiplier()) && recipe.getShatterMultiplier() >= 0;
    }

    public record Entry(ResourceLocation id, LightwellRecipe recipe) { }
}
