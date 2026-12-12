package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.BrewingRecipe;
import com.Polarice3.Goety.common.effects.brew.BrewEffect;
import com.Polarice3.Goety.common.effects.brew.BrewEffectInstance;
import com.Polarice3.Goety.common.effects.brew.BrewEffects;
import com.Polarice3.Goety.common.effects.brew.PotionBrewEffect;
import com.Polarice3.Goety.common.effects.brew.modifiers.BrewModifier;
import com.Polarice3.Goety.common.effects.brew.modifiers.CapacityModifier;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.config.BrewConfig;
import com.Polarice3.Goety.utils.BrewUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Native 3.2.1 ordered preparation semantics, held as paid real materials rather than a fake vanilla BE. */
public final class WitchBrewingVatBatch {
    public static final int SLOTS = 32;
    public enum Mode { IDLE, BREWING, COMPLETED, CRAFTING, CRAFTED, FAILED }
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final SimpleContainer craft = new SimpleContainer(SLOTS);
    private final Map<Integer, EntityType<?>> sacrifices = new HashMap<>();
    Mode mode = Mode.IDLE;
    int capacity, capacityExtra, duration, amplifier, aoe, quaff, takeBrew, totalCost, soulTime;
    float velocity, lingering;
    boolean aquatic, fireProof, stirring;
    String craftRecipe = "", definition = "";

    public Mode mode() { return mode; }
    public SimpleContainer craftInputs() { return craft; }
    public int occupied() { int count = 0; for (int i = 0; i < Math.min(SLOTS, capacity); i++) if (!items.get(i).isEmpty() || sacrifices.containsKey(i)) count++; return count; }
    public int capacityUsed() { int count = capacityExtra + sacrifices.size(); for (var stack : items) if (!stack.isEmpty()) count++; return count; }
    private int firstEmpty() { for (int i = 0; i < Math.min(capacity, SLOTS); i++) if (items.get(i).isEmpty() && !sacrifices.containsKey(i)) return i; return -1; }
    private void clearMaterials() { for (int i = 0; i < SLOTS; i++) items.set(i, ItemStack.EMPTY); craft.clearContent(); sacrifices.clear(); }
    public boolean validPhysicalUnits() {
        for (int i = 0; i < SLOTS; i++) if ((!items.get(i).isEmpty() && items.get(i).getCount() != 1)
                || (!craft.getItem(i).isEmpty() && craft.getItem(i).getCount() != 1) || sacrifices.containsKey(i) && !items.get(i).isEmpty()) return false;
        return true;
    }
    public void markFailed() { mode = Mode.FAILED; capacity = 0; totalCost = 0; soulTime = 0; stirring = false; }
    private boolean hasNoAugmentation() { return duration <= 0 && amplifier <= 0 && aoe <= 0 && quaff <= 0 && velocity <= 0 && lingering <= 0; }
    private static boolean free(BrewModifier modifier) {
        return modifier != null && List.of(BrewModifier.HIDDEN, BrewModifier.SPLASH, BrewModifier.LINGERING, BrewModifier.GAS,
                BrewModifier.AQUATIC, BrewModifier.FIRE_PROOF).contains(modifier.getId());
    }
    private void addCost(float amount, int poles, boolean swamp) { totalCost = (int)(totalCost + amount); discount(poles, swamp); }
    private void multiplyCost(float amount, int poles, boolean swamp) { totalCost = (int)(totalCost * amount); discount(poles, swamp); }
    private void discount(int poles, boolean swamp) { for (int i = 0; i < Math.clamp(poles, 0, 3); i++) totalCost = (int)(totalCost * .99F); if (swamp) totalCost = (int)(totalCost * .99F); }

    /** One physical unit has been offered. Invalid sequences fail just as the original hand-fed cauldron does. */
    public boolean feed(ItemStack unit, Level level, int poles, boolean swamp) {
        if (unit.isEmpty() || unit.getCount() != 1 || stirring || mode == Mode.COMPLETED || mode == Mode.CRAFTED || mode == Mode.FAILED) return false;
        if (mode == Mode.IDLE && unit.is(ModItems.NIGHTSHADE_BLOSSOM.get())) { clearMaterials(); mode = Mode.CRAFTING; return true; }
        if (mode == Mode.CRAFTING) {
            if (soulTime > 0) return false;
            for (int slot = 0; slot < SLOTS; slot++) if (craft.getItem(slot).isEmpty()) {
                craft.setItem(slot, unit.copy());
                if (!WitchBrewingVatRecipeBridge.couldCraftAny(level, craft)) markFailed();
                else craftRecipe = WitchBrewingVatRecipeBridge.findCraft(level, craft, craftRecipe, true).map(view -> view.id().toString()).orElse("");
                return true;
            }
            return false;
        }
        var effects = new BrewEffects();
        var modifier = effects.getModifier(unit.getItem());
        if (modifier != null && modifier.getClass() != BrewModifier.class && modifier.getClass() != CapacityModifier.class) return false;
        boolean activate = modifier instanceof CapacityModifier && modifier.getLevel() == 0;
        int initial = BrewConfig.InitialCapacity.get();
        if (mode == Mode.IDLE && capacity < initial && activate) {
            if (initial < 1 || initial > SLOTS) return false;
            clearMaterials(); capacity = initial; mode = Mode.BREWING; return true;
        }
        int slot = firstEmpty();
        if (slot < 0) { markFailed(); return true; }
        if (mode == Mode.BREWING && !free(modifier) && !activate && occupied() >= capacity) { markFailed(); return true; }
        items.set(slot, unit.copy());
        if (mode == Mode.BREWING) {
            if (WitchBrewingVatRecipeBridge.hasUnknownBrewWinner(level, unit, null)) { items.set(slot, ItemStack.EMPTY); return false; }
            var recipe = WitchBrewingVatRecipeBridge.findBrew(level, unit, null).map(WitchBrewingVatRecipeBridge.BrewView::source).orElse(null);
            var effect = effects.getEffectFromCatalyst(unit.getItem());
            if (hasNoAugmentation()) {
                if (recipe != null && recipe.getCapacityExtra() + capacityUsed() <= capacity) {
                    capacityExtra += recipe.getCapacityExtra(); addCost(recipe.soulCost, poles, swamp); return true;
                }
                if (effect != null && effect.getCapacityExtra() + capacityUsed() <= capacity) {
                    capacityExtra += effect.getCapacityExtra(); addCost(effect.getSoulCost(), poles, swamp); return true;
                }
            }
            if (modifier != null) {
                if (BrewUtils.hasEffect(brew(level))) {
                    String id = modifier.getId(); int modLevel = modifier.getLevel();
                    if (List.of(BrewModifier.HIDDEN, BrewModifier.SPLASH, BrewModifier.LINGERING, BrewModifier.GAS).contains(id)) {
                        if (id.equals(BrewModifier.HIDDEN)) addCost(10, poles, swamp); return true;
                    }
                    if (modLevel >= 0 && modLevel <= 2) {
                        if (id.equals(BrewModifier.DURATION) && duration == modLevel) { duration++; multiplyCost(new float[]{1.25F, 1.5F, 2}[modLevel], poles, swamp); return true; }
                        if (id.equals(BrewModifier.AMPLIFIER) && amplifier == modLevel) { amplifier++; multiplyCost(new float[]{2, 2.5F, 3}[modLevel], poles, swamp); return true; }
                        if (id.equals(BrewModifier.AOE) && aoe == modLevel) { aoe++; multiplyCost(new float[]{1.25F, 1.5F, 2}[modLevel], poles, swamp); return true; }
                        if (id.equals(BrewModifier.LINGER) && lingering == modLevel) { lingering++; multiplyCost(1.25F, poles, swamp); return true; }
                        if (id.equals(BrewModifier.QUAFF) && quaff == modLevel * 8) { quaff += 8; multiplyCost(1.25F, poles, swamp); return true; }
                        if (id.equals(BrewModifier.VELOCITY) && velocity == new float[]{0, .1F, .3F}[modLevel]) { velocity += modLevel == 0 ? .1F : .2F; multiplyCost(1.25F, poles, swamp); return true; }
                    }
                    if (id.equals(BrewModifier.AQUATIC) && !aquatic && modLevel == 0) { aquatic = true; return true; }
                    if (id.equals(BrewModifier.FIRE_PROOF) && !fireProof && modLevel == 0) { fireProof = true; return true; }
                } else if (modifier instanceof CapacityModifier) {
                    int[] additions = {BrewConfig.Level1Capacity.get(), BrewConfig.Level2Capacity.get(), BrewConfig.Level3Capacity.get(), BrewConfig.Level4Capacity.get(), BrewConfig.Level5Capacity.get()};
                    int expected = initial;
                    for (int levelIndex = 0; levelIndex < additions.length; levelIndex++) {
                        if (capacity == expected && modifier.getLevel() == levelIndex + 1) {
                            if (additions[levelIndex] < 0 || expected + additions[levelIndex] > SLOTS) { items.set(slot, ItemStack.EMPTY); return false; }
                            capacity += additions[levelIndex]; clearMaterials(); return true;
                        }
                        expected += additions[levelIndex];
                    }
                }
            }
        }
        markFailed(); return true;
    }

    public boolean sacrifice(EntityType<?> type, Level level, int poles, boolean swamp) {
        if (stirring || mode != Mode.BREWING) return false;
        int slot = firstEmpty(); if (slot < 0 || occupied() >= capacity) { markFailed(); return true; }
        if (WitchBrewingVatRecipeBridge.hasUnknownBrewWinner(level, ItemStack.EMPTY, type)) return false;
        sacrifices.put(slot, type);
        var recipe = WitchBrewingVatRecipeBridge.findBrew(level, ItemStack.EMPTY, type).map(WitchBrewingVatRecipeBridge.BrewView::source).orElse(null);
        var effect = new BrewEffects().getEffectFromSacrifice(type);
        if (recipe != null && recipe.getCapacityExtra() + capacityUsed() <= capacity) { capacityExtra += recipe.getCapacityExtra(); addCost(recipe.soulCost, poles, swamp); return true; }
        if (effect != null && effect.getCapacityExtra() + capacityUsed() <= capacity) { capacityExtra += effect.getCapacityExtra(); addCost(effect.getSoulCost(), poles, swamp); return true; }
        markFailed(); return true;
    }

    /** Pure result assembly mirrors native getBrew; it never creates a dummy native block entity. */
    public ItemStack brew(Level level) {
        ItemStack brew = new ItemStack(ModItems.BREW.get());
        List<MobEffectInstance> effects = new ArrayList<>(); List<BrewEffectInstance> special = new ArrayList<>(); int hidden = 0;
        var registry = new BrewEffects();
        for (int slot = 0; slot < Math.min(capacity, SLOTS); slot++) {
            ItemStack material = items.get(slot); var type = sacrifices.get(slot);
            var recipe = WitchBrewingVatRecipeBridge.findBrew(level, material, type).map(WitchBrewingVatRecipeBridge.BrewView::source).orElse(null);
            var effect = type == null ? registry.getEffectFromCatalyst(material.getItem()) : registry.getEffectFromSacrifice(type);
            var modifier = registry.getModifier(material.getItem());
            // The fixed native build compares Holder identity to the raw MobEffect; retain that
            // comparison rather than silently changing its duplicate-effect behavior.
            if (recipe != null && effects.stream().noneMatch(existing -> (Object)existing.getEffect() == recipe.output)) {
                effects.add(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(recipe.output), recipe.duration));
            } else if (effect instanceof PotionBrewEffect potion) effects.add(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(potion.mobEffect), potion.duration));
            else if (effect != null) special.add(new BrewEffectInstance(effect, effect.isInstantenous() ? Math.max(1, effect.duration) : effect.duration));
            else if (modifier != null) {
                if (modifier.getId().equals(BrewModifier.HIDDEN)) hidden++;
                else if (modifier.getId().equals(BrewModifier.SPLASH) && brew.is(ModItems.BREW.get())) brew = new ItemStack(ModItems.SPLASH_BREW.get());
                else if (modifier.getId().equals(BrewModifier.LINGERING) && brew.is(ModItems.SPLASH_BREW.get())) brew = new ItemStack(ModItems.LINGERING_BREW.get());
                else if (modifier.getId().equals(BrewModifier.GAS) && brew.is(ModItems.LINGERING_BREW.get())) brew = new ItemStack(ModItems.GAS_BREW.get());
            }
        }
        for (int i = 0; i < effects.size(); i++) {
            for (int j = 0; j < duration; j++) { var old = effects.get(i); effects.set(i, new MobEffectInstance(old.getEffect(), old.getEffect().value().isInstantenous() ? old.getDuration() : old.getDuration() * 2)); }
            for (int j = 0; j < amplifier; j++) { var old = effects.get(i); effects.set(i, new MobEffectInstance(old.getEffect(), old.getEffect().value().isInstantenous() ? old.getDuration() : old.getDuration() / 2, old.getAmplifier() + 1)); }
            for (int j = 0; j < hidden; j++) { var old = effects.get(i); effects.set(i, new MobEffectInstance(old.getEffect(), old.getDuration(), old.getAmplifier(), false, false, false)); }
        }
        for (int i = 0; i < special.size(); i++) {
            for (int j = 0; j < duration; j++) { var old = special.get(i); special.set(i, new BrewEffectInstance(old.getEffect(), old.getEffect().isInstantenous() ? Math.max(1, old.getDuration()) : old.getDuration() * 2)); }
            for (int j = 0; j < amplifier; j++) { var old = special.get(i); special.set(i, new BrewEffectInstance(old.getEffect(), old.getDuration(), old.getAmplifier() + 1)); }
        }
        BrewUtils.setCustomEffects(brew, effects, special); BrewUtils.setAreaOfEffect(brew, aoe); BrewUtils.setLingering(brew, lingering);
        BrewUtils.setQuaff(brew, quaff); BrewUtils.setVelocity(brew, velocity); BrewUtils.setAquatic(brew, aquatic); BrewUtils.setFireProof(brew, fireProof);
        CustomData.update(DataComponents.CUSTOM_DATA, brew, tag -> { tag.putInt("CustomPotionColor", BrewUtils.getColor(effects, special)); tag.putBoolean("CustomBrew", true); });
        return brew;
    }

    public String currentDefinition(Level level) {
        StringBuilder key = new StringBuilder("witch-batch-v1|").append(mode == Mode.CRAFTING || mode == Mode.CRAFTED ? "craft" : "brew");
        if (mode == Mode.CRAFTING || mode == Mode.CRAFTED) {
            var selected = WitchBrewingVatRecipeBridge.findCraft(level, craft, craftRecipe, false).orElse(null);
            if (selected == null) return "unsupported";
            key.append('|').append(selected.id()).append('|').append(WitchBrewingVatRecipeBridge.signature(selected.source(), level));
        } else for (int slot = 0; slot < Math.min(capacity, SLOTS); slot++) {
            var material = items.get(slot); var type = sacrifices.get(slot);
            if (material.isEmpty() && type == null) continue;
            if (WitchBrewingVatRecipeBridge.hasUnknownBrewWinner(level, material, type)) return "unsupported";
            var selected = WitchBrewingVatRecipeBridge.findBrew(level, material, type).orElse(null);
            key.append('|').append(slot).append('|').append(WitchBrewingVatRecipeBridge.stackSignature(material, level));
            if (type != null) key.append('|').append(BuiltInRegistries.ENTITY_TYPE.getKey(type));
            if (selected != null) key.append('|').append(selected.id()).append('|').append(WitchBrewingVatRecipeBridge.signature(selected.source(), level));
            var nativeEffects = new BrewEffects();
            var effect = type == null ? nativeEffects.getEffectFromCatalyst(material.getItem()) : nativeEffects.getEffectFromSacrifice(type);
            if (effect != null) key.append('|').append(effect.getClass().getName()).append('|').append(effect.getEffectID()).append('|')
                    .append(effect.getSoulCost()).append('|').append(effect.getCapacityExtra()).append('|').append(effect.duration);
            var modifier = nativeEffects.getModifier(material.getItem());
            if (modifier != null) key.append('|').append(modifier.getClass().getName()).append('|').append(modifier.getId()).append('|').append(modifier.getLevel());
        }
        return WitchBrewingVatRecipeBridge.digest(key.toString());
    }
    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag(); ContainerHelper.saveAllItems(tag, items, registries);
        CompoundTag craftTag = new CompoundTag(); NonNullList<ItemStack> craftItems = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < SLOTS; i++) craftItems.set(i, craft.getItem(i)); ContainerHelper.saveAllItems(craftTag, craftItems, true, registries); tag.put("craft", craftTag);
        net.minecraft.nbt.ListTag saved = new net.minecraft.nbt.ListTag();
        sacrifices.forEach((slot, type) -> { CompoundTag entry = new CompoundTag(); entry.putInt("slot", slot); entry.putString("type", BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()); saved.add(entry); }); tag.put("sacrifices", saved);
        tag.putString("mode", mode.name()); tag.putInt("capacity", capacity); tag.putInt("capacity_extra", capacityExtra);
        tag.putInt("duration", duration); tag.putInt("amplifier", amplifier); tag.putInt("aoe", aoe); tag.putInt("quaff", quaff);
        tag.putFloat("velocity", velocity); tag.putFloat("lingering", lingering); tag.putBoolean("aquatic", aquatic); tag.putBoolean("fire_proof", fireProof);
        tag.putInt("soul_time", soulTime); tag.putInt("total_cost", totalCost); tag.putInt("take_brew", takeBrew); tag.putBoolean("stirring", stirring);
        tag.putString("recipe", craftRecipe); tag.putString("definition", definition); return tag;
    }
    public static WitchBrewingVatBatch load(CompoundTag tag, HolderLookup.Provider registries) {
        WitchBrewingVatBatch result = new WitchBrewingVatBatch(); ContainerHelper.loadAllItems(tag, result.items, registries);
        NonNullList<ItemStack> craftItems = NonNullList.withSize(SLOTS, ItemStack.EMPTY); ContainerHelper.loadAllItems(tag.getCompound("craft"), craftItems, registries);
        for (int i = 0; i < SLOTS; i++) result.craft.setItem(i, craftItems.get(i));
        for (var raw : tag.getList("sacrifices", Tag.TAG_COMPOUND)) { var entry = (CompoundTag)raw; int slot = entry.getInt("slot"); var id = net.minecraft.resources.ResourceLocation.tryParse(entry.getString("type")); if (slot >= 0 && slot < SLOTS && id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) result.sacrifices.put(slot, BuiltInRegistries.ENTITY_TYPE.get(id)); }
        try { result.mode = Mode.valueOf(tag.getString("mode")); } catch (IllegalArgumentException unknown) { result.mode = Mode.FAILED; }
        result.capacity = Math.clamp(tag.getInt("capacity"), 0, SLOTS); result.capacityExtra = Math.max(0, tag.getInt("capacity_extra"));
        result.duration = Math.clamp(tag.getInt("duration"), 0, 3); result.amplifier = Math.clamp(tag.getInt("amplifier"), 0, 3); result.aoe = Math.clamp(tag.getInt("aoe"), 0, 3);
        result.quaff = Math.clamp(tag.getInt("quaff"), 0, 24); result.velocity = Math.clamp(tag.getFloat("velocity"), 0, .5F); result.lingering = Math.clamp(tag.getFloat("lingering"), 0, 3);
        result.aquatic = tag.getBoolean("aquatic"); result.fireProof = tag.getBoolean("fire_proof"); result.soulTime = Math.max(0, tag.getInt("soul_time"));
        result.totalCost = Math.max(0, tag.getInt("total_cost")); result.takeBrew = Math.max(0, tag.getInt("take_brew")); result.stirring = tag.getBoolean("stirring");
        result.craftRecipe = tag.getString("recipe"); result.definition = tag.getString("definition"); return result;
    }
}
