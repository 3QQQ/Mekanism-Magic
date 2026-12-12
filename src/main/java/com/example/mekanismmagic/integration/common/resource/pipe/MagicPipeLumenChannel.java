package com.example.mekanismmagic.integration.common.resource.pipe;

import com.example.mekanismmagic.integration.arsnouveau.MagicSourceNetwork;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourceTransmitter;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import mekanism.api.Action;
import mekanism.common.lib.transmitter.ConnectionType;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Fourteen independent long ledgers on one pipe network; one ordered active type at a time. */
public final class MagicPipeLumenChannel implements MagicPipeResourceHooks.NetworkExtension {
    private final MagicSourceNetwork network;
    private final long[] stored = new long[LumenResources.CHANNELS];
    private long capacity;
    private int currentChannel;
    private int endpointCursor;
    private long lastSyncTick = Long.MIN_VALUE;
    private int lastSyncedScale = -1;
    private int lastSyncedColor;
    private boolean transferring;

    MagicPipeLumenChannel(MagicSourceNetwork network) { this.network = network; }

    public long stored(int channel) { return LumenResources.validChannel(channel) ? stored[channel] : 0L; }
    public long capacity(int channel) { return LumenResources.validChannel(channel) ? capacity : 0L; }
    public int currentChannel() { return currentChannel; }
    public boolean isEmpty() {
        for (long value : stored) if (value > 0) return false;
        return true;
    }

    float renderScale() {
        if (capacity <= 0) return 0F;
        long fullest = 0;
        for (long value : stored) fullest = Math.max(fullest, value);
        return Math.clamp((float) (fullest / (double) capacity), 0F, 1F);
    }
    int renderColor() {
        if (stored[currentChannel] > 0) return LumenResources.color(currentChannel);
        for (int channel = 0; channel < stored.length; channel++) {
            if (stored[channel] > 0) return LumenResources.color(channel);
        }
        return LumenResources.color(currentChannel);
    }

    @Override public void updateCapacity() {
        long sum = 0;
        for (MagicSourceTransmitter pipe : network.getTransmitters()) {
            if (extension(pipe).ownsNetworkShare(network)) {
                sum = saturatedAdd(sum, extension(pipe).tierCapacity());
            }
        }
        capacity = sum;
    }

    @Override public void clampBuffer() {
        updateCapacity();
        for (int channel = 0; channel < stored.length; channel++) {
            if (stored[channel] <= capacity) continue;
            long overflow = stored[channel] - capacity;
            var pipes = network.getTransmitters().stream()
                    .filter(pipe -> extension(pipe).ownsNetworkShare(network)).iterator();
            if (!pipes.hasNext()) continue; // no owner to move to; keep the balance
            extension(pipes.next()).acceptOverflow(channel, overflow);
            stored[channel] -= overflow;
            changed();
        }
    }

    @Override public void absorbBuffer(MagicSourceTransmitter pipe) {
        MagicPipeLumenTransmitter lumen = extension(pipe);
        if (!lumen.ownsNetworkShare(network) || !pipe.isValid() || pipe.isUpgrading()) return;
        boolean wasEmpty = isEmpty();
        updateCapacity();
        for (int channel = 0; channel < stored.length; channel++) {
            long accepted = Math.min(lumen.local(channel), Math.max(0L, capacity - stored[channel]));
            if (accepted <= 0) continue;
            stored[channel] += accepted;
            lumen.consumeLocal(channel, accepted);
            changed();
        }
        if (wasEmpty && !isEmpty()) currentChannel = lumen.cursor();
    }

    @Override public boolean isCompatibleWith(MagicSourceNetwork other) {
        MagicPipeLumenChannel rhs = MagicPipeResourceHooks.networkExtension(other, MagicPipeLumenChannel.class);
        if (rhs == null) return isEmpty();
        long combinedCapacity = saturatedAdd(capacity, rhs.capacity);
        for (int channel = 0; channel < stored.length; channel++) {
            if (stored[channel] > Long.MAX_VALUE - rhs.stored[channel]
                    || stored[channel] + rhs.stored[channel] > combinedCapacity) return false;
        }
        return true;
    }

    @Override public void adoptFrom(MagicSourceNetwork other) {
        MagicPipeLumenChannel rhs = MagicPipeResourceHooks.networkExtension(other, MagicPipeLumenChannel.class);
        if (rhs == null || !isCompatibleWith(other)) throw new IllegalArgumentException("Incompatible lumen networks");
        boolean wasEmpty = isEmpty();
        updateCapacity();
        for (int channel = 0; channel < stored.length; channel++) {
            stored[channel] += rhs.stored[channel];
            rhs.stored[channel] = 0;
        }
        if (wasEmpty) currentChannel = rhs.currentChannel;
        changed();
        rhs.changed();
    }

    @Override public void updateSaveShares() {
        List<MagicSourceTransmitter> pipes = network.getTransmitters().stream()
                .filter(pipe -> extension(pipe).ownsNetworkShare(network)).toList();
        if (pipes.isEmpty()) return;
        for (int channel = 0; channel < stored.length; channel++) {
            long remaining = stored[channel];
            for (int index = 0; index < pipes.size(); index++) {
                MagicPipeLumenTransmitter pipe = extension(pipes.get(index));
                long share = index == pipes.size() - 1 ? remaining
                        : Math.min(remaining, pipe.tierCapacity());
                pipe.setSaveShare(channel, share, currentChannel);
                remaining -= share;
            }
        }
    }

    long extract(int channel, long requested) {
        if (!LumenResources.validChannel(channel) || requested <= 0) return 0;
        long moved = Math.min(requested, stored[channel]);
        if (moved > 0) {
            stored[channel] -= moved;
            changed();
        }
        return moved;
    }

    @Override public void tickServer() {
        if (transferring) return;
        transferring = true;
        try { transferTick(); } finally { transferring = false; }
    }
    private void transferTick() {
        var active = network.getTransmitters().stream()
                .filter(pipe -> pipe.isValid() && extension(pipe).ownsNetworkShare(network)).toList();
        if (active.isEmpty()) return;
        var first = active.getFirst();
        if (first.getLevel() == null || first.getLevel().isClientSide()) return;
        updateCapacity();
        for (MagicSourceTransmitter pipe : network.getTransmitters()) absorbBuffer(pipe);
        List<Endpoint> endpoints = endpoints();
        if (endpoints.isEmpty()) {
            sync(first.getLevel().getGameTime());
            return;
        }
        // Idle lumen attachments must not rotate the saved cursor (and dirty the network)
        // when this pipe is only being used for Source/Aura or all producers are empty.
        if (isEmpty() && !hasAvailableSource(endpoints)) {
            sync(first.getLevel().getGameTime());
            return;
        }
        int channel = currentChannel;
        List<Endpoint> sinks = endpoints.stream().filter(endpoint -> endpoint.canInsert(channel)).toList();
        if (!sinks.isEmpty()) {
            boolean sinkRoom = sinks.stream().anyMatch(endpoint -> endpoint.free(channel) > 0);
            if (!sinkRoom) {
                advance();
            } else {
                Map<MagicPipeLumenTransmitter, Integer> pushBudget = new IdentityHashMap<>();
                push(channel, sinks, pushBudget);
                List<Endpoint> sources = endpoints.stream().filter(endpoint -> endpoint.canExtract(channel)).toList();
                if (stored[channel] < capacity) pull(channel, sources, sinks);
                push(channel, sinks, pushBudget);
                boolean sourceRemaining = sources.stream().anyMatch(endpoint -> endpoint.available(channel) > 0);
                if (!sourceRemaining && stored[channel] == 0) advance();
            }
        } else advance(); // Native consumers may accept only one of the fourteen types.
        sync(first.getLevel().getGameTime());
    }

    private static boolean hasAvailableSource(List<Endpoint> endpoints) {
        for (int channel = 0; channel < LumenResources.CHANNELS; channel++) {
            for (Endpoint endpoint : endpoints) {
                if (endpoint.canExtract(channel) && endpoint.available(channel) > 0) return true;
            }
        }
        return false;
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> result = new ArrayList<>();
        for (MagicSourceTransmitter pipe : network.getTransmitters()) {
            MagicPipeLumenTransmitter lumen = extension(pipe);
            if (!lumen.ownsNetworkShare(network)) continue;
            for (Direction side : Direction.values()) {
                if (!lumen.enabled(side)) continue;
                LumenResourceHost host = lumen.endpoint(side);
                if (host != null) result.add(new Endpoint(lumen, host, side, lumen.mode(side), network));
            }
        }
        return result;
    }

    private void pull(int channel, List<Endpoint> sources, List<Endpoint> sinks) {
        long sinkRoom = 0;
        for (Endpoint sink : sinks) sinkRoom = saturatedAdd(sinkRoom, sink.free(channel));
        if (sinkRoom <= 0) return;
        Map<MagicPipeLumenTransmitter, Integer> budget = new IdentityHashMap<>();
        for (Endpoint source : rotate(sources)) {
            int left = budget.computeIfAbsent(source.pipe(), MagicPipeLumenTransmitter::transferRate);
            int request = (int) Math.min(Math.min((long) left, capacity - stored[channel]), sinkRoom);
            if (request <= 0) continue;
            int possible = bounded(request, source.host().extractLumen(LumenResources.IDS.get(channel), request, Action.SIMULATE));
            if (possible <= 0 || !source.canExtract(channel)) continue;
            possible = (int) Math.min(possible, Math.max(0L, capacity - stored[channel]));
            if (possible <= 0) continue;
            var ledger = source.pipe().transfers(); if (ledger == null) continue;
            var ticket = ledger.begin(source.pipe().ownerId(), channel, possible);
            int moved;
            try { moved = bounded(possible, source.host().extractLumen(LumenResources.IDS.get(channel), possible, Action.EXECUTE)); }
            catch (RuntimeException failure) {
                com.example.mekanismmagic.MekanismMagic.LOGGER.error("Lumen extraction callback failed at {}; ownership ticket {} quarantined, not retried/refunded", source.pipe().pipe().getBlockPos(), ticket, failure); return;
            }
            // The callback may have replaced every physical segment and already parsed its frozen upgrade data.
            // Credit its stable physical owner, never the network object captured before invoking external code.
            ledger.settle(ticket, moved); source.pipe().recoverTransferCredits();
            if (moved <= 0) continue;
            sinkRoom -= moved;
            budget.put(source.pipe(), left - moved);
            if (!source.live()) return;
        }
    }

    private void push(int channel, List<Endpoint> sinks,
                      Map<MagicPipeLumenTransmitter, Integer> budget) {
        for (Endpoint sink : rotate(sinks)) {
            int left = budget.computeIfAbsent(sink.pipe(), MagicPipeLumenTransmitter::transferRate);
            int request = (int) Math.min((long) left, stored[channel]);
            if (request <= 0) continue;
            int possible = bounded(request, sink.host().insertLumen(LumenResources.IDS.get(channel), request, Action.SIMULATE));
            if (possible <= 0 || !sink.canInsert(channel)) continue;
            possible = (int) Math.min(possible, stored[channel]);
            if (possible <= 0) continue;
            var ledger = sink.pipe().transfers(); if (ledger == null) continue;
            var ticket = ledger.begin(sink.pipe().ownerId(), channel, possible);
            // Reserve before the receiver can save/remove/upgrade the pipe topology.
            stored[channel] -= possible; changed();
            int moved;
            try { moved = bounded(possible, sink.host().insertLumen(LumenResources.IDS.get(channel), possible, Action.EXECUTE)); }
            catch (RuntimeException failure) {
                com.example.mekanismmagic.MekanismMagic.LOGGER.error("Lumen insertion callback failed at {}; reservation {} quarantined, not replayed/refunded", sink.pipe().pipe().getBlockPos(), ticket, failure); return;
            }
            ledger.settle(ticket, possible - moved); sink.pipe().recoverTransferCredits();
            budget.put(sink.pipe(), left - moved);
            if (!sink.live()) return;
        }
    }

    private List<Endpoint> rotate(List<Endpoint> ports) {
        if (ports.size() < 2) return ports;
        int start = Math.floorMod(endpointCursor++, ports.size());
        List<Endpoint> ordered = new ArrayList<>(ports.size());
        for (int index = 0; index < ports.size(); index++) ordered.add(ports.get((start + index) % ports.size()));
        return ordered;
    }

    private void advance() {
        currentChannel = (currentChannel + 1) % LumenResources.CHANNELS;
        changed();
    }

    private void sync(long tick) {
        if (lastSyncTick != Long.MIN_VALUE && tick - lastSyncTick < 10) return;
        lastSyncTick = tick;
        int scale = Math.round(renderScale() * 255F);
        int color = renderColor();
        if (scale != lastSyncedScale || color != lastSyncedColor) {
            lastSyncedScale = scale;
            lastSyncedColor = color;
            for (MagicSourceTransmitter pipe : network.getTransmitters()) {
                var tile = pipe.getTransmitterTile(); var level = pipe.getLevel();
                if (pipe.isValid() && !pipe.isUpgrading() && !tile.isRemoved() && level != null
                        && level.hasChunkAt(pipe.getBlockPos()) && level.getBlockEntity(pipe.getBlockPos()) == tile) tile.sendUpdatePacket();
            }
        }
    }

    private void changed() { network.markDirty(); }
    private static MagicPipeLumenTransmitter extension(MagicSourceTransmitter pipe) {
        MagicPipeLumenTransmitter lumen = MagicPipeResourceHooks.pipeExtension(pipe, MagicPipeLumenTransmitter.class);
        if (lumen == null) throw new IllegalStateException("Pipe has no lumen extension");
        return lumen;
    }
    private static long saturatedAdd(long first, long second) {
        return first > Long.MAX_VALUE - second ? Long.MAX_VALUE : first + second;
    }
    private static int bounded(int requested, long reported) { return (int) Math.max(0L, Math.min((long) requested, reported)); }

    private record Endpoint(MagicPipeLumenTransmitter pipe, LumenResourceHost host,
                            Direction side, ConnectionType mode, MagicSourceNetwork expectedNetwork) {
        boolean live() {
            var transmitter = pipe.pipe();
            return !pipe.transferQuarantined() && pipe.enabled(side) && pipe.mode(side) == mode && transmitter.hasTransmitterNetwork()
                    && transmitter.getTransmitterNetwork() == expectedNetwork
                    && pipe.ownsNetworkShare(transmitter.getTransmitterNetwork()) && pipe.endpoint(side) == host;
        }
        boolean canExtract(int channel) {
            return live() && mode == ConnectionType.PULL && host.canOutputLumen(LumenResources.IDS.get(channel), side.getOpposite());
        }
        boolean canInsert(int channel) {
            return live() && (mode == ConnectionType.NORMAL || mode == ConnectionType.PUSH)
                    && host.canInputLumen(LumenResources.IDS.get(channel), side.getOpposite());
        }
        long available(int channel) { return Math.max(0L, host.extractLumen(LumenResources.IDS.get(channel), Integer.MAX_VALUE, Action.SIMULATE)); }
        long free(int channel) {
            return Math.max(0L, host.insertLumen(LumenResources.IDS.get(channel), Integer.MAX_VALUE, Action.SIMULATE));
        }
    }
}
