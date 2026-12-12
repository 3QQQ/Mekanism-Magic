package com.example.mekanismmagic.integration.common.resource.pipe;

import com.example.mekanismmagic.integration.common.resource.LumenResources;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Short-lived ownership tickets across external capability callbacks. A callback may already have
 * saved an immutable alloy-upgrade payload: its stable pipe owner id, not a mutable payload copy,
 * locates the eventual rejected/extracted units. Ordinary completed tickets are removed immediately.
 * An exception after an external commit has an unknowable outcome and remains quarantined.
 */
final class MagicPipeLumenTransfers extends SavedData {
    static final String DATA_NAME = "mekanism_magic_lumen_pipe_transfers";
    private static final Factory<MagicPipeLumenTransfers> FACTORY = new Factory<>(MagicPipeLumenTransfers::new, MagicPipeLumenTransfers::load, null);
    private final Map<UUID, Ticket> tickets = new LinkedHashMap<>();
    private record Ticket(UUID owner, int channel, long maximum, long credit, boolean settled) { }
    static MagicPipeLumenTransfers get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME); }
    UUID begin(UUID owner, int channel, long maximum) {
        if (owner == null || !LumenResources.validChannel(channel) || maximum <= 0) throw new IllegalArgumentException("Invalid lumen transfer ticket");
        UUID id = UUID.randomUUID(); tickets.put(id, new Ticket(owner, channel, maximum, 0, false)); setDirty(); return id;
    }
    void settle(UUID id, long credit) {
        Ticket before = tickets.get(id); if (before == null || before.settled() || credit < 0 || credit > before.maximum()) throw new IllegalStateException("Invalid lumen transfer settlement");
        if (credit == 0) tickets.remove(id); else tickets.put(id, new Ticket(before.owner(), before.channel(), before.maximum(), credit, true)); setDirty();
    }
    boolean hasPending(UUID owner) { return tickets.values().stream().anyMatch(ticket -> ticket.owner().equals(owner)); }
    boolean quarantined(UUID owner) { return tickets.values().stream().anyMatch(ticket -> ticket.owner().equals(owner) && !ticket.settled()); }
    /** Claim before the pipe's contents listener runs; a callback save cannot contain both balances. */
    void recover(MagicPipeLumenTransmitter owner) {
        for (var entry : new ArrayList<>(tickets.entrySet())) {
            Ticket ticket = entry.getValue();
            if (!ticket.settled() || !ticket.owner().equals(owner.ownerId()) || !owner.canAcceptOverflow(ticket.channel(), ticket.credit())) continue;
            tickets.remove(entry.getKey()); setDirty(); owner.acceptTransferCredit(ticket.channel(), ticket.credit());
        }
    }
    static MagicPipeLumenTransfers load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new MagicPipeLumenTransfers();
        for (Tag raw : tag.getList("tickets", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag)raw; int channel = item.getInt("channel"); long maximum = item.getLong("maximum"), credit = item.getLong("credit");
            if (!item.hasUUID("id") || !item.hasUUID("owner") || !LumenResources.validChannel(channel) || maximum <= 0 || credit < 0 || credit > maximum) continue;
            boolean settled = item.getBoolean("settled"); if (settled && credit == 0) continue;
            result.tickets.putIfAbsent(item.getUUID("id"), new Ticket(item.getUUID("owner"), channel, maximum, credit, settled));
        }
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag data = new ListTag(); tickets.forEach((id, ticket) -> {
            CompoundTag item = new CompoundTag(); item.putUUID("id", id); item.putUUID("owner", ticket.owner()); item.putInt("channel", ticket.channel());
            item.putLong("maximum", ticket.maximum()); item.putLong("credit", ticket.credit()); item.putBoolean("settled", ticket.settled()); data.add(item);
        }); tag.put("tickets", data); return tag;
    }
}
