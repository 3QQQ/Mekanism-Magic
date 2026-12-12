package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import mekanism.api.energy.IEnergyConversionHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.LinkedHashMap;
import java.util.Map;

/** An AE-powered Common Magic producer. Old paid goods remain deliverable on upgrade. */
final class MohistResources {
    static final int[] INTERVALS = {20, 10, 4, 1};
    static final int[] RATES = {10, 50, 200, 1000};
    static final int[] LIMITS = {4_096, 16_384, 65_536, 262_144, 1_048_576, Integer.MAX_VALUE};
    private static final double ENERGY_RESERVE = 10;
    private static final double RESERVE_FRACTION = 0.05;
    private static final long BASE_JOULES_PER_POINT = (long) UniversalMagicResourceBlockEntity.BASE_ENERGY_PER_TICK
            * UniversalMagicResourceBlockEntity.COMMON_BASE_TICKS / UniversalMagicResourceBlockEntity.COMMON_PER_OPERATION;

    enum Status { PAUSED, OFFLINE, OUTPUT_BLOCKED, NEEDS_ENERGY, GENERATING }

    boolean enabled;
    int interval = 2;
    int rate = 2;
    int limit = 2;
    Status status = Status.PAUSED;
    private long next;
    private long pending;
    private double fraction;
    private final Map<AEKey, Long> legacyOutput = new LinkedHashMap<>();
    private final Map<AEKey, Long> legacyRefund = new LinkedHashMap<>();

    boolean advance(long time, MEStorage me, IEnergyService energy, IActionSource source) {
        boolean changed = retry(legacyRefund, me, source);
        if (legacyRefund.isEmpty()) changed |= retry(legacyOutput, me, source);
        AEKey common = MagicResourceKeys.key(UniversalMagicResources.COMMON);
        changed |= flushCommon(common, me, source);
        if (!enabled) {
            status = Status.PAUSED;
            return changed;
        }
        if (time < next) return changed;
        next = time + INTERVALS[interval];

        long targetRoom = room(me, common);
        if (pending > 0 || targetRoom == 0) {
            status = Status.OUTPUT_BLOCKED;
            return changed;
        }
        long offered = Math.min(targetRoom, RATES[rate]);
        long writable = me.insert(common, offered, Actionable.SIMULATE, source);
        if (writable <= 0) {
            status = Status.OUTPUT_BLOCKED;
            return changed;
        }
        int request = (int) Math.min(offered, writable);
        double cost = aePerPoint();
        double stored = energy.getStoredPower();
        double capacity = energy.getMaxStoredPower();
        double reserve = Double.isFinite(capacity) ? Math.max(ENERGY_RESERVE, capacity * RESERVE_FRACTION) : ENERGY_RESERVE;
        if (!(cost > 0) || !Double.isFinite(cost) || !Double.isFinite(stored) || stored <= reserve) {
            status = Status.NEEDS_ENERGY;
            return changed;
        }

        double charge = Math.min((request - fraction) * cost, stored - reserve);
        double obtainable = energy.extractAEPower(charge, Actionable.SIMULATE, PowerMultiplier.ONE);
        if (!Double.isFinite(obtainable) || obtainable <= 0) {
            status = Status.NEEDS_ENERGY;
            return changed;
        }
        double yielded = energy.extractAEPower(Math.min(charge, obtainable), Actionable.MODULATE, PowerMultiplier.ONE);
        if (!Double.isFinite(yielded) || yielded <= 0) {
            status = Status.NEEDS_ENERGY;
            return changed;
        }

        // Partial payments are carried as fractional magic, including across saves.
        double earned = Math.min(request, fraction + Math.min(charge, yielded) / cost);
        pending += (long) earned;
        fraction = earned - (long) earned;
        flushCommon(common, me, source);
        status = pending == 0 ? Status.GENERATING : Status.OUTPUT_BLOCKED;
        return true;
    }

    static double aePerPoint() {
        var fe = IEnergyConversionHelper.INSTANCE.feConversion();
        if (!fe.isEnabled()) return 0;
        return PowerUnit.FE.convertTo(PowerUnit.AE, fe.convertToDouble(BASE_JOULES_PER_POINT));
    }

    private long room(MEStorage me, AEKey common) {
        return Math.max(0, (long) LIMITS[limit] - me.getAvailableStacks().get(common));
    }

    private boolean flushCommon(AEKey key, MEStorage me, IActionSource source) {
        if (pending <= 0) return false;
        long amount = Math.min(pending, room(me, key));
        if (amount <= 0) return false;
        long accepted = Math.clamp(me.insert(key, amount, Actionable.MODULATE, source), 0, amount);
        pending -= accepted;
        return accepted > 0;
    }

    private static boolean retry(Map<AEKey, Long> pending, MEStorage me, IActionSource source) {
        boolean changed = false;
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long amount = entry.getValue();
            long accepted = Math.clamp(me.insert(entry.getKey(), amount, Actionable.MODULATE, source), 0, amount);
            if (accepted == 0) continue;
            changed = true;
            if (accepted == amount) iterator.remove();
            else entry.setValue(amount - accepted);
        }
        return changed;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", enabled);
        tag.putInt("interval", interval);
        tag.putInt("rate", rate);
        tag.putInt("limit", limit);
        tag.putLong("pending", pending);
        tag.putDouble("fraction", fraction);
        tag.put("legacy_output", MohistCoreBlockEntity.saveKeys(registries, legacyOutput));
        tag.put("legacy_refund", MohistCoreBlockEntity.saveKeys(registries, legacyRefund));
        return tag;
    }

    void load(HolderLookup.Provider registries, CompoundTag tag) {
        enabled = tag.getBoolean("enabled");
        interval = tag.contains("interval", Tag.TAG_INT) ? Math.clamp(tag.getInt("interval"), 0, INTERVALS.length - 1) : 2;
        rate = tag.contains("rate", Tag.TAG_INT) ? Math.clamp(tag.getInt("rate"), 0, RATES.length - 1) : 2;
        limit = tag.contains("limit", Tag.TAG_INT) ? Math.clamp(tag.getInt("limit"), 0, LIMITS.length - 1) : 2;
        pending = Math.max(0, tag.getLong("pending"));
        double savedFraction = tag.getDouble("fraction");
        fraction = Double.isFinite(savedFraction) && savedFraction >= 0 && savedFraction < 1 ? savedFraction : 0;
        next = 0;
        MohistCoreBlockEntity.loadKeys(registries, tag.getList("legacy_output", Tag.TAG_COMPOUND), legacyOutput);
        MohistCoreBlockEntity.loadKeys(registries, tag.getList("legacy_refund", Tag.TAG_COMPOUND), legacyRefund);
    }

    void migratePrograms(HolderLookup.Provider registries, ListTag list) {
        load(registries, new CompoundTag());
        for (int i = 0; i < list.size(); i++) {
            var previous = list.getCompound(i);
            addLegacy(registries, previous.getList("output", Tag.TAG_COMPOUND), legacyOutput);
            addLegacy(registries, previous.getList("refund", Tag.TAG_COMPOUND), legacyRefund);
        }
    }

    private static void addLegacy(HolderLookup.Provider registries, ListTag list, Map<AEKey, Long> target) {
        var decoded = new LinkedHashMap<AEKey, Long>();
        MohistCoreBlockEntity.loadKeys(registries, list, decoded);
        decoded.forEach((key, amount) -> target.merge(key, amount, Math::addExact));
    }
}
