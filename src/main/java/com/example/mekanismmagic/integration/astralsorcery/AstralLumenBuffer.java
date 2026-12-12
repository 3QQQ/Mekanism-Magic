package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenLike;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** The one native typed inventory used by every view of a new Astral machine. */
public final class AstralLumenBuffer implements ILumenHandler {
    private final int capacity;
    private final Runnable changed;
    private final Map<Lumen, Integer> contents = new LinkedHashMap<>();
    private final Predicate<Lumen> allowed;
    private long revision;

    public AstralLumenBuffer(int capacity, Predicate<Lumen> allowed, Runnable changed) {
        if (capacity <= 0) throw new IllegalArgumentException("Non-positive lumen capacity");
        this.capacity = capacity; this.allowed = allowed; this.changed = changed;
    }
    public static Lumen resolve(ResourceLocation id) {
        return id != null && LumenResources.IDS.contains(id) ? RegistriesAS.REGISTRY_LUMEN.get(id) : null;
    }
    public static ResourceLocation id(Lumen lumen) { return RegistriesAS.REGISTRY_LUMEN.getKey(lumen); }
    public long revision() { return revision; }
    @Override public List<LumenStack> getContainedLumen() {
        return contents.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> LumenStack.of(e.getKey(), e.getValue())).toList();
    }
    @Override public Optional<LumenStack> getContainedLumen(LumenLike lumen) {
        if (lumen == null) return Optional.empty();
        Lumen type = lumen.asLumen(); int amount = contents.getOrDefault(type, 0);
        return amount <= 0 ? Optional.empty() : Optional.of(LumenStack.of(type, amount));
    }
    public int amount(Lumen lumen) { return contents.getOrDefault(lumen, 0); }
    @Override public int getCapacity(LumenLike lumen) {
        return lumen != null && lumen.asLumen() != null && allowed.test(lumen.asLumen()) ? capacity : 0;
    }
    @Override public int fill(LumenStack offered, Action action) {
        if (offered == null || offered.isEmpty() || !allowed.test(offered.getLumen())) return 0;
        Lumen type = offered.getLumen(); int accepted = Math.min(offered.getAmount(), capacity - amount(type));
        if (accepted > 0 && action == Action.EXECUTE) {
            contents.put(type, amount(type) + accepted); revision++; changed.run();
        }
        return Math.max(0, accepted);
    }
    @Override public LumenStack drain(LumenLike requested, int amount, Action action) {
        if (requested == null || amount <= 0) return LumenStack.EMPTY;
        Lumen type = requested.asLumen(); int taken = Math.min(amount, amount(type));
        if (taken <= 0) return LumenStack.EMPTY;
        if (action == Action.EXECUTE) {
            int rest = amount(type) - taken;
            if (rest == 0) contents.remove(type); else contents.put(type, rest);
            revision++; changed.run();
        }
        return LumenStack.of(type, taken);
    }
    /** One server-thread mutation, not sequential callbacks between different type debits. */
    public boolean exchange(Map<Lumen, Integer> debits, Map<Lumen, Integer> credits, Action action) {
        Map<Lumen, Integer> next = new LinkedHashMap<>(contents);
        for (var entry : debits.entrySet()) {
            if (entry.getValue() < 0 || next.getOrDefault(entry.getKey(), 0) < entry.getValue()) return false;
            next.put(entry.getKey(), next.getOrDefault(entry.getKey(), 0) - entry.getValue());
        }
        for (var entry : credits.entrySet()) {
            if (entry.getValue() < 0 || !allowed.test(entry.getKey())) return false;
            long total = (long)next.getOrDefault(entry.getKey(), 0) + entry.getValue();
            if (total > capacity) return false;
            next.put(entry.getKey(), (int) total);
        }
        if (action == Action.EXECUTE) {
            next.values().removeIf(v -> v <= 0); contents.clear(); contents.putAll(next); revision++; changed.run();
        }
        return true;
    }
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        contents.forEach((lumen, amount) -> { var id = id(lumen); if (id != null && amount > 0) tag.putInt(id.toString(), amount); });
        return tag;
    }
    public void load(CompoundTag tag) {
        contents.clear();
        for (String key : tag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key); Lumen lumen = resolve(id);
            int amount = tag.getInt(key);
            if (lumen != null && allowed.test(lumen) && amount > 0 && amount <= capacity) contents.put(lumen, amount);
        }
        revision++;
    }
}
