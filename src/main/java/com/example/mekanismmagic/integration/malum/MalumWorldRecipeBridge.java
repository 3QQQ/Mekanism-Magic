package com.example.mekanismmagic.integration.malum;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.sammy.malum.common.recipe.SoulBindingRecipe;
import com.sammy.malum.common.recipe.UnchainedTransmutationRecipe;
import com.sammy.malum.common.recipe.VoidFavorRecipe;
import com.sammy.malum.core.systems.recipe.SpiritBasedRecipeInput;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Exact native first winner; no custom subclass or same-ID definition is silently substituted. */
public final class MalumWorldRecipeBridge {
    public record Binding(RecipeHolder<SoulBindingRecipe> holder, String signature, int[] debits) { }
    private MalumWorldRecipeBridge() { }
    public static Optional<Binding> binding(Level level, List<ItemStack> materials, List<ItemStack> spirits) {
        if (materials.size() != 9 || spirits.size() != 9 || materials.getFirst().isEmpty()) return Optional.empty();
        var holder = level.getRecipeManager().getRecipeFor(MalumRecipeTypes.SOUL_BINDING.get(),
                new SpiritBasedRecipeInput(materials.stream().filter(s -> !s.isEmpty()).toList(), spirits.stream().filter(s -> !s.isEmpty()).toList()), level);
        if (holder.isEmpty() || holder.get().value().getClass() != SoulBindingRecipe.class) return Optional.empty();
        SoulBindingRecipe recipe = holder.get().value();
        if (recipe.extraInputs.size() > 8 || recipe.spirits.size() > 9 || !recipe.input.test(materials.getFirst())) return Optional.empty();
        int[] use = new int[18]; use[0] = recipe.input.count();
        var demands = recipe.extraInputs;
        int[] capacities = new int[8], amounts = new int[demands.size()]; boolean[][] eligible = new boolean[demands.size()][8];
        for (int slot = 0; slot < 8; slot++) {
            capacities[slot] = materials.get(slot + 1).getCount();
            for (int d = 0; d < demands.size(); d++) eligible[d][slot] = demands.get(d).ingredient().test(materials.get(slot + 1));
        }
        for (int d = 0; d < demands.size(); d++) amounts[d] = demands.get(d).count();
        var extras = MalumInputAllocator.allocate(capacities, amounts, eligible); if (extras.isEmpty()) return Optional.empty();
        System.arraycopy(extras.get(), 0, use, 1, 8);
        // Native SpiritBasedRecipeInput requires one sufficient stack per classified demand.
        for (var spirit : recipe.spirits) {
            int selected = -1;
            for (int s = 0; s < 9; s++) if (spirit.test(spirits.get(s)) && spirits.get(s).getCount() - use[9 + s] >= spirit.count()) { selected = s; break; }
            if (selected < 0) return Optional.empty();
            use[9 + selected] += spirit.count();
        }
        return Optional.of(new Binding(holder.get(), bindingSignature(recipe, level.registryAccess()), use));
    }
    public static Optional<RecipeHolder<UnchainedTransmutationRecipe>> transmutation(Level level, ItemStack input) {
        var winner = level.getRecipeManager().getRecipeFor(MalumRecipeTypes.UNCHAINED_TRANSMUTATION.get(), new SingleRecipeInput(input), level);
        return winner.filter(holder -> holder.value().getClass() == UnchainedTransmutationRecipe.class);
    }
    public static Optional<RecipeHolder<VoidFavorRecipe>> favor(Level level, ItemStack input) {
        var winner = level.getRecipeManager().getRecipeFor(MalumRecipeTypes.VOID_FAVOR.get(), new SingleRecipeInput(input), level);
        return winner.filter(holder -> holder.value().getClass() == VoidFavorRecipe.class);
    }
    public static boolean unknownFavorWinner(Level level, ItemStack input) {
        return level.getRecipeManager().getRecipeFor(MalumRecipeTypes.VOID_FAVOR.get(), new SingleRecipeInput(input), level)
                .filter(holder -> holder.value().getClass() != VoidFavorRecipe.class).isPresent();
    }
    public static String bindingSignature(SoulBindingRecipe recipe, HolderLookup.Provider registries) {
        JsonObject object = new JsonObject();
        object.add("definition", canonical(SoulBindingRecipe.CODEC.codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), recipe).getOrThrow()));
        JsonArray tags = new JsonArray(); addIngredient(tags, recipe.input, registries);
        for (var extra : recipe.extraInputs) addIngredient(tags, extra, registries);
        object.add("expanded", tags); return hash(object.toString());
    }
    public static String transmutationSignature(UnchainedTransmutationRecipe recipe, HolderLookup.Provider registries) {
        JsonObject object = new JsonObject();
        object.add("definition", canonical(UnchainedTransmutationRecipe.CODEC.codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), recipe).getOrThrow()));
        JsonArray items = new JsonArray(); Arrays.stream(recipe.ingredient.getItems()).map(s -> s.getItem().builtInRegistryHolder().key().location().toString()).sorted().forEach(items::add);
        object.add("expanded", items); return hash(object.toString());
    }
    private static void addIngredient(JsonArray out, SizedIngredient ingredient, HolderLookup.Provider registries) {
        JsonArray items = new JsonArray();
        Arrays.stream(ingredient.ingredient().getItems()).map(stack -> canonical(ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), stack).getOrThrow()).toString()).sorted().forEach(items::add);
        out.add(items);
    }
    private static JsonElement canonical(JsonElement element) {
        if (element.isJsonObject()) { JsonObject out = new JsonObject(); element.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> out.add(e.getKey(), canonical(e.getValue()))); return out; }
        if (element.isJsonArray()) { JsonArray out = new JsonArray(); element.getAsJsonArray().forEach(e -> out.add(canonical(e))); return out; }
        return element.deepCopy();
    }
    private static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
