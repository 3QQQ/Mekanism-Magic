package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.crafting.SoulAbsorberRecipes;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Material absorption and the distinct one-soul-per-tick totem transfer path. */
public final class SoulAbsorptionRecipeBridge {
    private static final Map<RecipeManager, List<RecipeView>> CATALOGS = new WeakHashMap<>();
    private SoulAbsorptionRecipeBridge() { }

    public static synchronized List<RecipeView> scan(RecipeManager manager) {
        return manager == null ? List.of() : CATALOGS.computeIfAbsent(manager, SoulAbsorptionRecipeBridge::read);
    }
    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, read(manager));
    }
    private static List<RecipeView> read(RecipeManager manager) {
        List<RecipeView> entries = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(ModRecipeSerializer.SOUL_ABSORBER.get())) {
            SoulAbsorberRecipes source = holder.value();
            if (source.getClass() != SoulAbsorberRecipes.class || source.getIngredients().size() != 1
                    || source.getIngredients().getFirst().isEmpty() || source.getSoulIncrease() <= 0 || source.getCookingTime() <= 0) continue;
            Ingredient ingredient = source.getIngredients().getFirst();
            String expanded = java.util.Arrays.stream(ingredient.getItems())
                    .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + stack.getComponentsPatch())
                    .sorted().collect(java.util.stream.Collectors.joining(","));
            String signature = holder.id() + "|" + Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow()
                    + "|" + expanded + "|" + source.getSoulIncrease() + "|" + source.getCookingTime();
            entries.add(new RecipeView(holder.id(), ingredient, source.getSoulIncrease(), source.getCookingTime(), false, signature));
        }
        return List.copyOf(entries);
    }
    public static Optional<RecipeView> find(Level level, ItemStack stack) {
        if (level == null || stack == null || stack.isEmpty()) return Optional.empty();
        if (stack.getItem() instanceof ITotem) return Optional.of(totemRecipe(Ingredient.of(stack.getItem())));
        var selected = level.getRecipeManager().getRecipeFor(ModRecipeSerializer.SOUL_ABSORBER.get(), new SingleRecipeInput(stack), level);
        if (selected.isEmpty()) return Optional.empty();
        return scan(level.getRecipeManager()).stream().filter(recipe -> recipe.id().equals(selected.get().id())).findFirst();
    }
    public static boolean isInput(Level level, ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.getItem() instanceof ITotem || level == null || find(level, stack).isPresent());
    }
    public static List<RecipeView> displayRecipes(RecipeManager manager) {
        List<RecipeView> entries = new ArrayList<>(scan(manager));
        ItemStack[] totems = BuiltInRegistries.ITEM.stream().filter(item -> item instanceof ITotem).map(ItemStack::new).toArray(ItemStack[]::new);
        if (totems.length > 0) entries.add(totemRecipe(Ingredient.of(totems)));
        return List.copyOf(entries);
    }
    private static RecipeView totemRecipe(Ingredient input) {
        return new RecipeView(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "totem_soul_transfer"), input,
                1, 1, true, "goety_totem_one_soul_per_world_tick_v1");
    }
    public record RecipeView(ResourceLocation id, Ingredient input, int souls, int duration, boolean totem, String signature) { }
}
