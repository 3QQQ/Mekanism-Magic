package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.BrewingRecipe;
import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.crafting.CauldronSusStewRecipe;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.effects.brew.BrewEffect;
import com.Polarice3.Goety.common.effects.brew.BrewEffects;
import com.Polarice3.Goety.common.effects.brew.modifiers.BrewModifier;
import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Actual live native definitions, never the legacy recipes/ directory or fixed fake stew outputs. */
public final class WitchBrewingVatRecipeBridge {
    private static final Map<RecipeManager, Catalog> CATALOGS = new WeakHashMap<>();
    private static long revisions;
    private WitchBrewingVatRecipeBridge() { }
    public static synchronized Catalog catalog(RecipeManager manager) { return CATALOGS.computeIfAbsent(manager, WitchBrewingVatRecipeBridge::build); }
    public static synchronized void refresh(RecipeManager manager) {
        CauldronSusStewRecipe.invalidateFlowerCache();
        if (manager != null) CATALOGS.put(manager, build(manager));
    }
    public static synchronized void clear() { CATALOGS.clear(); CauldronSusStewRecipe.invalidateFlowerCache(); }
    public static List<DisplayRecipe> displayRecipes(RecipeManager manager) {
        var catalog = catalog(manager); List<DisplayRecipe> displays = new ArrayList<>();
        for (var craft : catalog.crafts()) displays.add(new DisplayRecipe(craft.id(), craft, null, null));
        for (var brew : catalog.brews()) displays.add(new DisplayRecipe(brew.id(), null, brew, null));
        for (var builtin : catalog.builtins()) displays.add(new DisplayRecipe(builtin.id(), null, null, builtin));
        return List.copyOf(displays);
    }
    private static Catalog build(RecipeManager manager) {
        List<CraftView> crafts = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(ModRecipeSerializer.CAULDRON_TYPE.get())) {
            var recipe = holder.value();
            if ((recipe.getClass() == CauldronRecipe.class || recipe.getClass() == CauldronSusStewRecipe.class)
                    && recipe.getSoulCost() >= 0 && !recipe.getIngredients().isEmpty() && recipe.getIngredients().size() <= 32)
                crafts.add(new CraftView(holder.id(), recipe));
        }
        List<BrewView> brews = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(ModRecipeSerializer.BREWING_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() == BrewingRecipe.class && recipe.getSoulCost() >= 0
                    && recipe.getCapacityExtra() >= 0 && recipe.getDuration() >= 0) brews.add(new BrewView(holder.id(), recipe));
        }
        List<BuiltinView> builtins = new ArrayList<>(); var nativeEffects = new BrewEffects();
        for (var item : BuiltInRegistries.ITEM) {
            var effect = nativeEffects.getEffectFromCatalyst(item); var modifier = nativeEffects.getModifier(item);
            if (effect != null || modifier != null) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                builtins.add(new BuiltinView(displayId("item", id), item, null, effect, modifier));
            }
        }
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var effect = nativeEffects.getEffectFromSacrifice(type);
            if (effect != null) builtins.add(new BuiltinView(displayId("entity", BuiltInRegistries.ENTITY_TYPE.getKey(type)), null, type, effect, null));
        }
        return new Catalog(List.copyOf(crafts), List.copyOf(brews), List.copyOf(builtins), ++revisions);
    }
    private static ResourceLocation displayId(String kind, ResourceLocation nativeId) {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "witch_brewing_native_" + kind + "/" + nativeId.getNamespace() + "/" + nativeId.getPath());
    }
    public static Optional<CraftView> findCraft(Level level, Container container, String retainedId, boolean partial) {
        var nativeRecipes = level.getRecipeManager().getAllRecipesFor(ModRecipeSerializer.CAULDRON_TYPE.get());
        // Retain the original partial selection if it still could match, as the original cauldron does.
        if (retainedId != null && !retainedId.isEmpty()) for (var holder : nativeRecipes) {
            if (holder.id().toString().equals(retainedId) && holder.value().couldMatch(container, level))
                return catalog(level.getRecipeManager()).crafts().stream().filter(view -> view.id().equals(holder.id())).findFirst();
        }
        var candidates = nativeRecipes.stream().filter(holder -> holder.value().couldMatch(container, level)).toList();
        var selected = candidates.stream().filter(holder -> holder.value().matches(container, level)).findFirst();
        if (selected.isEmpty() && partial && candidates.size() == 1) selected = Optional.of(candidates.getFirst());
        if (selected.isEmpty()) return Optional.empty();
        var id = selected.get().id();
        return catalog(level.getRecipeManager()).crafts().stream().filter(view -> view.id().equals(id)).findFirst();
    }
    public static boolean couldCraftAny(Level level, Container container) {
        return catalog(level.getRecipeManager()).crafts().stream().anyMatch(view -> view.source().couldMatch(container, level));
    }
    public static Optional<BrewView> findBrew(Level level, ItemStack input, EntityType<?> sacrifice) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(ModRecipeSerializer.BREWING_TYPE.get())) {
            var recipe = holder.value();
            boolean matches = sacrifice == null ? recipe.input.test(input)
                    : recipe.getEntityTypeTag() != null ? sacrifice.is(recipe.getEntityTypeTag()) : recipe.getEntityType() == sacrifice;
            if (matches) return catalog(level.getRecipeManager()).brews().stream().filter(view -> view.id().equals(holder.id())).findFirst();
        }
        return Optional.empty();
    }
    public static boolean hasUnknownBrewWinner(Level level, ItemStack input, EntityType<?> sacrifice) {
        return level.getRecipeManager().getAllRecipesFor(ModRecipeSerializer.BREWING_TYPE.get()).stream().filter(holder -> sacrifice == null
                        ? holder.value().input.test(input) : holder.value().getEntityTypeTag() != null
                        ? sacrifice.is(holder.value().getEntityTypeTag()) : holder.value().getEntityType() == sacrifice)
                .findFirst().map(holder -> holder.value().getClass() != BrewingRecipe.class).orElse(false);
    }
    public static ItemStack craftResult(CraftView view, Container inputs, Level level) {
        if (!view.source().matches(inputs, level)) return ItemStack.EMPTY;
        return view.source() instanceof CauldronSusStewRecipe stew
                ? stew.assemble(inputs, level.registryAccess()) : view.source().getResultItem(level.registryAccess()).copy();
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static String signature(Recipe<?> recipe, Level level) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        var codec = ((com.mojang.serialization.MapCodec) recipe.getSerializer().codec()).codec();
        var ingredients = recipe instanceof BrewingRecipe brew ? List.of(brew.input) : recipe.getIngredients();
        List<String> expanded = new ArrayList<>();
        for (var ingredient : ingredients) {
            List<String> examples = new ArrayList<>();
            for (var stack : ingredient.getItems()) examples.add(stackSignature(stack, level));
            examples.sort(String::compareTo); expanded.add(String.join(",", examples));
        }
        return digest(recipe.getClass().getName() + "|" + canonical((JsonElement)codec.encodeStart(ops, recipe).getOrThrow()) + "|" + expanded);
    }
    public static String stackSignature(ItemStack stack, Level level) {
        return stack.isEmpty() ? "empty" : canonical(ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), stack).getOrThrow());
    }
    public static String digest(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static String canonical(JsonElement value) {
        if (value.isJsonObject()) return value.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> new JsonPrimitive(entry.getKey()) + ":" + canonical(entry.getValue()))
                .collect(java.util.stream.Collectors.joining(",", "{", "}"));
        if (value.isJsonArray()) { List<String> values = new ArrayList<>(); for (var element : value.getAsJsonArray()) values.add(canonical(element)); return "[" + String.join(",", values) + "]"; }
        return value.toString();
    }
    public record CraftView(ResourceLocation id, CauldronRecipe source) { }
    public record BrewView(ResourceLocation id, BrewingRecipe source) { }
    public record BuiltinView(ResourceLocation id, Item item, EntityType<?> entity, BrewEffect effect, BrewModifier modifier) { }
    public record Catalog(List<CraftView> crafts, List<BrewView> brews, List<BuiltinView> builtins, long revision) { }
    public record DisplayRecipe(ResourceLocation id, CraftView craft, BrewView brew, BuiltinView builtin) { }
}
