package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanus261Bridge;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Machine-local Clibano residues, shared by factory lanes and credited only when paid work settles. */
final class UniversalProcessResidues {
    static final String TAG = "universal_clibano_residues";
    private static final String EXPERIENCE_KEY = "experience_remainder";
    private static final BigDecimal MAX_EXPERIENCE_PER_PAYOUT = BigDecimal.valueOf(Integer.MAX_VALUE);
    private final Map<ResourceLocation, Integer> amounts = new LinkedHashMap<>();
    private BigDecimal experience = BigDecimal.ZERO;

    ItemStack settle(Credit credit) {
        if (credit == null) return ItemStack.EMPTY;
        int previous = amounts.getOrDefault(credit.type(), 0);
        int next = previous == Integer.MAX_VALUE ? previous : previous + 1;
        boolean combined = next >= credit.required();
        if (combined) next -= credit.required();
        if (next == 0) amounts.remove(credit.type());
        else amounts.put(credit.type(), next);
        return combined ? credit.result().copy() : ItemStack.EMPTY;
    }

    List<ItemStack> settleExperience(double credit) {
        if (!Double.isFinite(credit) || credit <= 0) return List.of();
        experience = experience.add(BigDecimal.valueOf(credit));
        int available = experience.min(MAX_EXPERIENCE_PER_PAYOUT).intValue();
        if (available == 0 || !ModCompatibility.forbiddenArcanusIntegrationEnabled()) return List.of();
        var outputs = ForbiddenArcanus261Bridge.packageClibanoExperience(available);
        if (!outputs.isEmpty()) experience = experience.subtract(BigDecimal.valueOf(available));
        return outputs;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        amounts.forEach((id, amount) -> tag.putInt(id.toString(), amount));
        if (experience.signum() > 0) tag.putString(EXPERIENCE_KEY, experience.toString());
        return tag;
    }

    void load(CompoundTag tag) {
        amounts.clear();
        experience = BigDecimal.ZERO;
        String saved = tag.getString(EXPERIENCE_KEY);
        if (!saved.isEmpty() && saved.length() <= 96) {
            try {
                var decoded = new BigDecimal(saved);
                if (decoded.signum() > 0 && Math.abs((long) decoded.scale()) <= 400) experience = decoded;
            } catch (NumberFormatException invalid) {
                // Invalid data cannot mint experience.
            }
        }
        for (String key : tag.getAllKeys()) {
            if (key.equals(EXPERIENCE_KEY)) continue;
            var id = ResourceLocation.tryParse(key);
            int amount = tag.getInt(key);
            if (id != null && amount > 0) amounts.put(id, amount);
        }
    }

    record Credit(ResourceLocation type, int required, ItemStack result) {
        Credit {
            result = result.copy();
        }
        CompoundTag save(HolderLookup.Provider registries) {
            var tag = new CompoundTag();
            tag.putString("type", type.toString());
            tag.putInt("required", required);
            tag.put("result", result.saveOptional(registries));
            return tag;
        }
        static Credit load(CompoundTag tag, HolderLookup.Provider registries) {
            var type = ResourceLocation.tryParse(tag.getString("type"));
            int required = tag.getInt("required");
            var result = ItemStack.parseOptional(registries, tag.getCompound("result"));
            return type == null || required <= 0 || result.isEmpty() ? null : new Credit(type, required, result);
        }
    }
}
