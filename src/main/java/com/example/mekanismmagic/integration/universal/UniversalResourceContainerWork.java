package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/** Paid resource conversion. A held catalyst is a reference, not part of the refund. */
record UniversalResourceContainerWork(ItemStack input, ItemStack result, ItemStack seed, int resourceDebit,
                                      int resourceCredit, int starlight, int shownInput, int shownOutput,
                                      int ticks, long energyPerTick, ItemStack auxiliary, @Nullable ResourceLocation flower,
                                      ResourceLocation resource, Map<ResourceLocation, Integer> nativeDebits, boolean shatterSeed) {
    UniversalResourceContainerWork(ItemStack input, ItemStack result, ItemStack seed, int resourceDebit, int resourceCredit,
                                   int starlight, int shownInput, int shownOutput, int ticks, long energyPerTick,
                                   ItemStack auxiliary, @Nullable ResourceLocation flower, ResourceLocation resource) {
        this(input, result, seed, resourceDebit, resourceCredit, starlight, shownInput, shownOutput, ticks,
                energyPerTick, auxiliary, flower, resource, Map.of(), false);
    }
    UniversalResourceContainerWork(ItemStack input, ItemStack result, ItemStack seed, int resourceDebit, int resourceCredit,
                                   int starlight, int shownInput, int shownOutput, int ticks, long energyPerTick,
                                   ItemStack auxiliary, @Nullable ResourceLocation flower) {
        this(input, result, seed, resourceDebit, resourceCredit, starlight, shownInput, shownOutput, ticks,
                energyPerTick, auxiliary, flower, UniversalMagicResources.COMMON);
    }
    UniversalResourceContainerWork(ItemStack input, ItemStack result, ItemStack seed, int resourceDebit, int resourceCredit,
                                   int starlight, int shownInput, int shownOutput, int ticks, long energyPerTick) {
        this(input, result, seed, resourceDebit, resourceCredit, starlight, shownInput, shownOutput, ticks,
                energyPerTick, ItemStack.EMPTY, null);
    }

    UniversalResourceContainerWork {
        input = input.copyWithCount(1);
        result = result.copy();
        nativeDebits = Map.copyOf(nativeDebits);
        auxiliary = auxiliary.copy();
        seed = seed.copyWithCount(1);
    }

    boolean astralProduction() {
        return astralResource(resource);
    }

    private static boolean astralResource(ResourceLocation resource) {
        return LumenResources.contains(resource) || UniversalMagicResources.STARLIGHT.equals(resource)
                || UniversalMagicResources.isLightwellWaterOrLava(resource);
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (!input.isEmpty()) tag.put("input", input.saveOptional(registries));
        if (!UniversalMagicResources.COMMON.equals(resource)) tag.putString("resource", resource.toString());
        if (!result.isEmpty()) tag.put("result", result.saveOptional(registries));
        if (!auxiliary.isEmpty()) tag.put("auxiliary", auxiliary.saveOptional(registries));
        if (flower != null) tag.putString("flower", flower.toString());
        if (!seed.isEmpty()) tag.put("seed", seed.saveOptional(registries));
        tag.putInt("magic_debit", resourceDebit);
        tag.putInt("magic_credit", resourceCredit);
        tag.putInt("starlight", starlight);
        tag.putInt("shown_input", shownInput);
        tag.putInt("shown_output", shownOutput);
        tag.putInt("ticks", ticks);
        tag.putLong("energy", energyPerTick);
        if (shatterSeed) tag.putBoolean("shatter_seed", true);
        if (!nativeDebits.isEmpty()) {
            var debits = new CompoundTag();
            nativeDebits.forEach((id, amount) -> debits.putInt(id.toString(), amount));
            tag.put("native_debits", debits);
        }
        return tag;
    }

    static UniversalResourceContainerWork load(CompoundTag tag, HolderLookup.Provider registries) {
        var input = ItemStack.parseOptional(registries, tag.getCompound("input"));
        var result = ItemStack.parseOptional(registries, tag.getCompound("result"));
        var seed = ItemStack.parseOptional(registries, tag.getCompound("seed"));
        var auxiliary = ItemStack.parseOptional(registries, tag.getCompound("auxiliary"));
        var flower = tag.contains("flower") ? ResourceLocation.tryParse(tag.getString("flower")) : null;
        var resource = tag.contains("resource") ? ResourceLocation.tryParse(tag.getString("resource")) : UniversalMagicResources.COMMON;
        boolean essence = EssenceResources.channel(resource) >= 0;
        boolean astral = astralResource(resource);
        if (!essence && !astral && !UniversalMagicResources.COMMON.equals(resource)) return null;
        var nativeDebits = new LinkedHashMap<ResourceLocation, Integer>();
        var savedDebits = tag.getCompound("native_debits");
        for (String key : savedDebits.getAllKeys()) {
            var id = ResourceLocation.tryParse(key);
            int amount = savedDebits.getInt(key);
            if (!LumenResources.contains(id) || amount <= 0 || amount > UniversalMagicResources.capacity(id)
                    || !LumenResources.contains(resource) || id.equals(resource)) return null;
            nativeDebits.put(id, amount);
        }
        int capacity = UniversalMagicResources.capacity(resource);
        int debit = tag.getInt("magic_debit");
        int credit = tag.getInt("magic_credit");
        int starlight = tag.getInt("starlight");
        int ticks = tag.getInt("ticks");
        long energy = tag.getLong("energy");
        boolean shatterSeed = tag.getBoolean("shatter_seed");
        // A material-fed totem spends two real items without touching the scalar bank.
        boolean materialTransfer = UniversalMagicResources.COMMON.equals(resource) && !input.isEmpty() && !result.isEmpty()
                && !auxiliary.isEmpty() && seed.isEmpty() && flower == null && starlight == 0 && energy > 0;
        if (input.isEmpty() && (tag.contains("input") || !essence && !astral || seed.isEmpty() || !astral && credit <= 0)
                || result.isEmpty() && (!astral && credit == 0 || tag.contains("result"))
                || astral && (seed.isEmpty() || !input.isEmpty() || !result.isEmpty() || debit != 0)
                || shatterSeed && !astral
                || tag.contains("seed") && seed.isEmpty() || tag.contains("auxiliary") && auxiliary.isEmpty()
                || tag.contains("flower") && flower == null || !auxiliary.isEmpty() && !seed.isEmpty()
                || debit < 0 || debit > capacity
                || credit < 0 || credit > capacity
                || !astral && (debit == 0) == (credit == 0) && !(debit == 0 && materialTransfer)
                || starlight < 0 || starlight > UniversalMagicResources.STARLIGHT_CAPACITY
                || ticks <= 0 || ticks > NativeProcessProjection.MAX_DURATION || energy < 0
                || energy == 0 && debit > 0 && !essence) return null;
        return new UniversalResourceContainerWork(input, result, seed, debit, credit, starlight,
                Math.max(0, tag.getInt("shown_input")), Math.max(0, tag.getInt("shown_output")), ticks, energy, auxiliary, flower, resource, nativeDebits, shatterSeed);
    }
}
