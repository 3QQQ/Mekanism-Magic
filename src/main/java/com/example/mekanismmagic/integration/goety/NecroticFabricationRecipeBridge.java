package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.BrazierRecipe;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Five physical single-item inputs; exact native first winner and full persistent definition. */
public final class NecroticFabricationRecipeBridge {
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    private static long revision;
    private NecroticFabricationRecipeBridge() { }
    public static synchronized List<View> scan(RecipeManager manager) { return catalog(manager).views; }
    public static synchronized long revision(RecipeManager manager) { return catalog(manager).revision; }
    public static synchronized void refresh(RecipeManager manager) { CACHE.put(manager, build(manager)); }
    private static Catalog catalog(RecipeManager manager) { return CACHE.computeIfAbsent(manager, NecroticFabricationRecipeBridge::build); }
    private static Catalog build(RecipeManager manager) {
        return new Catalog(manager.getAllRecipesFor(ModRecipeSerializer.BRAZIER_TYPE.get()).stream()
                .filter(h -> h.value().getClass() == BrazierRecipe.class && h.value().getIngredients().size() <= 5
                        && !h.value().getIngredients().isEmpty() && h.value().getSoulCost() > 0)
                .map(h -> new View(h.id(), h.value())).toList(), ++revision);
    }
    public static CraftingInput input(List<ItemStack> items) {
        var compact = items.stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
        return CraftingInput.of(compact.size(), 1, compact);
    }
    public static Optional<View> find(Level level, List<ItemStack> items) {
        if (items.stream().anyMatch(stack -> !stack.isEmpty() && stack.getCount() != 1)) return Optional.empty();
        var winner = level.getRecipeManager().getRecipeFor(ModRecipeSerializer.BRAZIER_TYPE.get(), input(items), level);
        if (winner.isEmpty()) return Optional.empty();
        return scan(level.getRecipeManager()).stream().filter(view -> view.id.equals(winner.get().id())
                && view.recipe == winner.get().value()).findFirst();
    }
    public static String signature(View view, Level level) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        String ingredients = view.recipe.getIngredients().stream().map(ingredient -> {
            var typed = (Ingredient)ingredient;
            return canonical(Ingredient.CODEC.encodeStart(ops, typed).getOrThrow()) + Arrays.stream(typed.getItems())
                    .map(item -> canonical(ItemStack.CODEC.encodeStart(ops, item).getOrThrow())).sorted().toList();
        }).toList().toString();
        String payload = "brazier-v1|" + view.id + "|" + view.recipe.getSoulCost() + "|" + ingredients + "|"
                + canonical(ItemStack.CODEC.encodeStart(ops, view.recipe.getResultItem(level.registryAccess())).getOrThrow());
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    static String canonical(JsonElement element) {
        if (element.isJsonObject()) return element.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new JsonPrimitive(e.getKey()) + ":" + canonical(e.getValue())).collect(java.util.stream.Collectors.joining(",", "{", "}"));
        if (element.isJsonArray()) return java.util.stream.StreamSupport.stream(element.getAsJsonArray().spliterator(), false)
                .map(NecroticFabricationRecipeBridge::canonical).collect(java.util.stream.Collectors.joining(",", "[", "]"));
        return element.toString();
    }
    public record View(ResourceLocation id, BrazierRecipe recipe) { }
    private record Catalog(List<View> views, long revision) { }
}
