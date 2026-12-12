package com.example.mekanismmagic.integration.astralsorcery;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.component.StoredLumenComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lumen.binding.LumenBindingType;
import hellfirepvp.astralsorcery.common.lumen.binding.data.LumenBindingTypeLoader;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

/** Fixed .51 item-entity rules expressed over real inventory sources, never synthetic entities. */
public final class AstralImmersionRecipeBridge {
    public static final int SOURCE_EQUIVALENT_MB = 1_000;
    private static final Set<Class<?>> MODIFIERS = Set.of(LiquidStarlightOutputDropItem.class,
            LiquidStarlightOutputGrowSize.class, LiquidStarlightOutputMergeCrystal.class,
            LiquidStarlightOutputEngraveLumen.class, LiquidStarlightOutputBindLumen.class,
            LiquidStarlightOutputFillLumen.class, LiquidStarlightOutputFormCrystalCluster.class,
            LiquidStarlightOutputFormGemCrystalCluster.class);
    private AstralImmersionRecipeBridge() { }

    public static boolean supported(LiquidStarlightRecipe recipe) {
        // Unknown combinations can depend on modifier order, world effects, or a hidden matches override.
        return recipe.getClass() == LiquidStarlightRecipe.class && recipe.getOutputModifiers().size() == 1
                && MODIFIERS.contains(recipe.getOutputModifiers().getFirst().getClass())
                && recipe.consumesInputs() == (recipe.getOutputModifiers().getFirst() instanceof LiquidStarlightOutputDropItem)
                && recipe.getDuration() >= 0 && recipe.getRandomAdditionalDuration() >= 0
                && (long) recipe.getDuration() + recipe.getRandomAdditionalDuration() < Integer.MAX_VALUE
                && recipe.getOtherInputs().size() <= 4
                && recipe.getOtherInputs().stream().distinct().count() == recipe.getOtherInputs().size();
    }

    public static List<RecipeHolder<LiquidStarlightRecipe>> scan(RecipeManager manager) {
        return manager.getAllRecipesFor(RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get()).stream()
                .filter(holder -> supported(holder.value())).sorted(order()).toList();
    }

    public static boolean accepts(net.minecraft.world.level.Level level, boolean primary, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (level == null) return true;
        return scan(level.getRecipeManager()).stream().anyMatch(holder -> primary ? holder.value().getInput().ingredient().test(stack)
                : holder.value().getOtherInputs().stream().anyMatch(input -> input.ingredient().test(stack)));
    }

    public static Optional<Match> find(ServerLevel level, List<ItemStack> inventory) {
        if (inventory.isEmpty() || inventory.getFirst().isEmpty()) return Optional.empty();
        var all = level.getRecipeManager().getAllRecipesFor(RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get());
        // We cannot evaluate an unknown world-input recipe without inventing ItemEntities.
        // Refuse overlapping primary inputs rather than silently bypass its native first winner.
        if (all.stream().anyMatch(holder -> !supported(holder.value())
                && holder.value().getInput().ingredient().test(inventory.getFirst()))) return Optional.empty();
        return all.stream().filter(holder -> supported(holder.value())).sorted(order())
                .map(holder -> allocate(holder, inventory)).flatMap(Optional::stream).findFirst();
    }

    private static Comparator<RecipeHolder<LiquidStarlightRecipe>> order() {
        return Comparator.<RecipeHolder<LiquidStarlightRecipe>>comparingInt(holder -> holder.value().getOtherInputs().size())
                .thenComparing(RecipeHolder::id);
    }

    public static Optional<Match> allocate(RecipeHolder<LiquidStarlightRecipe> holder, List<ItemStack> inventory) {
        var recipe = holder.value();
        if (!supported(recipe) || inventory.isEmpty() || !recipe.getInput().test(inventory.getFirst())) return Optional.empty();
        if (inventory.stream().anyMatch(stack -> !stack.isEmpty() && stack.has(DataComponentsAS.CRYSTAL_ATTRIBUTES) && stack.getCount() != 1)) return Optional.empty();
        var modifier = recipe.getOutputModifiers().getFirst();
        List<Integer> available = new ArrayList<>();
        for (int i = 1; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && !(modifier instanceof LiquidStarlightOutputDropItem drop && stack.is(drop.getResult().getItem()))) available.add(i);
        }
        List<Use> uses = new ArrayList<>();
        uses.add(new Use(0, recipe.getInput().count()));
        // Like splitOtherInputs: one entire source identity belongs to at most one ingredient group.
        for (SizedIngredient ingredient : recipe.getOtherInputs()) {
            int remaining = ingredient.count();
            if (remaining <= 0) return Optional.empty();
            List<Integer> used = new ArrayList<>();
            for (int slot : available) {
                ItemStack stack = inventory.get(slot);
                if (ingredient.ingredient().test(stack)) {
                    int amount = Math.min(remaining, stack.getCount());
                    uses.add(new Use(slot, amount)); used.add(slot); remaining -= amount;
                    if (remaining == 0) break;
                }
            }
            if (remaining != 0) return Optional.empty();
            available.removeAll(used);
        }
        if (!available.isEmpty()) return Optional.empty();
        if (modifier instanceof LiquidStarlightOutputFillLumen) {
            var lumen = inventory.getFirst().getOrDefault(DataComponentsAS.LUMEN, LumenComponent.EMPTY).lumen();
            if (lumen.is(LumenAS.NONE.getKey()) || inventory.subList(1, inventory.size()).stream().noneMatch(stack ->
                    stack.getOrDefault(DataComponentsAS.STORED_LUMEN, StoredLumenComponent.EMPTY).canStoreFromExistingLumen(lumen.value()))) return Optional.empty();
        }
        return Optional.of(new Match(holder, List.copyOf(uses)));
    }

    public static int nativeThreshold(LiquidStarlightRecipe recipe, long nativeSeed) {
        return recipe.getDuration() + RandomSource.create(nativeSeed).nextInt(Math.max(recipe.getRandomAdditionalDuration() + 1, 1));
    }

    public static String signature(RecipeHolder<LiquidStarlightRecipe> holder, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        String definition = canonical(LiquidStarlightRecipe.CODEC.codec().encodeStart(ops, holder.value()).getOrThrow());
        List<SizedIngredient> ingredients = new ArrayList<>();
        ingredients.add(holder.value().getInput()); ingredients.addAll(holder.value().getOtherInputs());
        String expanded = ingredients.stream().map(ingredient -> Arrays.stream(ingredient.ingredient().getItems())
                .map(stack -> canonical(ItemStack.CODEC.encodeStart(ops, stack).getOrThrow())).sorted().collect(Collectors.joining(",", "[", "]")))
                .collect(Collectors.joining("|"));
        String bindings = "";
        if (holder.value().getOutputModifiers().getFirst() instanceof LiquidStarlightOutputBindLumen) {
            var loader = LumenBindingTypeLoader.getInstance();
            bindings = loader.getLumenApplicationMapping(LogicalSide.SERVER).entrySet().stream()
                    .map(entry -> entry.getKey().location() + "=" + entry.getValue()).sorted().collect(Collectors.joining(";"));
            bindings += loader.getBindings(LogicalSide.SERVER).entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .map(entry -> entry.getKey() + "=" + canonical(LumenBindingType.CODEC.encodeStart(ops, entry.getValue()).getOrThrow()))
                    .collect(Collectors.joining(";"));
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("immersion-.51-v1|" + holder.id()
                    + "|" + definition + "|" + expanded + "|" + bindings).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static String canonical(JsonElement value) {
        if (value.isJsonObject()) return value.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> new JsonPrimitive(entry.getKey()) + ":" + canonical(entry.getValue())).collect(Collectors.joining(",", "{", "}"));
        if (value.isJsonArray()) { List<String> values = new ArrayList<>(); for (JsonElement entry : value.getAsJsonArray()) values.add(canonical(entry)); return String.join(",", values).transform(s -> "[" + s + "]"); }
        return value.toString();
    }

    public record Use(int slot, int amount) { }
    public record Match(RecipeHolder<LiquidStarlightRecipe> holder, List<Use> uses) { }
    public record Entry(RecipeHolder<LiquidStarlightRecipe> holder) { }
}
