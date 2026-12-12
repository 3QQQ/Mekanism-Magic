package com.example.mekanismmagic.integration.malum;

import com.sammy.malum.common.recipe.SpiritFocusingRecipe;
import com.sammy.malum.core.systems.recipe.SpiritBasedRecipeInput;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.Map;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Arrays;
import com.sammy.malum.registry.common.MalumDataMaps;
import net.minecraft.core.registries.BuiltInRegistries;

/** Exact audited native recipe class; matching and classified spirit requirements stay native. */
public final class SpiritFocusingRecipeBridge {
    public record View(ResourceLocation id, SpiritFocusingRecipe source, String signature) { }
    private record Snapshot(List<?> holders, HolderLookup.Provider registries, List<View> recipes) { }
    private static final Map<RecipeManager, Snapshot> CACHE = new WeakHashMap<>();
    private SpiritFocusingRecipeBridge() { }
    public static synchronized List<View> scan(RecipeManager manager, HolderLookup.Provider registries) {
        var holders = manager.getAllRecipesFor(MalumRecipeTypes.SPIRIT_FOCUSING.get());
        var cached = CACHE.get(manager);
        // RecipeHolder.equals compares only its id in this Minecraft version. A same-id
        // replacement can change time, durability and components without becoming unequal.
        if (cached != null && cached.registries() == registries && sameHolderInstances(cached.holders(), holders)) return cached.recipes();
        var recipes = holders.stream()
                .filter(holder -> holder.value().getClass() == SpiritFocusingRecipe.class)
                .filter(holder -> holder.value().time > 0 && holder.value().durabilityCost >= 0
                        && !holder.value().output.isEmpty() && holder.value().output.getCount() <= holder.value().output.getMaxStackSize()
                        && holder.value().spirits.size() <= 4 && holder.value().spirits.stream().allMatch(spirit -> spirit.count() > 0)
                        && holder.value().spirits.stream().map(spirit -> spirit.spirit()).distinct().count() == holder.value().spirits.size())
                .map(holder -> new View(holder.id(), holder.value(), signature(holder.value(), registries))).toList();
        CACHE.put(manager, new Snapshot(List.copyOf(holders), registries, recipes));
        return recipes;
    }
    private static boolean sameHolderInstances(List<?> before, List<?> after) {
        if (before.size() != after.size()) return false;
        for (int i = 0; i < before.size(); i++) if (before.get(i) != after.get(i)) return false;
        return true;
    }
    public static Optional<View> find(Level level, ItemStack impetus, List<ItemStack> spirits) {
        if (impetus.isEmpty() || impetus.getCount() != 1) return Optional.empty();
        var input = new SpiritBasedRecipeInput(impetus, spirits);
        // A custom subclass may win before an ordinary recipe. Never skip that unknown winner
        // and silently manufacture the result of a later, weaker fallback recipe.
        var winner = level.getRecipeManager().getRecipeFor(MalumRecipeTypes.SPIRIT_FOCUSING.get(), input, level);
        if (winner.isEmpty() || winner.get().value().getClass() != SpiritFocusingRecipe.class) return Optional.empty();
        return scan(level.getRecipeManager(), level.registryAccess()).stream().filter(recipe -> recipe.id().equals(winner.get().id()))
                .map(recipe -> new View(recipe.id(), recipe.source(), recipe.signature() + ":" + actualMapSignature(impetus))).findFirst();
    }
    public static boolean acceptsImpetus(Level level, ItemStack stack) {
        return scan(level.getRecipeManager(), level.registryAccess()).stream().anyMatch(recipe -> recipe.source().input.test(stack));
    }
    private static String actualMapSignature(ItemStack impetus) {
        var holder = impetus.getItem().builtInRegistryHolder();
        var fracture = holder.getData(MalumDataMaps.FRACTURED_IMPETUS_VARIANT);
        var repair = holder.getData(MalumDataMaps.REPAIRED_IMPETUS_VARIANT);
        return (fracture == null ? "-" : BuiltInRegistries.ITEM.getKey(fracture.otherImpetus().value()).toString()) + ":"
                + (repair == null ? "-" : BuiltInRegistries.ITEM.getKey(repair.otherImpetus().value()).toString());
    }
    private static String signature(SpiritFocusingRecipe recipe, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonObject complete = new JsonObject();
        complete.add("recipe", canonical(SpiritFocusingRecipe.CODEC.codec().encodeStart(ops, recipe).getOrThrow()));
        JsonArray expanded = new JsonArray();
        Arrays.stream(recipe.input.getItems()).map(stack -> canonical(ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).toString())
                .sorted().forEach(expanded::add);
        complete.add("expandedInputTemplates", expanded);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(complete.toString().getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static JsonElement canonical(JsonElement value) {
        if (value.isJsonObject()) {
            JsonObject sorted = new JsonObject();
            value.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> sorted.add(entry.getKey(), canonical(entry.getValue())));
            return sorted;
        }
        if (value.isJsonArray()) { JsonArray array = new JsonArray(); value.getAsJsonArray().forEach(item -> array.add(canonical(item))); return array; }
        return value.deepCopy();
    }
}
