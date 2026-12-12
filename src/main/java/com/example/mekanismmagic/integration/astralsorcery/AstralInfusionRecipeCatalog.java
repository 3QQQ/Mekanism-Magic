package com.example.mekanismmagic.integration.astralsorcery;

import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.recipe.infusion.InfusionRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

public final class AstralInfusionRecipeCatalog {
    private static final Map<RecipeManager, List<Entry>> CATALOGS = new WeakHashMap<>();
    private AstralInfusionRecipeCatalog() { }
    public static synchronized List<Entry> scan(RecipeManager manager) {
        return manager == null ? List.of() : CATALOGS.computeIfAbsent(manager, AstralInfusionRecipeCatalog::read);
    }
    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, read(manager));
    }
    public static boolean accepts(Level level, ItemStack stack) {
        return level != null && !stack.isEmpty() && scan(level.getRecipeManager()).stream()
                .anyMatch(entry -> entry.recipe().getItemInput().test(stack));
    }
    public static boolean acceptsFluid(Level level, FluidStack fluid) {
        return level == null || scan(level.getRecipeManager()).stream()
                .anyMatch(entry -> fluid.getFluid() == entry.recipe().getFluidInput());
    }
    public static Optional<Entry> find(Level level, ItemStack stack, FluidStack fluid) {
        if (level == null || stack.isEmpty()) return Optional.empty();
        return scan(level.getRecipeManager()).stream().filter(entry -> entry.recipe().getItemInput().test(stack))
                .filter(entry -> !fluid.isEmpty() && fluid.getFluid() == entry.recipe().getFluidInput()).findFirst();
    }
    public static Optional<Entry> byId(Level level, String id) {
        return level == null ? Optional.empty() : scan(level.getRecipeManager()).stream()
                .filter(entry -> entry.id().toString().equals(id)).findFirst();
    }
    private static List<Entry> read(RecipeManager manager) {
        return manager.getAllRecipesFor(RecipeTypesAS.INFUSION_TYPE.get()).stream()
                .sorted(Comparator.comparing(holder -> holder.id().toString()))
                .map(holder -> new Entry(holder.id(), holder.value()))
                .filter(entry -> entry.recipe().getDuration() > 0 && !entry.recipe().getOutput().isEmpty()
                        && Float.isFinite(entry.recipe().getFluidConsumptionChance())
                        && entry.recipe().getFluidConsumptionChance() >= 0
                        && entry.recipe().getFluidConsumptionChance() <= 1).toList();
    }
    public record Entry(ResourceLocation id, InfusionRecipe recipe) {
        public String signature(HolderLookup.Provider registries) {
            return InfusionRecipe.CODEC.codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), recipe)
                    .getOrThrow().toString();
        }
        public int fixedFluidCost() {
            return StarlightInfusionMath.chaliceCost(recipe.getFluidConsumptionChance(), recipe.consumeMultipleFluids());
        }
        public int workingVolume() {
            return recipe.acceptChaliceInput() ? Math.max(1, fixedFluidCost()) : StarlightInfusionMath.POOL_WORKING_VOLUME;
        }
    }
}
