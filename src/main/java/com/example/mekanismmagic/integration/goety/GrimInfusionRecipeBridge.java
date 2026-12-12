package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.CursedInfuserRecipes;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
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

/** Native data recipes only: unknown assemble subclasses have no complete persistent definition signature. */
public final class GrimInfusionRecipeBridge {
    private static final Map<RecipeManager, Catalog> CATALOGS = new WeakHashMap<>();
    private static long nextRevision;

    private GrimInfusionRecipeBridge() { }

    public static synchronized List<RecipeView> scan(RecipeManager manager) {
        return manager == null ? List.of() : catalog(manager).recipes();
    }
    public static synchronized long revision(RecipeManager manager) {
        return manager == null ? 0 : catalog(manager).revision();
    }
    public static synchronized void refresh(RecipeManager manager) {
        if (manager != null) CATALOGS.put(manager, build(manager));
    }
    public static synchronized void clear() { CATALOGS.clear(); }

    public static Optional<RecipeView> find(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) return Optional.empty();
        var selected = level.getRecipeManager().getRecipeFor(ModRecipeSerializer.CURSED_INFUSER.get(),
                new SingleRecipeInput(input), level);
        if (selected.isEmpty()) return Optional.empty();
        // Preserve the native manager's first winner, including overlaps between normal/grim definitions.
        return scan(level.getRecipeManager()).stream().filter(view -> view.id().equals(selected.get().id())).findFirst();
    }

    public static boolean isInput(Level level, ItemStack stack) {
        return stack != null && !stack.isEmpty() && (level == null || find(level, stack).isPresent());
    }

    public static String signature(RecipeView view, Level level) {
        ItemStack result = view.source().getResultItem(level.registryAccess());
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        String encoded = canonicalJson(Ingredient.CODEC.encodeStart(ops, view.input()).getOrThrow());
        String expanded = Arrays.stream(view.input().getItems())
                .map(stack -> canonicalJson(ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()))
                .sorted().collect(java.util.stream.Collectors.joining(","));
        String output = canonicalJson(ItemStack.CODEC.encodeStart(ops, result).getOrThrow());
        String payload = "native-cursed-infuser-v1|" + view.id() + "|" + encoded + "|[" + expanded + "]|"
                + view.duration() + "|" + view.grim() + "|" + output;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    /** Registry-aware CODECs retain all native output components; sorted object keys survive process restart. */
    private static String canonicalJson(JsonElement value) {
        if (value.isJsonObject()) return value.getAsJsonObject().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new JsonPrimitive(entry.getKey()) + ":" + canonicalJson(entry.getValue()))
                .collect(java.util.stream.Collectors.joining(",", "{", "}"));
        if (value.isJsonArray()) {
            List<String> entries = new ArrayList<>();
            for (JsonElement entry : value.getAsJsonArray()) entries.add(canonicalJson(entry));
            return "[" + String.join(",", entries) + "]";
        }
        return value.toString();
    }

    private static Catalog catalog(RecipeManager manager) { return CATALOGS.computeIfAbsent(manager, GrimInfusionRecipeBridge::build); }
    private static Catalog build(RecipeManager manager) {
        List<RecipeView> recipes = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(ModRecipeSerializer.CURSED_INFUSER.get())) {
            CursedInfuserRecipes recipe = holder.value();
            // A subclass can change assemble/matches without changing any serialized ingredient,
            // preview or duration. Do not advertise, choose a fallback for, or resume such work.
            if (recipe.getClass() != CursedInfuserRecipes.class) continue;
            if (recipe.getIngredients().size() != 1 || recipe.getCookingTime() <= 0) continue;
            Ingredient input = recipe.getIngredients().getFirst();
            if (!input.isEmpty()) recipes.add(new RecipeView(holder.id(), input, recipe.getCookingTime(), recipe.isGrim(), recipe));
        }
        return new Catalog(List.copyOf(recipes), ++nextRevision);
    }

    public record RecipeView(ResourceLocation id, Ingredient input, int duration, boolean grim, CursedInfuserRecipes source) { }
    private record Catalog(List<RecipeView> recipes, long revision) { }
}
