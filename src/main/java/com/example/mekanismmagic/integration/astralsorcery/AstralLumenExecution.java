package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenCrystallizationRecipe;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenGenerationRecipe;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.RecipeFinder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** .51 native 20-tick generation and per-world-tick crystallizer maintenance over the one real inventory. */
public final class AstralLumenExecution {
    private AstralLumenExecution() { }
    public static RecipeHolder<LumenGenerationRecipe> generationRecipe(AstralAdvancedMachineBlockEntity machine) {
        if (machine.server() == null) return null;
        var type = AstralLumenBuffer.resolve(machine.selectedLumenId()); if (type == null) return null;
        var found = RecipeFinder.of(machine.server()).findLumenGenerationRecipe(machine.stack(0), type,
                machine.kind().family == AstralAdvancedMachineKind.Family.ALCHEMY).orElse(null);
        if (found == null || found.value().getClass() != LumenGenerationRecipe.class) return null;
        var recipe = found.value();
        if (recipe.getProducedLumenAmount() <= 0 || !Float.isFinite(recipe.getProductionAttemptMultiplier())
                || recipe.getProductionAttemptMultiplier() < 0 || !Float.isFinite(recipe.getAttemptStarlightConsumption())
                || recipe.getAttemptStarlightConsumption() < 0 || !Float.isFinite(recipe.getCatalystShatterMultiplier())
                || recipe.getCatalystShatterMultiplier() < 0 || recipe.getLumenCombinationInputs().containsKey(type)
                || recipe.getLumenCombinationInputs().values().stream().anyMatch(value -> value <= 0)) return null;
        return found;
    }
    public static Set<ResourceLocation> inputTypes(AstralAdvancedMachineBlockEntity machine) {
        if (machine.kind().family == AstralAdvancedMachineKind.Family.ALCHEMY) {
            var recipe = generationRecipe(machine); return recipe == null ? Set.of() : recipe.value().getLumenCombinationInputs().keySet().stream()
                    .map(AstralLumenBuffer::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
        if (machine.kind().family == AstralAdvancedMachineKind.Family.CRYSTALLIZATION) {
            var recipe = crystallizationRecipe(machine);
            return recipe == null ? Set.of() : Set.of(AstralLumenBuffer.id(recipe.value().getLumenToCrystallize()));
        }
        return Set.of();
    }
    public static boolean generation(AstralAdvancedMachineBlockEntity machine) {
        var tank = machine.tank(0); ItemStack catalyst = machine.stack(0);
        if (catalyst.isEmpty()) { machine.status(Status.IDLE); return false; }
        if (catalyst.getCount() != 1) { machine.status(Status.NO_RECIPE); return false; }
        if (tank == null || tank.getFluid().getFluid() != FluidsAS.LIQUID_STARLIGHT.getSource().get() || tank.isEmpty()) {
            machine.status(Status.NO_FLUID); return false;
        }
        var holder = generationRecipe(machine);
        if (holder == null) { machine.status(Status.NO_RECIPE); return false; }
        long revision = machine.inputRevision();
        if (!machine.payWork()) return false;
        if (machine.inputRevision() != revision) { machine.refundWork(); machine.status(Status.INPUT_CHANGED); return false; }
        machine.status(Status.PROCESSING); machine.progress((int)(machine.server().getGameTime() % 20), 20);
        if (machine.server().getGameTime() % 20 != 0) return true;
        if (!machine.allowStart(holder.id())) { machine.refundWork(); return false; }
        var recipe = holder.value(); var random = machine.random();
        int capacity = machine.lumen().getCapacity(recipe.getProducedLumen()); int current = machine.lumen().amount(recipe.getProducedLumen());
        int segment = capacity / 8; int centerDistance = Math.abs(capacity / 2 - current);
        float chance = recipe.getProductionAttemptMultiplier();
        if (centerDistance > segment) {
            int maxDistance = capacity / 2 - segment, distance = Math.min(centerDistance - segment, maxDistance);
            chance *= Mth.clamp(1F - distance / (float)maxDistance, .05F, .8F);
        }
        int attempts = Math.max(0, MiscUtil.roundChanced(chance * .5F, random));
        int fillable = Math.min(attempts, (capacity - current) / recipe.getProducedLumenAmount());
        for (var input : recipe.getLumenCombinationInputs().entrySet()) fillable = Math.min(fillable, machine.lumen().amount(input.getKey()) / input.getValue());
        Map<Lumen, Integer> debits = new LinkedHashMap<>(), credits = new LinkedHashMap<>();
        if (fillable > 0) {
            for (var input : recipe.getLumenCombinationInputs().entrySet()) debits.put(input.getKey(), Math.multiplyExact(input.getValue(), fillable));
            credits.put(recipe.getProducedLumen(), Math.multiplyExact(recipe.getProducedLumenAmount(), fillable));
        }
        int consumed = Math.max(attempts > 0 ? 1 : 0,
                Mth.ceil(Math.max(2, attempts) * recipe.getAttemptStarlightConsumption()));
        consumed = Math.min(consumed, tank.getFluidAmount());
        Map<Integer, ItemStack> replacements = new LinkedHashMap<>();
        if (recipe.getCatalystShatterMultiplier() > 0 && random.nextInt(Math.max(1, Mth.ceil(1500F / recipe.getCatalystShatterMultiplier()))) == 0)
            replacements.put(0, ItemStack.EMPTY);
        CompoundTag next = machine.process().copy(); next.putString("selected_lumen", machine.selectedLumenId().toString());
        var owner = machine.boundOperatorId();
        if (fillable > 0 && owner != null) {
            ListTag discoveries = next.getList("lumen_discoveries", Tag.TAG_COMPOUND).copy();
            var typeId = AstralLumenBuffer.id(recipe.getProducedLumen());
            boolean alreadyQueued = discoveries.stream().anyMatch(value -> {
                var receipt = (CompoundTag)value;
                return receipt.hasUUID("operator") && receipt.getUUID("operator").equals(owner)
                        && receipt.getString("type").equals(typeId.toString());
            });
            if (!alreadyQueued) {
                var receipt = new CompoundTag(); receipt.putUUID("operator", owner); receipt.putString("type", typeId.toString());
                discoveries.add(receipt);
            }
            next.put("lumen_discoveries", discoveries);
        }
        boolean committed = machine.commit(replacements, List.of(), debits, credits,
                consumed > 0 ? Map.of(0, consumed) : Map.of(), next);
        if (!committed) { machine.refundWork(); machine.status(Status.INPUT_CHANGED); }
        return committed;
    }
    public static RecipeHolder<LumenCrystallizationRecipe> crystallizationRecipe(AstralAdvancedMachineBlockEntity machine) {
        if (machine.server() == null) return null;
        if (machine.process().contains("cluster_lumen")) {
            var lumen = AstralLumenBuffer.resolve(ResourceLocation.tryParse(machine.process().getString("cluster_lumen")));
            if (lumen == null) return null;
            var savedId = ResourceLocation.tryParse(machine.process().getString("cluster_recipe"));
            var found = savedId == null ? RecipeFinder.of(machine.server()).findCrystallizationRecipe(lumen).orElse(null)
                    : machine.server().getRecipeManager().getAllRecipesFor(RecipeTypesAS.LUMEN_CRYSTALLIZATION_TYPE.get()).stream()
                    .filter(holder -> holder.id().equals(savedId)).findFirst().orElse(null);
            return found != null && found.value().getClass() == LumenCrystallizationRecipe.class ? found : null;
        }
        var found = RecipeFinder.of(machine.server()).findCrystallizationRecipe(machine.stack(0)).orElse(null);
        return found != null && found.value().getClass() == LumenCrystallizationRecipe.class ? found : null;
    }
    public static boolean crystallization(AstralAdvancedMachineBlockEntity machine) {
        var holder = crystallizationRecipe(machine);
        if (holder == null) { machine.status(machine.stack(0).isEmpty() ? Status.IDLE : Status.NO_RECIPE); return false; }
        var recipe = holder.value(); CompoundTag state = machine.process();
        CompoundTag definition = (CompoundTag)LumenCrystallizationRecipe.CODEC.codec()
                .encodeStart(RegistryOps.create(NbtOps.INSTANCE, machine.server().registryAccess()), recipe).getOrThrow();
        if (state.contains("cluster_definition") && !state.getCompound("cluster_definition").equals(definition)) { machine.status(Status.INPUT_CHANGED); return false; }
        Lumen type = recipe.getLumenToCrystallize(); boolean formed = state.contains("cluster_lumen");
        int stage = Math.clamp(state.getInt("cluster_stage"), 0, 4);
        boolean requested = state.getBoolean("harvest_requested");
        if (formed && (requested || stage == 4 && !machine.manualHarvest())) {
            if (!machine.hasOutputSpace()) { machine.status(Status.OUTPUT_FULL); return false; }
            ItemStack result = ItemsAS.LUMEN_CRYSTAL.toStack(); LumenComponent.of(type).ifPresent(cmp -> result.set(DataComponentsAS.LUMEN, cmp));
            CompoundTag next = state.copy(); next.remove("harvest_requested");
            if (stage > 0) next.putInt("cluster_stage", stage - 1);
            else { next.remove("cluster_stage"); next.remove("cluster_lumen"); next.remove("cluster_definition"); next.remove("cluster_recipe"); }
            machine.progress(stage, 4); machine.status(Status.READY);
            return machine.commit(Map.of(), List.of(result), Map.of(), Map.of(), Map.of(), next);
        }
        if (formed && stage >= 4) { machine.status(Status.READY); machine.progress(4, 4); return false; }
        if (formed && !machine.stack(0).isEmpty()) { machine.status(Status.INPUT_CHANGED); return false; }
        if (!formed && machine.stack(0).getCount() != 1) { machine.status(Status.NO_RECIPE); return false; }
        var tank = machine.tank(0); int liquidCost = formed ? 2 : 4;
        if (tank == null || tank.getFluid().getFluid() != FluidsAS.LIQUID_STARLIGHT.getSource().get() || tank.getFluidAmount() < liquidCost) { machine.status(Status.NO_FLUID); return false; }
        int stored = machine.lumen().amount(type);
        if (stored < 2) { machine.status(Status.NO_LUMEN); return false; }
        long revision = machine.inputRevision(); if (!machine.payWork()) return false;
        if (revision != machine.inputRevision()) { machine.refundWork(); machine.status(Status.INPUT_CHANGED); return false; }
        if (!machine.allowStart(holder.id())) { machine.refundWork(); return false; }
        var random = machine.random(); CompoundTag next = state.copy();
        Map<Integer, ItemStack> replacements = new LinkedHashMap<>(); Map<Lumen, Integer> debits = new LinkedHashMap<>();
        Map<Integer, Integer> fluidDebits = new LinkedHashMap<>();
        if (machine.server().getGameTime() % 20 == 0) { debits.put(type, 2); fluidDebits.put(0, liquidCost); }
        boolean shattered = !machine.stack(0).isEmpty() && recipe.getCatalystShatterMultiplier() > 0
                && random.nextInt(Math.max(1, Mth.ceil(1200F / recipe.getCatalystShatterMultiplier()))) == 0;
        if (shattered) { replacements.put(0, ItemStack.EMPTY); }
        else if (stored >= recipe.getLumenConsumedPerOperation() + 100 && random.nextInt(formed ? 6000 : 1200) == 0) {
            if (!formed) replacements.put(0, ItemStack.EMPTY);
            next.putString("cluster_lumen", AstralLumenBuffer.id(type).toString()); next.put("cluster_definition", definition);
            next.putString("cluster_recipe", holder.id().toString());
            next.putInt("cluster_stage", formed ? stage + 1 : 0);
            debits.merge(type, recipe.getLumenConsumedPerOperation(), Integer::sum);
        }
        machine.status(Status.GROWING); machine.progress(stage, 4);
        if (replacements.isEmpty() && debits.isEmpty() && fluidDebits.isEmpty() && next.equals(state)) return true;
        boolean committed = machine.commit(replacements, List.of(), debits, Map.of(), fluidDebits, next);
        if (!committed) { machine.refundWork(); machine.status(Status.INPUT_CHANGED); }
        return committed;
    }
}
