package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.arsnouveau.MagicSourceNetwork;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourceTransmitter;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import mekanism.common.lib.transmitter.ConnectionType;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class CommonMagicPipeNetwork implements MagicPipeResourceHooks.NetworkExtension {
    private final MagicSourceNetwork network;
    private long stored;
    private long capacity;
    private int cursor;
    private long nextSync;
    private int syncedScale = -1;

    CommonMagicPipeNetwork(MagicSourceNetwork network) {
        this.network = network;
    }

    boolean isEmpty() {
        return stored == 0;
    }

    float scale() {
        return capacity <= 0 ? 0F : Math.min(1F, (float) (stored / (double) capacity));
    }

    private static CommonMagicPipeSegment segment(MagicSourceTransmitter pipe) {
        return MagicPipeResourceHooks.pipeExtension(pipe, CommonMagicPipeSegment.class);
    }

    private List<CommonMagicPipeSegment> segments() {
        return network.getTransmitters().stream().map(CommonMagicPipeNetwork::segment)
                .filter(pipe -> pipe.ownsNetworkShare(network)).toList();
    }

    @Override
    public void updateCapacity() {
        capacity = segments().stream().mapToLong(CommonMagicPipeSegment::capacity).sum();
    }

    @Override
    public void clampBuffer() {
        updateCapacity();
        if (stored <= capacity) return;
        var owners = segments();
        if (owners.isEmpty()) return;
        owners.getFirst().creditLocal(stored - capacity);
        stored = capacity;
        network.markDirty();
    }

    @Override
    public void absorbBuffer(MagicSourceTransmitter transmitter) {
        var pipe = segment(transmitter);
        if (!pipe.ownsNetworkShare(network) || !transmitter.isValid() || transmitter.isUpgrading()) return;
        updateCapacity();
        absorb(pipe);
    }

    private void absorb(CommonMagicPipeSegment pipe) {
        long accepted = Math.min(pipe.local(), Math.max(0L, capacity - stored));
        if (accepted <= 0) return;
        pipe.debitLocal(accepted);
        stored += accepted;
        network.markDirty();
    }

    @Override
    public boolean isCompatibleWith(MagicSourceNetwork other) {
        var source = MagicPipeResourceHooks.networkExtension(other, CommonMagicPipeNetwork.class);
        return source != null && stored <= Long.MAX_VALUE - source.stored;
    }

    @Override
    public void adoptFrom(MagicSourceNetwork other) {
        var source = MagicPipeResourceHooks.networkExtension(other, CommonMagicPipeNetwork.class);
        if (source == null) throw new IllegalArgumentException("Missing common magic channel");
        stored = Math.addExact(stored, source.stored);
        source.stored = 0;
        clampBuffer();
        network.markDirty();
        other.markDirty();
    }

    @Override
    public void updateSaveShares() {
        var owners = segments();
        long remaining = stored;
        for (int i = 0; i < owners.size(); i++) {
            var pipe = owners.get(i);
            long share = i == owners.size() - 1 ? remaining : Math.min(remaining, pipe.capacity());
            pipe.setSaveShare(share);
            remaining -= share;
        }
    }

    long take(long requested) {
        long taken = Math.min(requested, stored);
        if (taken > 0) {
            stored -= taken;
            network.markDirty();
        }
        return taken;
    }

    @Override
    public void tickServer() {
        var owners = segments();
        if (owners.isEmpty() || !(owners.getFirst().pipe().getLevel() instanceof ServerLevel level)) return;
        capacity = owners.stream().mapToLong(CommonMagicPipeSegment::capacity).sum();
        for (var pipe : owners) {
            if (pipe.pipe().isValid() && !pipe.pipe().isUpgrading()) absorb(pipe);
        }
        List<Endpoint> sources = new ArrayList<>();
        List<Endpoint> sinks = new ArrayList<>();
        for (var pipe : owners) collectEndpoints(pipe, sources, sinks);
        if (!sinks.isEmpty()) {
            Map<CommonMagicPipeSegment, Integer> pushBudget = new IdentityHashMap<>();
            push(sinks, pushBudget);
            long room = sinks.stream().mapToLong(sink -> bounded(Integer.MAX_VALUE,
                    sink.port().receive(Integer.MAX_VALUE, true))).sum();
            pull(sources, room);
            push(sinks, pushBudget);
            cursor++;
        }
        sync(owners, level.getGameTime());
    }

    private static void collectEndpoints(CommonMagicPipeSegment pipe, List<Endpoint> sources, List<Endpoint> sinks) {
        for (Direction side : Direction.values()) {
            var mode = pipe.connection(side);
            if (mode == ConnectionType.NONE) continue;
            var port = pipe.endpoint(side);
            if (port == null) continue;
            if (mode == ConnectionType.PULL && port.canExtract()) {
                sources.add(new Endpoint(pipe, port));
            } else if ((mode == ConnectionType.NORMAL || mode == ConnectionType.PUSH) && port.canReceive()) {
                sinks.add(new Endpoint(pipe, port));
            }
        }
    }

    private void pull(List<Endpoint> sources, long room) {
        Map<CommonMagicPipeSegment, Integer> budget = new IdentityHashMap<>();
        for (int i = 0; i < sources.size() && room > 0 && stored < capacity; i++) {
            Endpoint source = sources.get((Math.floorMod(cursor, sources.size()) + i) % sources.size());
            int left = budget.getOrDefault(source.pipe(), source.pipe().transferRate());
            int request = (int) Math.min(left, Math.min(capacity - stored, room));
            if (request <= 0) continue;
            int possible = bounded(request, source.port().extract(request, true));
            if (possible <= 0) continue;
            int moved = bounded(possible, source.port().extract(possible, false));
            if (moved <= 0) continue;
            stored += moved;
            room -= moved;
            budget.put(source.pipe(), left - moved);
            network.markDirty();
        }
    }

    private void push(List<Endpoint> sinks, Map<CommonMagicPipeSegment, Integer> budget) {
        for (int i = 0; i < sinks.size() && stored > 0; i++) {
            Endpoint sink = sinks.get((Math.floorMod(cursor, sinks.size()) + i) % sinks.size());
            int left = budget.getOrDefault(sink.pipe(), sink.pipe().transferRate());
            int request = (int) Math.min(left, stored);
            if (request <= 0) continue;
            int possible = bounded(request, sink.port().receive(request, true));
            if (possible <= 0) continue;
            // Reserve before invoking the external endpoint. Its change
            // listeners can observe or persist the network during the call.
            stored -= possible;
            network.markDirty();
            int moved = bounded(possible, sink.port().receive(possible, false));
            stored += possible - moved;
            if (moved <= 0) continue;
            budget.put(sink.pipe(), left - moved);
        }
    }

    private void sync(List<CommonMagicPipeSegment> owners, long tick) {
        if (tick < nextSync) return;
        nextSync = tick + 10;
        int scale = Math.round(scale() * 255F);
        if (scale != syncedScale) {
            syncedScale = scale;
            owners.forEach(pipe -> pipe.pipe().getTransmitterTile().sendUpdatePacket());
        }
    }

    private static int bounded(int requested, int actual) {
        return Math.clamp(actual, 0, requested);
    }

    private record Endpoint(CommonMagicPipeSegment pipe, CommonMagicTransport.Port port) { }
}
