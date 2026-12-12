package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.sammy.malum.common.recipe.SpiritInfusionRecipe;
import com.sammy.malum.common.recipe.RuneworkingRecipe;
import com.sammy.malum.common.recipe.spirit_repair.SpiritRepairRecipe;
import com.sammy.malum.core.systems.recipe.SpiritIngredient;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/** The only Malum/Lodestone class linkage; loaded only after exact-version and optional-content gates. */
public final class Malum182Bridge {
    static final String REPAIR_FALLBACK_PREFIX = "malum_repair_fallback/";
    public record ReadResult(List<MalumInfusionRecipe> recipes, List<String> skipped) {
        public ReadResult { recipes = List.copyOf(recipes); skipped = List.copyOf(skipped); }
    }
    public record RunicReadResult(List<MalumRunicRecipe> recipes, List<String> skipped) {
        public RunicReadResult { recipes = List.copyOf(recipes); skipped = List.copyOf(skipped); }
    }
    public record RepairReadResult(List<MalumRepairRecipe> recipes, List<String> skipped) {
        public RepairReadResult { recipes = List.copyOf(recipes); skipped = List.copyOf(skipped); }
    }

    private Malum182Bridge() { }

    public static ReadResult read(RecipeManager manager, HolderLookup.Provider registries) {
        List<MalumInfusionRecipe> recipes = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(MalumRecipeTypes.SPIRIT_INFUSION.get())) {
            SpiritInfusionRecipe recipe = holder.value();
            // A subclass may add constraints/side effects not present in the audited 1.8.2 recipe.
            if (recipe.getClass() != SpiritInfusionRecipe.class) {
                skipped.add(holder.id() + ": unaudited recipe subclass " + recipe.getClass().getName());
                continue;
            }
            if (recipe.extraInputs.size() + recipe.spirits.size() > 15 || recipe.result.isEmpty()
                    || recipe.result.getCount() > recipe.result.getMaxStackSize()) {
                skipped.add(holder.id() + ": exceeds chamber input/output capacity");
                continue;
            }
            JsonElement encoded = SpiritInfusionRecipe.CODEC.codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), recipe)
                    .getOrThrow(message -> new IllegalStateException("Cannot sign Malum recipe " + holder.id() + ": " + message));
            List<MalumInfusionRecipe.Demand> extras = recipe.extraInputs.stream().map(Malum182Bridge::demand).toList();
            List<MalumInfusionRecipe.Demand> spirits = recipe.spirits.stream().map(Malum182Bridge::spiritDemand).toList();
            recipes.add(new MalumInfusionRecipe(holder.id(), signature(encoded.toString()), demand(recipe.input), extras,
                    spirits, recipe.result, recipe.carryOverComponentData, recipe::getOutput));
        }
        recipes.sort(Comparator.comparing(recipe -> recipe.id().toString()));
        return new ReadResult(recipes, skipped);
    }

    public static RunicReadResult readRuneworking(RecipeManager manager, HolderLookup.Provider registries) {
        List<MalumRunicRecipe> recipes = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(MalumRecipeTypes.RUNEWORKING.get())) {
            RuneworkingRecipe source = holder.value();
            if (source.getClass() != RuneworkingRecipe.class || source.output.isEmpty()
                    || source.output.getCount() > source.output.getMaxStackSize()) {
                skipped.add(holder.id() + ": unaudited runeworking class or invalid output");
                continue;
            }
            String signed = signature(RuneworkingRecipe.CODEC.codec().encodeStart(
                    RegistryOps.create(JsonOps.INSTANCE, registries), source).getOrThrow().toString());
            recipes.add(new MalumRunicRecipe(holder.id(), signed, demand(source.input), demand(source.secondaryInput), source.output));
        }
        recipes.sort(Comparator.comparing(recipe -> recipe.id().toString()));
        return new RunicReadResult(recipes, skipped);
    }

    public static RepairReadResult readRepairs(RecipeManager manager, HolderLookup.Provider registries) {
        List<MalumRepairRecipe> recipes = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (var holder : manager.getAllRecipesFor(MalumRecipeTypes.SPIRIT_REPAIR.get())) {
            ResourceLocation id = holder.id();
            if (id.getNamespace().equals(MekanismMagic.MOD_ID) && id.getPath().startsWith(REPAIR_FALLBACK_PREFIX)) {
                id = ResourceLocation.fromNamespaceAndPath("malum", id.getPath().substring(REPAIR_FALLBACK_PREFIX.length()));
                // A working upstream or datapack recipe stays authoritative.
                if (manager.byKey(id).isPresent()) continue;
            }
            SpiritRepairRecipe source = holder.value();
            if (source.getClass() != SpiritRepairRecipe.class || source.spirits.size() + 1 > 15
                    || !Float.isFinite(source.repairEfficiency)) {
                skipped.add(holder.id() + ": unaudited repair class or unsupported repair parameters");
                continue;
            }
            String signed = signature(SpiritRepairRecipe.CODEC.codec().encodeStart(
                    RegistryOps.create(JsonOps.INSTANCE, registries), source).getOrThrow().toString());
            recipes.add(new MalumRepairRecipe(id, signed, demand(source.repairMaterial),
                    source.spirits.stream().map(Malum182Bridge::spiritDemand).toList(),
                    stack -> source.isValidItemForRepair(stack.getItem()), source::getResultItem,
                    source.validItems.stream().map(item -> item.value().getDefaultInstance()).toList()));
        }
        recipes.sort(Comparator.comparing(recipe -> recipe.id().toString()));
        return new RepairReadResult(recipes, skipped);
    }

    private static MalumInfusionRecipe.Demand spiritDemand(SpiritIngredient spirit) {
        var shard = spirit.getSpirit().getSpiritShard();
        // Quantity belongs to the allocator, never the native count-sensitive SpiritIngredient.test.
        return new MalumInfusionRecipe.Demand(Ingredient.of(shard), spirit.count(), stack -> stack.is(shard));
    }

    private static MalumInfusionRecipe.Demand demand(SizedIngredient input) {
        return new MalumInfusionRecipe.Demand(input.ingredient(), input.count(), input.ingredient()::test);
    }

    private static String signature(String json) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
