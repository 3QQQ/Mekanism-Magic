package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.drop.FocalCombineRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenCrystallizationRecipe;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenGenerationRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormCrystalCluster;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormGemCrystalCluster;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Read-only displays; never calls a side-effecting assemble/createOutput as a preview. */
public final class AstralAdvancedRecipeCatalog {
    private AstralAdvancedRecipeCatalog() { }
    public record Entry(AstralAdvancedMachineKind kind, ResourceLocation id, List<List<ItemStack>> inputs,
                        List<ItemStack> outputs, List<FluidStack> fluids, List<LumenStack> lumenInputs,
                        List<LumenStack> lumenOutputs, List<Component> notes, boolean dynamic) { }
    private static List<ItemStack> ingredient(Ingredient input) { return Arrays.stream(input.getItems()).map(ItemStack::copy).toList(); }
    private static Component duration(int ticks) { return Component.translatable("jei.mekanism_magic.astral_advanced.duration", ticks); }
    public static List<Entry> scan(AstralAdvancedMachineKind kind, RecipeManager manager) {
        List<Entry> entries = new ArrayList<>();
        switch (kind.family) {
            case ALTAR -> {
                for (var holder : manager.getAllRecipesFor(RecipeTypesAS.ALTAR_CRAFTING_TYPE.get())) {
                    var recipe = holder.value(); if (recipe.getClass() != AltarRecipe.class || recipe.getRequiredType().ordinal() > kind.tier) continue;
                    List<List<ItemStack>> inputs = new ArrayList<>();
                    for (var input : recipe.getGrid().getInputs()) if (!input.isEmpty()) inputs.add(input.getItems().map(ItemStack::copy).toList());
                    for (var input : recipe.getGrid().getRelayInputs()) if (!input.isEmpty()) inputs.add(input.getItems().map(ItemStack::copy).toList());
                    for (var input : recipe.getRequiredAdditionalInputs()) inputs.add(Arrays.stream(input.ingredient().getItems()).map(stack -> stack.copyWithCount(input.count())).toList());
                    boolean dynamic = !recipe.getOutputModifiers().isEmpty();
                    entries.add(new Entry(kind, holder.id(), inputs, dynamic ? List.of() : recipe.getOutputs(), recipe.getRequiredFluid(),
                            recipe.getRequiredLumen(), List.of(), List.of(duration(recipe.getDuration())), dynamic));
                }
            }
            case COMBINATION -> {
                for (var holder : manager.getAllRecipesFor(RecipeTypesAS.FOCAL_COMBINE_TYPE.get())) {
                    var recipe = holder.value(); if (recipe.getClass() != FocalCombineRecipe.class) continue;
                    entries.add(new Entry(kind, holder.id(), recipe.getInputs().stream().map(AstralAdvancedRecipeCatalog::ingredient).toList(),
                            recipe.getOutputs(), List.of(), List.of(), List.of(), List.of(duration(recipe.getDuration())), false));
                }
            }
            case TRANSMUTATION -> {
                for (var holder : manager.getAllRecipesFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get())) {
                    var recipe = holder.value(); if (recipe.getClass() != FocalTransmutationRecipe.class) continue;
                    entries.add(new Entry(kind, holder.id(), List.of(ingredient(recipe.getInputDisplay())), recipe.getOutputForDisplay(),
                            List.of(), List.of(), List.of(), List.of(duration(recipe.getDuration()), Component.translatable("jei.mekanism_magic.astral_advanced.world_predicate")), true));
                }
            }
            case GENERATION, ALCHEMY -> {
                for (var holder : manager.getAllRecipesFor(RecipeTypesAS.LUMEN_GENERATION_TYPE.get())) {
                    var recipe = holder.value(); if (recipe.getClass() != LumenGenerationRecipe.class
                            || kind.family == AstralAdvancedMachineKind.Family.GENERATION && !recipe.getLumenCombinationInputs().isEmpty()) continue;
                    var lumenInputs = recipe.getLumenCombinationInputs().entrySet().stream().map(e -> e.getKey().stack(e.getValue())).toList();
                    entries.add(new Entry(kind, holder.id(), List.of(ingredient(recipe.getInput())), List.of(), List.of(FluidsAS.LIQUID_STARLIGHT.stack(2)),
                            lumenInputs, List.of(recipe.getProducedLumen().stack(recipe.getProducedLumenAmount())), List.of(Component.translatable("jei.mekanism_magic.astral_advanced.lumen_generation")), true));
                }
            }
            case CRYSTALLIZATION -> {
                for (var holder : manager.getAllRecipesFor(RecipeTypesAS.LUMEN_CRYSTALLIZATION_TYPE.get())) {
                    var recipe = holder.value(); if (recipe.getClass() != LumenCrystallizationRecipe.class) continue;
                    ItemStack crystal = ItemsAS.LUMEN_CRYSTAL.toStack(); LumenComponent.of(recipe.getLumenToCrystallize()).ifPresent(cmp -> crystal.set(DataComponentsAS.LUMEN, cmp));
                    entries.add(new Entry(kind, holder.id(), List.of(ingredient(recipe.getInput())), List.of(crystal), List.of(FluidsAS.LIQUID_STARLIGHT.stack(4)),
                            List.of(recipe.getLumenToCrystallize().stack(recipe.getLumenConsumedPerOperation())), List.of(), List.of(Component.translatable("jei.mekanism_magic.astral_advanced.crystallization")), true));
                }
            }
            case CELESTIAL, GEM -> {
                for (var holder : AstralImmersionRecipeBridge.scan(manager)) {
                    var recipe = holder.value(); var modifier = recipe.getOutputModifiers().getFirst();
                    if (kind.family == AstralAdvancedMachineKind.Family.CELESTIAL ? modifier.getClass() != LiquidStarlightOutputFormCrystalCluster.class
                            : modifier.getClass() != LiquidStarlightOutputFormGemCrystalCluster.class) continue;
                    List<List<ItemStack>> inputs = new ArrayList<>();
                    inputs.add(Arrays.stream(recipe.getInput().ingredient().getItems()).map(s -> s.copyWithCount(recipe.getInput().count())).toList());
                    for (var input : recipe.getOtherInputs()) inputs.add(Arrays.stream(input.ingredient().getItems()).map(s -> s.copyWithCount(input.count())).toList());
                    entries.add(new Entry(kind, holder.id(), inputs, List.of(), List.of(FluidsAS.LIQUID_STARLIGHT.stack(1000)),
                            List.of(), List.of(), List.of(Component.translatable("jei.mekanism_magic.astral_advanced.cultivation")), true));
                }
            }
            case ATTUNEMENT -> entries.add(new Entry(kind, ResourceLocation.parse("astralsorcery:item_attunement"),
                    List.of(ingredient(Ingredient.of(TagsAS.Items.FUNCTIONAL_ATTUNEABLE_ITEM))), List.of(), List.of(), List.of(), List.of(),
                    List.of(duration(500), Component.translatable("jei.mekanism_magic.astral_advanced.attunement")), true));
            case CHISELING -> {
                entries.add(builtin(kind, "starmetal", List.of(ItemsAS.STARMETAL_INGOT.toStack()), List.of(ItemsAS.STARDUST.toStack())));
                entries.add(builtin(kind, "crystal", List.of(ItemsAS.ROCK_CRYSTAL.toStack(), ItemsAS.CELESTIAL_CRYSTAL.toStack()), List.of()));
                entries.add(builtin(kind, "artifact", List.of(ItemsAS.ARTIFACT.toStack()), List.of()));
            }
            case TREE -> entries.add(builtin(kind, "tree", ingredient(Ingredient.of(ItemTags.SAPLINGS)), List.of()));
        }
        return entries.stream().sorted(Comparator.comparing(Entry::id)).toList();
    }
    private static Entry builtin(AstralAdvancedMachineKind kind, String id, List<ItemStack> inputs, List<ItemStack> outputs) {
        return new Entry(kind, ResourceLocation.fromNamespaceAndPath("mekanism_magic", "advanced/" + id), List.of(inputs), outputs,
                List.of(), List.of(), List.of(), List.of(Component.translatable("jei.mekanism_magic.astral_advanced.dynamic")), true);
    }
}
