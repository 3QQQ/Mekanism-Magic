package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.arsnouveau.MagicSourceNetwork;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourceTransmitter;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import mekanism.common.lib.transmitter.ConnectionType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;

import java.util.EnumMap;

final class CommonMagicPipeSegment implements MagicPipeResourceHooks.PipeExtension {
    private static final String SHARE = "magic_pipe_common_magic_share";
    private static final String SCALE = "magic_pipe_common_magic_scale";
    private static final int COLOR = 0xB78AFF;
    private final MagicSourceTransmitter pipe;
    private final EnumMap<Direction, BlockCapabilityCache<CommonMagicTransport.Port, Direction>> endpoints =
            new EnumMap<>(Direction.class);
    private long local;
    private long saveShare;
    private MagicSourceNetwork claimedFrom;
    private float clientScale;

    CommonMagicPipeSegment(MagicSourceTransmitter pipe) {
        this.pipe = pipe;
    }

    MagicSourceTransmitter pipe() {
        return pipe;
    }

    int capacity() {
        return pipe.sourceTier.capacity();
    }

    int transferRate() {
        return pipe.sourceTier.pullRate();
    }

    long local() {
        return local;
    }

    void debitLocal(long amount) {
        local = Math.subtractExact(local, amount);
        pipe.onContentsChanged();
    }

    void creditLocal(long amount) {
        local = Math.addExact(local, amount);
        pipe.onContentsChanged();
    }

    boolean ownsNetworkShare(MagicSourceNetwork network) {
        return pipe.hasTransmitterNetwork() && pipe.getTransmitterNetwork() == network && claimedFrom != network;
    }

    void setSaveShare(long amount) {
        if (saveShare != amount) {
            saveShare = amount;
            pipe.getTransmitterTile().markForSave();
        }
    }

    CommonMagicTransport.Port endpoint(Direction side) {
        if (!(pipe.getLevel() instanceof ServerLevel level)) return null;
        return endpoints.computeIfAbsent(side, direction -> BlockCapabilityCache.create(
                CommonMagicTransport.CAPABILITY, level, pipe.getBlockPos().relative(direction),
                direction.getOpposite(), () -> !pipe.getTransmitterTile().isRemoved(),
                () -> pipe.getTransmitterTile().setForceUpdate())).getCapability();
    }

    @Override
    public boolean isEndpoint(Level level, BlockPos target, Direction side) {
        Direction ownSide = side.getOpposite();
        return target.equals(pipe.getBlockPos().relative(ownSide)) && endpoint(ownSide) != null;
    }

    ConnectionType connection(Direction side) {
        return pipe.isValid() && !pipe.isRedstoneActivated() ? pipe.getConnectionType(side) : ConnectionType.NONE;
    }

    @Override
    public void tickServer() {
        if (claimedFrom != null && !pipe.isUpgrading() && pipe.isValid()
                && pipe.hasTransmitterNetwork() && pipe.getLevel() instanceof ServerLevel level
                && level.getBlockEntity(pipe.getBlockPos()) == pipe.getTransmitterTile()) {
            // A quick chunk reload can keep the original network object alive.
            // Only the physical segment may release its old claim.
            claimedFrom = null;
        }
    }

    private CommonMagicPipeNetwork channel() {
        return pipe.hasTransmitterNetwork() ? MagicPipeResourceHooks.networkExtension(
                pipe.getTransmitterNetwork(), CommonMagicPipeNetwork.class) : null;
    }

    @Override
    public void takeShare() {
        CommonMagicPipeNetwork network = channel();
        if (network == null || !ownsNetworkShare(pipe.getTransmitterNetwork())) return;
        network.updateSaveShares();
        claimedFrom = pipe.getTransmitterNetwork();
        long taken = network.take(saveShare);
        saveShare = 0;
        if (taken > 0) creditLocal(taken);
    }

    @Override
    public boolean isEmpty() {
        CommonMagicPipeNetwork network = channel();
        return local == 0 && (network == null || network.isEmpty());
    }

    @Override
    public void read(HolderLookup.Provider registries, CompoundTag tag) {
        local = Math.max(0L, tag.getLong(SHARE));
        saveShare = 0;
        claimedFrom = null;
    }

    @Override
    public void write(HolderLookup.Provider registries, CompoundTag tag) {
        CommonMagicPipeNetwork network = channel();
        boolean attached = network != null && ownsNetworkShare(pipe.getTransmitterNetwork());
        if (attached) network.updateSaveShares();
        tag.putLong(SHARE, Math.addExact(local, attached ? saveShare : 0));
    }

    @Override
    public CompoundTag writeUpgradeData() {
        CompoundTag tag = new CompoundTag();
        // Mekanism already called takeShare before capturing upgrade data.
        tag.putLong(SHARE, local);
        return tag;
    }

    @Override
    public void parseUpgradeData(CompoundTag tag) {
        read(null, tag);
    }

    @Override
    public void writeUpdateTag(CompoundTag tag) {
        CommonMagicPipeNetwork network = channel();
        float scale = network == null ? Math.min(1F, local / (float) Math.max(1, capacity())) : network.scale();
        tag.putFloat(SCALE, scale);
    }

    @Override
    public void readUpdateTag(CompoundTag tag) {
        float scale = tag.getFloat(SCALE);
        clientScale = Float.isFinite(scale) ? Math.clamp(scale, 0F, 1F) : 0;
    }

    @Override
    public float renderScale() {
        return clientScale;
    }

    @Override
    public int renderColor() {
        return COLOR;
    }
}
