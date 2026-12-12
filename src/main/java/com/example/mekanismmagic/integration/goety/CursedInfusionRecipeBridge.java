package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.CursedInfuserRecipes;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** The live recipe manager is authoritative; legacy JAR recipe directories are never read. */
public final class CursedInfusionRecipeBridge {
    private static final Map<RecipeManager, Catalog> CATALOGS = new WeakHashMap<>();
    private static long nextRevision;

    private CursedInfusionRecipeBridge() { }

    public static synchronized List<RecipeView> scan(RecipeManager manager) {
        return manager == null ? List.of() : catalog(manager).recipes();
    }

    public static synchronized long revision(RecipeManager manager) {
        return manager == null ? 0 : catalog(manager).revision();
    }

    /** Called on successful global reload or the client's recipe update, never on player login. */
    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, build(manager));
    }

    public static synchronized void clear() { CATALOGS.clear(); }

    public static Optional<RecipeView> find(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) return Optional.empty();
        // Preserve the source manager's first-match choice, including rejecting
        // a grim-only winner instead of silently choosing another output.
        var selected = level.getRecipeManager().getRecipeFor(ModRecipeSerializer.CURSED_INFUSER.get(),
                new SingleRecipeInput(input), level);
        if (selected.isEmpty() || selected.get().value().isGrim()) return Optional.empty();
        return scan(level.getRecipeManager()).stream().filter(view -> view.id().equals(selected.get().id())).findFirst();
    }

    public static boolean isInput(Level level, ItemStack stack) {
        return stack != null && !stack.isEmpty() && (level == null || find(level, stack).isPresent());
    }

    public static Optional<MachineRecipeResult> toMachineRecipe(Level level, ItemStack input) {
        return find(level, input).flatMap(view -> {
            ItemStack result = view.source().assemble(new SingleRecipeInput(input.copyWithCount(1)), level.registryAccess());
            if (result.isEmpty() || result.getCount() > result.getMaxStackSize()) return Optional.empty();
            return Optional.of(new MachineRecipeResult(view.id(), result, view.duration(),
                    List.of(new InputUse(0, 1)), -1));
        });
    }

    private static Catalog catalog(RecipeManager manager) {
        return CATALOGS.computeIfAbsent(manager, CursedInfusionRecipeBridge::build);
    }

    private static Catalog build(RecipeManager manager) {
        List<RecipeView> recipes = new ArrayList<>();
        for (RecipeHolder<CursedInfuserRecipes> holder : manager.getAllRecipesFor(ModRecipeSerializer.CURSED_INFUSER.get())) {
            CursedInfuserRecipes recipe = holder.value();
            // The ordinary source block rejects grim-only recipes on manual and automated insertion.
            if (recipe.isGrim() || recipe.getIngredients().size() != 1 || recipe.getCookingTime() <= 0) continue;
            Ingredient input = recipe.getIngredients().getFirst();
            if (input.isEmpty()) continue;
            recipes.add(new RecipeView(holder.id(), input, recipe.getCookingTime(), recipe));
        }
        return new Catalog(List.copyOf(recipes), ++nextRevision);
    }

    public static String signature(RecipeView view, Level level) {
        if (view == null || level == null) return "";
        ItemStack output = view.source().getResultItem(level.registryAccess());
        String ingredient = Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, view.input()).getOrThrow().toString();
        String expanded = Arrays.stream(view.input().getItems()).map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())
                + "|" + stack.getComponentsPatch()).sorted().collect(java.util.stream.Collectors.joining(","));
        String payload = view.id() + "|" + ingredient + "|" + expanded + "|" + view.duration() + "|"
                + BuiltInRegistries.ITEM.getKey(output.getItem()) + "|" + output.getCount() + "|" + output.getComponentsPatch();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public record RecipeView(ResourceLocation id, Ingredient input, int duration, CursedInfuserRecipes source) { }
    private record Catalog(List<RecipeView> recipes, long revision) { }
}
