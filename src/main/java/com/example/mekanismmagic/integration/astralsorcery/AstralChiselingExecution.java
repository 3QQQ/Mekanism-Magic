package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.item.ArtifactItem;
import hellfirepvp.astralsorcery.common.item.crystal.AttunedCelestialCrystalItem;
import hellfirepvp.astralsorcery.common.item.crystal.AttunedRockCrystalItem;
import hellfirepvp.astralsorcery.common.item.crystal.CelestialCrystalItem;
import hellfirepvp.astralsorcery.common.item.crystal.RockCrystalItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Collections;

/** Native chisel attack algorithms over actual inventory items; no temporary item entity or fake player. */
public final class AstralChiselingExecution {
    // A mechanical stroke is the addon timing/cost adaptation; native attacks have no recipe duration.
    public static final int STROKE_TICKS = 20;
    private static final int TOOL_RULES = 1;
    private static final Set<Class<?>> CRYSTAL_CLASSES = Set.of(RockCrystalItem.class, CelestialCrystalItem.class,
            AttunedRockCrystalItem.class, AttunedCelestialCrystalItem.class);
    private static final Map<AstralAdvancedMachineBlockEntity, Binding> BINDINGS = Collections.synchronizedMap(new WeakHashMap<>());
    private record Binding(long loadGeneration, long materialRevision) { }
    private AstralChiselingExecution() { }

    public enum Mode { STARMETAL, CRYSTAL, ARTIFACT, NONE }
    public record AttackResult(ItemStack remaining, List<ItemStack> outputs, int toolDamage) {
        public AttackResult {
            remaining = remaining.copy(); outputs = outputs.stream().map(ItemStack::copy).toList();
        }
    }
    public static Mode mode(ItemStack input) {
        if (input.isEmpty()) return Mode.NONE;
        if (input.is(ItemsAS.STARMETAL_INGOT)) return Mode.STARMETAL;
        if (CRYSTAL_CLASSES.contains(input.getItem().getClass()) && input.getCount() == 1
                && !input.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty()).isEmpty())
            return Mode.CRYSTAL;
        if (input.is(ItemsAS.ARTIFACT) && input.getCount() == 1 && input.has(DataComponentsAS.ARTIFACT)) return Mode.ARTIFACT;
        return Mode.NONE;
    }

    public static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.mayWork() || machine.hasPending()) return false;
        var level = machine.server(); var state = machine.process().copy(); long now = level.getGameTime();
        // Optional player notifications are independent of material work and may wait while offline.
        finishEvents(machine);
        if (!machine.mayWork() || machine.hasPending()) return false;
        state = machine.process().copy();
        var observed = BINDINGS.get(machine);
        if (observed != null && observed.loadGeneration() == machine.loadGeneration()
                && observed.materialRevision() != machine.materialRevision()) {
            resetStroke(state); machine.progress(0, STROKE_TICKS); machine.state(state);
        }
        BINDINGS.put(machine, new Binding(machine.loadGeneration(), machine.materialRevision()));
        if (state.contains("chisel_last_tick") && state.getLong("chisel_last_tick") == now) return false;
        state.putLong("chisel_last_tick", now);
        ItemStack material = machine.stack(0), tool = machine.stack(43); Mode mode = mode(material);
        if (mode == Mode.NONE || tool.getCount() != 1 || !tool.is(ItemsAS.CHISEL)
                || !tool.isDamageableItem() || tool.getDamageValue() >= tool.getMaxDamage()) {
            resetStroke(state); machine.state(state); machine.progress(0, STROKE_TICKS);
            machine.status(AstralAdvancedMachineBlockEntity.Status.NO_RECIPE); return false;
        }
        if (!machine.hasOutputSpace()) { machine.status(AstralAdvancedMachineBlockEntity.Status.OUTPUT_FULL); return false; }
        CompoundTag materialTag = (CompoundTag) material.save(level.registryAccess());
        CompoundTag toolTag = (CompoundTag) tool.save(level.registryAccess());
        if (state.getInt("chisel_tool_rules") != TOOL_RULES
                || !materialTag.equals(state.getCompound("chisel_input")) || !toolTag.equals(state.getCompound("chisel_tool"))) {
            resetStroke(state);
            if (!machine.allowStart(ResourceLocation.parse("mekanism_magic:chisel/" + mode.name().toLowerCase(java.util.Locale.ROOT)))) return false;
            if (!ItemStack.matches(material, machine.stack(0)) || !ItemStack.matches(tool, machine.stack(43))) return false;
            state.put("chisel_input", materialTag); state.put("chisel_tool", toolTag);
            // Old unpaid strokes used a player's crystal Fortune/creative state. Never inherit that
            // progress under the inventory-only parameter contract; settled journals remain untouched.
            state.putInt("chisel_tool_rules", TOOL_RULES);
        }
        long generation = machine.loadGeneration(), workingRevision = machine.inputRevision();
        if (!machine.payWork()) return false;
        if (!machine.mayWork() || machine.loadGeneration() != generation || machine.inputRevision() != workingRevision
                || !ItemStack.matches(material, machine.stack(0)) || !ItemStack.matches(tool, machine.stack(43))) {
            invalidateLiveStroke(machine, generation); machine.refundWork(); machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return false;
        }
        int tick = state.getInt("chisel_ticks") + 1; state.putInt("chisel_ticks", tick);
        machine.state(state); machine.progress(tick, STROKE_TICKS);
        machine.status(AstralAdvancedMachineBlockEntity.Status.PROCESSING);
        if (tick < STROKE_TICKS) return true;
        long revision = machine.inputRevision();
        AttackResult result = plan(level.registryAccess(), material, tool, machine.random());
        if (!machine.mayWork() || machine.loadGeneration() != generation || machine.inputRevision() != revision
                || !ItemStack.matches(material, machine.stack(0)) || !ItemStack.matches(tool, machine.stack(43))) {
            invalidateLiveStroke(machine, generation); machine.refundWork(); machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return false;
        }
        ItemStack damaged = tool.copy(); boolean[] broken = {false};
        // Native durability/unbreaking still runs on the real retained chisel. Player creativity,
        // held equipment and availability are not machine parameters, and awards wait for settlement.
        if (result.toolDamage() > 0) damaged.hurtAndBreak(result.toolDamage(), level, (ServerPlayer) null, ignored -> broken[0] = true);
        if (!machine.mayWork() || machine.loadGeneration() != generation || machine.inputRevision() != revision
                || !ItemStack.matches(material, machine.stack(0)) || !ItemStack.matches(tool, machine.stack(43))) {
            invalidateLiveStroke(machine, generation); machine.refundWork(); machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return false;
        }
        CompoundTag next = machine.process().copy(); resetStroke(next);
        if (broken[0]) AstralDeferredEvents.queueChiselBreak(machine, next, tool);
        int afterDamage = broken[0] ? tool.getMaxDamage() : damaged.getDamageValue();
        if (afterDamage != tool.getDamageValue()) AstralDeferredEvents.queueChiselDurability(machine, next, tool, afterDamage);
        boolean committed = machine.commit(Map.of(0, result.remaining(), 43, damaged), result.outputs(),
                Map.of(), Map.of(), Map.of(), next);
        if (!committed) { machine.refundWork(); return false; }
        if (machine.live()) machine.progress(0, STROKE_TICKS);
        // Break notification is saved in the after-image, and emitted only after the real journal settles.
        return true;
    }
    private static void resetStroke(CompoundTag state) {
        state.remove("chisel_ticks"); state.remove("chisel_input"); state.remove("chisel_tool"); state.remove("chisel_tool_rules");
    }
    private static void invalidateLiveStroke(AstralAdvancedMachineBlockEntity machine, long generation) {
        if (!machine.live() || machine.loadGeneration() != generation) return;
        var state = machine.process().copy(); resetStroke(state); machine.state(state); machine.progress(0, STROKE_TICKS);
    }
    public static void finishEvents(AstralAdvancedMachineBlockEntity machine) {
        AstralDeferredEvents.finishChiselBreaks(machine);
    }

    /** Native probabilities/components over an actual machine tool; never consults a player's equipment. */
    public static AttackResult plan(HolderLookup.Provider registries, ItemStack source, ItemStack tool, RandomSource random) {
        ItemStack remaining = source.copy(); List<ItemStack> output = new ArrayList<>(); int damage = 0;
        var fortune = registries.holderOrThrow(Enchantments.FORTUNE);
        // All three machine modes use the real retained chisel. Native entity attacks may instead
        // consult the attacking player's equipment; that remains a separate world-facing oracle.
        int fortuneLevel = Math.max(0, tool.getEnchantmentLevel(fortune));
        switch (mode(source)) {
            case STARMETAL -> {
                if (random.nextFloat() < .4F) {
                    output.add(new ItemStack(ItemsAS.STARDUST.get()));
                    if (random.nextFloat() < .9F - Mth.clamp(fortuneLevel, 0, 10) * .07F) remaining.shrink(1);
                    damage = 1;
                } else if (random.nextFloat() < .6F) damage = 1;
            }
            case ARTIFACT -> {
                if (random.nextFloat() < .4F) {
                    ((ArtifactItem) source.getItem()).createShard(source.copy()).ifPresent(stack -> output.add(stack.copy()));
                    if (random.nextFloat() < .4F - Mth.clamp(fortuneLevel, 0, 10) * .03F) remaining.shrink(1);
                }
                if (random.nextFloat() < .75F) damage = 1 + random.nextInt(2);
            }
            case CRYSTAL -> {
                var attributes = source.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
                boolean split = false;
                if (random.nextFloat() < .5F) {
                    var splitItem = ((RockCrystalItem) source.getItem()).getCrystalSplitItem();
                    ItemStack splitStack = splitItem == null ? ItemStack.EMPTY : new ItemStack(splitItem);
                    int tiers = attributes.getTotalTierCount(), maximum = Mth.ceil(tiers / 2F);
                    // Native generated crystals are small. Reject pathological component sizes rather than hang a world tick.
                    if (!splitStack.isEmpty() && tiers > 0 && tiers <= 4096 && maximum < tiers) {
                        int lost = 0;
                        if (maximum > 1 && random.nextFloat() < .9F / (fortuneLevel + 1)) {
                            lost++; if (maximum > 2 && random.nextFloat() < .6F / (fortuneLevel + 1)) lost++;
                        }
                        var original = attributes; var properties = attributes.getProperties();
                        var other = CrystalAttributesComponent.empty(properties.generateCount(), properties.maxTierCount());
                        for (int i = 0; i < maximum; i++) {
                            var choices = attributes.getAttributes(); if (choices.isEmpty()) break;
                            var selected = choices.get(random.nextInt(choices.size()));
                            attributes = attributes.setAttributeTier(selected, selected.getTier() - 1);
                            if (lost > 0) lost--; else other = other.setAttributeTier(selected, other.getAttributeTier(selected) + 1);
                        }
                        var event = new CrystalPropertyEvent.Split(remaining, CrystalPropertyEvent.Split.Type.CHISEL_SPLIT_CRYSTAL,
                                original, List.of(attributes, other));
                        NeoForge.EVENT_BUS.post(event);
                        var results = event.getResultComponents(); split = true;
                        if (results.isEmpty()) remaining = ItemStack.EMPTY;
                        else {
                            remaining.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, results.getFirst());
                            for (var component : results.subList(1, results.size())) {
                                var child = splitStack.copy(); child.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, component); output.add(child);
                            }
                        }
                    }
                }
                if (split || random.nextFloat() < .5F) damage = 1;
            }
            case NONE -> { }
        }
        return new AttackResult(remaining, output, damage);
    }
}
