package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.item.block.CelestialCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.item.block.GemCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.item.tool.CrystalToolItem;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormCrystalCluster;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormGemCrystalCluster;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Survival-acquired formation inputs, internal catalyst and optional delayed harvest; no hidden cluster block. */
public final class AstralCultivationExecution {
    private AstralCultivationExecution() { }
    private static boolean gem(AstralAdvancedMachineBlockEntity m) { return m.kind().family == AstralAdvancedMachineKind.Family.GEM; }
    public static boolean tick(AstralAdvancedMachineBlockEntity m) {
        if (m.process().contains("crop")) return grow(m);
        return form(m);
    }
    private static boolean form(AstralAdvancedMachineBlockEntity m) {
        var inputs = java.util.stream.IntStream.range(0, 5).mapToObj(m::stack).toList();
        ItemStack primary = inputs.getFirst();
        if (primary.isEmpty()) { m.status(Status.IDLE); return false; }
        if (primary.getItem() instanceof CelestialCrystalClusterBlockItem && !gem(m)
                || primary.getItem() instanceof GemCrystalClusterBlockItem && gem(m)) {
            if (primary.getCount() != 1 || inputs.subList(1, 5).stream().anyMatch(s -> !s.isEmpty())) { m.status(Status.NO_RECIPE); return false; }
            CompoundTag crop = new CompoundTag(); crop.putBoolean("gem", gem(m));
            if (gem(m)) crop.putString("gem_stage", GemCrystalClusterBlockItem.getStage(primary).name());
            else {
                ItemStack crystal = ItemsAS.CELESTIAL_CRYSTAL.toStack();
                crystal.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, primary.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty()));
                crop.put("crystal", crystal.save(m.server().registryAccess())); crop.putInt("stage", CelestialCrystalClusterBlockItem.getStage(primary));
            }
            var next = m.process().copy(); next.put("crop", crop);
            return m.commit(Map.of(0, ItemStack.EMPTY), List.of(), Map.of(), Map.of(), Map.of(), next);
        }
        var found = AstralImmersionRecipeBridge.find(m.server(), inputs);
        if (found.isEmpty()) { m.status(Status.NO_RECIPE); return false; }
        var match = found.get(); var recipe = match.holder().value();
        var modifier = recipe.getOutputModifiers().getFirst();
        if (gem(m) ? modifier.getClass() != LiquidStarlightOutputFormGemCrystalCluster.class : modifier.getClass() != LiquidStarlightOutputFormCrystalCluster.class) { m.status(Status.NO_RECIPE); return false; }
        var tank = m.tank(0);
        if (tank.getFluid().getFluid() != FluidsAS.LIQUID_STARLIGHT.getSource().get() || tank.getFluidAmount() < 1000) { m.status(Status.NO_FLUID); return false; }
        String signature = AstralImmersionRecipeBridge.signature(match.holder(), m.server().registryAccess());
        var state = m.process();
        if (!signature.equals(state.getString("formation_signature")) || !sameInputs(state, inputs, m)) {
            var event = new RecipeEvent.LiquidStarlight.Start(match.holder()); long revision = m.inputRevision();
            NeoForge.EVENT_BUS.post(event);
            if (!m.mayWork() || revision != m.inputRevision()) { m.status(Status.INPUT_CHANGED); return false; }
            if (event.isCanceled()) { m.status(Status.CANCELED); return false; }
            CompoundTag next = state.copy(); next.putString("formation_signature", signature);
            ListTag stacks = new ListTag(); for (var stack : inputs) stacks.add(stack.saveOptional(m.server().registryAccess())); next.put("formation_inputs", stacks);
            m.state(next); m.progress(0, AstralImmersionRecipeBridge.nativeThreshold(recipe, m.random().nextLong()) + 1);
        }
        long revision = m.inputRevision(); if (!m.payWork()) return false;
        if (revision != m.inputRevision()) { m.refundWork(); m.status(Status.INPUT_CHANGED); return false; }
        int progress = m.getProgress() + 1; m.progress(progress, m.getProgressRequired()); m.status(Status.PROCESSING);
        if (progress < m.getProgressRequired()) return true;
        var resolved = AstralImmersionExecution.resolve(match, inputs, m.random());
        if (!m.mayWork() || m.inputRevision() != revision || resolved.cluster() == null) { m.refundWork(); return false; }
        CompoundTag next = m.process().copy(); next.remove("formation_signature"); next.remove("formation_inputs");
        next.put("crop", resolved.cluster().save(m.server().registryAccess()));
        next.putString("liquid_end_id", match.holder().id().toString());
        next.put("liquid_end_definition", LiquidStarlightRecipe.CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), recipe).getOrThrow());
        Map<Integer, ItemStack> replacements = new LinkedHashMap<>();
        for (var use : match.uses()) {
            var stack = replacements.getOrDefault(use.slot(), m.stack(use.slot())).copy(); stack.shrink(use.amount()); replacements.put(use.slot(), stack);
        }
        boolean committed = m.commit(replacements, List.of(), Map.of(), Map.of(), recipe.consumesLiquid() ? Map.of(0, 1000) : Map.of(), next);
        if (!committed) m.refundWork(); return committed;
    }
    private static boolean sameInputs(CompoundTag state, List<ItemStack> inputs, AstralAdvancedMachineBlockEntity m) {
        var stacks = state.getList("formation_inputs", Tag.TAG_COMPOUND); if (stacks.size() != inputs.size()) return false;
        for (int i = 0; i < inputs.size(); i++) if (!ItemStack.matches(inputs.get(i), ItemStack.parseOptional(m.server().registryAccess(), stacks.getCompound(i)))) return false;
        return true;
    }
    private static boolean grow(AstralAdvancedMachineBlockEntity m) {
        var state = m.process(); CompoundTag crop = state.getCompound("crop").copy();
        int stage = gem(m) ? gemStage(crop).getGrowthStage() : Math.clamp(crop.getInt("stage"), 0, 4);
        int maximum = gem(m) ? 2 : 4; boolean mature = stage >= maximum;
        m.progress(stage, maximum);
        if (state.getBoolean("harvest_requested") || mature && !m.manualHarvest()) {
            if (!m.hasOutputSpace()) { m.status(Status.OUTPUT_FULL); return false; }
            List<ItemStack> outputs = harvest(m, crop, stage);
            CompoundTag next = state.copy(); next.remove("crop"); next.remove("harvest_requested");
            m.status(Status.READY); return m.commit(Map.of(), outputs, Map.of(), Map.of(), Map.of(), next);
        }
        if (!AstralImmersionExecution.Cluster.seesSky(m.server(), m.getBlockPos()) && !mature) { m.status(Status.NO_SKY); return false; }
        long revision = m.inputRevision(); if (!m.payWork()) return false;
        if (revision != m.inputRevision()) { m.refundWork(); m.status(Status.INPUT_CHANGED); return false; }
        var random = m.random(); Map<Integer, ItemStack> replacements = new LinkedHashMap<>(); List<ItemStack> outputs = new ArrayList<>();
        if (gem(m)) {
            GrowthStageType current = gemStage(crop);
            if (current.getGrowthStage() < 2) {
                int chance = Math.max(1, (int)(12000 * (1 - .3F * DayTimeHelper.getCurrentDaytimeDistribution(m.server()))));
                if (random.nextInt(chance) == 0) current = current.grow(m.server());
            } else if (random.nextInt(7200) == 0) current = current.shrink();
            crop.putString("gem_stage", current.name());
        } else {
            List<Float> multipliers = new ArrayList<>(); multipliers.add(1F);
            for (var packet : m.receivedPackets()) if (packet.amount() > 0 && Float.isFinite(packet.amount())) multipliers.add(1F / packet.amount());
            for (float multiplier : multipliers) {
                float chance = 18000;
                if (m.stack(44).is(BlocksAS.STARMETAL_ORE.asItem()) && !replacements.containsKey(44)) {
                    chance /= 2;
                    if (random.nextInt(24000) == 0) { ItemStack ore = m.stack(44); ore.shrink(1); replacements.put(44, ore); outputs.add(new ItemStack(Items.IRON_ORE)); }
                }
                chance *= 1 - .4F * DayTimeHelper.getCurrentDaytimeDistribution(m.server()); chance *= multiplier;
                if (stage < 4 && random.nextInt(Math.max(1, Mth.ceil(chance))) == 0) stage++;
            }
            crop.putInt("stage", stage);
        }
        CompoundTag next = state.copy(); next.put("crop", crop); m.status(Status.GROWING);
        if (next.equals(state) && replacements.isEmpty()) return true;
        boolean committed = m.commit(replacements, outputs, Map.of(), Map.of(), Map.of(), next); if (!committed) m.refundWork(); return committed;
    }
    private static GrowthStageType gemStage(CompoundTag crop) {
        try { return GrowthStageType.valueOf(crop.getString("gem_stage")); } catch (IllegalArgumentException invalid) { return GrowthStageType.STAGE_0; }
    }
    private static List<ItemStack> harvest(AstralAdvancedMachineBlockEntity m, CompoundTag crop, int stage) {
        if (gem(m)) {
            if (stage < 2) return List.of();
            ItemStack result = switch (gemStage(crop)) { case STAGE_2_DAY -> ItemsAS.DYNAMISM_GEM_DAY.toStack(); case STAGE_2_NIGHT -> ItemsAS.DYNAMISM_GEM_NIGHT.toStack(); default -> ItemsAS.DYNAMISM_GEM_SKY.toStack(); };
            DynamismGemModifierHelper.rollGem(result); return List.of(result);
        }
        if (stage == 0) return List.of();
        ItemStack dust = ItemsAS.STARDUST.toStack().copyWithCount(stage == 1 ? 1 : stage == 4 ? 2 : 1 + m.random().nextInt(2));
        if (stage < 4) return List.of(dust);
        ItemStack crystal = ItemStack.parseOptional(m.server().registryAccess(), crop.getCompound("crystal")); CrystalToolItem.updateModifiers(crystal);
        return crystal.isEmpty() ? List.of(dust) : List.of(crystal, dust);
    }
}
