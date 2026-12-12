package com.example.mekanismmagic.integration.common.resource.pipe;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourceTransmitter;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeUpgradeData;
import com.example.mekanismmagic.integration.common.network.MagicPipeRegistries;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import mekanism.api.Action;
import mekanism.common.lib.transmitter.ConnectionType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real shared topology with fourteen typed lumen balances. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MagicPipeLumenGameTests {
    private static final BlockPos FIRST = new BlockPos(1, 2, 2);
    private static final BlockPos MIDDLE = new BlockPos(2, 2, 2);
    private static final BlockPos LAST = new BlockPos(3, 2, 2);

    private MagicPipeLumenGameTests() { }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 260)
    public static void typedSharesSurviveMergeSplitSaveReloadAndTierUpgrade(GameTestHelper helper) {
        place(helper, FIRST);
        place(helper, LAST);
        CompoundTag[] saved = new CompoundTag[3];
        long[] detached = new long[LumenResources.CHANNELS];
        helper.startSequence().thenExecuteAfter(5, () -> {
            seedShare(helper, FIRST, 300, 4, 40, 8, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23);
            seedShare(helper, LAST, 200, 6, 60, 12, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6);
            place(helper, MIDDLE);
        }).thenExecuteAfter(6, () -> {
            MagicPipeLumenChannel merged = channel(pipe(helper, FIRST));
            helper.assertTrue(merged == channel(pipe(helper, LAST)), "Lumen topology did not merge");
            assertTotals(helper, FIRST, "merge", 500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29);
            MagicSourceTransmitter middle = pipe(helper, MIDDLE);
            middle.validateAndTakeShare();
            for (int channel = 0; channel < detached.length; channel++)
                detached[channel] = extension(middle).local(channel);
            middle.validateAndTakeShare();
            for (int channel = 0; channel < detached.length; channel++)
                helper.assertTrue(extension(middle).local(channel) == detached[channel],
                        "Repeated share claim duplicated channel " + channel);
            helper.setBlock(MIDDLE, Blocks.AIR);
        }).thenExecuteAfter(6, () -> {
            helper.assertTrue(channel(pipe(helper, FIRST)) != channel(pipe(helper, LAST)),
                    "Removing center pipe did not split the shared topology");
            long[] expected = {500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29};
            for (int channel = 0; channel < expected.length; channel++) {
                helper.assertTrue(channel(pipe(helper, FIRST)).stored(channel)
                                + channel(pipe(helper, LAST)).stored(channel) + detached[channel]
                                == expected[channel],
                        "Split lost or duplicated lumen channel " + channel);
            }
            place(helper, MIDDLE);
            pipe(helper, MIDDLE).read(helper.getLevel().registryAccess(), shareTag(detached));
        }).thenExecuteAfter(6, () -> {
            assertTotals(helper, FIRST, "rejoined split", 500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29);
            BlockPos[] positions = {FIRST, MIDDLE, LAST};
            for (int i = 0; i < positions.length; i++) saved[i] = pipe(helper, positions[i])
                    .write(helper.getLevel().registryAccess(), new CompoundTag());
            for (BlockPos position : positions) helper.setBlock(position, Blocks.AIR);
        }).thenExecuteAfter(5, () -> {
            BlockPos[] positions = {FIRST, MIDDLE, LAST};
            for (int i = 0; i < positions.length; i++) {
                place(helper, positions[i]);
                pipe(helper, positions[i]).read(helper.getLevel().registryAccess(), saved[i]);
            }
        }).thenExecuteAfter(6, () -> {
            assertTotals(helper, FIRST, "save/reload", 500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29);
            MagicSourceTransmitter middle = pipe(helper, MIDDLE);
            middle.startUpgrading();
            var upgrade = middle.getUpgradeData();
            helper.setBlock(MIDDLE, Blocks.AIR);
            helper.setBlock(MIDDLE, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get());
            pipe(helper, MIDDLE).parseUpgradeData(upgrade);
        }).thenExecuteAfter(6, () -> {
            assertTotals(helper, FIRST, "tier upgrade", 500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29);
            helper.assertTrue(channel(pipe(helper, FIRST)).capacity(0) == 12_000,
                    "Advanced tier did not recompute per-channel finite capacity");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void departingPipeKeepsFrozenUpgradeShareThroughOldNetworkTicks(GameTestHelper helper) {
        place(helper, FIRST);
        MagicSourcePipeUpgradeData[] payload = new MagicSourcePipeUpgradeData[1];
        long[] expected = {500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29};
        helper.startSequence().thenExecuteAfter(5, () -> {
            seedShare(helper, FIRST, expected);
        }).thenExecuteAfter(3, () -> {
            assertTotals(helper, FIRST, "before deterministic upgrade", expected);
            MagicSourceTransmitter departing = pipe(helper, FIRST);
            MagicPipeLumenChannel oldNetwork = channel(departing);
            departing.startUpgrading();
            payload[0] = departing.getUpgradeData();
            CompoundTag frozen = payload[0].resources.copy();
            helper.assertTrue(frozen.equals(departing.getUpgradeData().resources),
                    "Repeated upgrade snapshot claimed another network share");
            // Force the adverse registry ordering: the old topology still
            // contains this segment after its payload has been captured.
            oldNetwork.tickServer();
            oldNetwork.absorbBuffer(departing);
            oldNetwork.updateSaveShares();
            departing.validateAndTakeShare();
            for (int index = 0; index < expected.length; index++) {
                helper.assertTrue(oldNetwork.stored(index) == 0
                                && extension(departing).local(index) == expected[index],
                        "Old topology reclaimed an already-owned upgrade share in channel " + index);
            }
            helper.assertTrue(frozen.equals(payload[0].resources)
                            && frozen.equals(departing.getUpgradeData().resources),
                    "Old topology tick changed the frozen upgrade payload");
            helper.setBlock(FIRST, Blocks.AIR);
            helper.setBlock(FIRST, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get());
            pipe(helper, FIRST).parseUpgradeData(payload[0]);
            pipe(helper, FIRST).parseUpgradeData(payload[0]);
        }).thenExecuteAfter(6, () -> {
            assertTotals(helper, FIRST, "deterministic upgrade", expected);
            // Reapplying the same payload after adoption must not recredit it.
            pipe(helper, FIRST).parseUpgradeData(payload[0]);
        }).thenExecuteAfter(3, () -> {
            assertTotals(helper, FIRST, "repeated upgrade parse", expected);
        }).thenSucceed();
    }

    private static void assertTotals(GameTestHelper helper, BlockPos pos, String stage, long... amounts) {
        MagicPipeLumenChannel channel = channel(pipe(helper, pos));
        for (int index = 0; index < amounts.length; index++)
            helper.assertTrue(channel.stored(index) == amounts[index],
                    "Typed lumen balance changed during " + stage + " in channel " + index
                            + ": expected=" + amounts[index] + ", actual=" + channel.stored(index));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void sameTickChunkReviveReturnsClaimedShareToItsExistingNetwork(GameTestHelper helper) {
        place(helper, FIRST);
        long[] expected = {500, 10, 100, 20, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29};
        helper.startSequence().thenExecuteAfter(5, () -> {
            seedShare(helper, FIRST, expected);
        }).thenExecuteAfter(3, () -> {
            assertTotals(helper, FIRST, "before same-tick revive", expected);
            var tile = (com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeBlockEntity)
                    helper.getBlockEntity(FIRST);
            MagicSourceTransmitter pipe = tile.getTransmitter();
            var previousNetwork = pipe.getTransmitterNetwork();
            MagicPipeLumenChannel contents = channel(pipe);
            tile.chunkAccessibilityChange(false);
            helper.assertTrue(!pipe.isValid(), "Inaccessible pipe remained loaded");
            tile.chunkAccessibilityChange(true);
            helper.assertTrue(pipe.isValid() && pipe.getTransmitterNetwork() == previousNetwork,
                    "Same-tick revive did not exercise Mekanism's retained network path");
            contents.tickServer();
            for (int index = 0; index < expected.length; index++) {
                helper.assertTrue(contents.stored(index) == 0
                                && extension(pipe).local(index) == expected[index],
                        "Network scan released a claim before its physical pipe resumed ticking");
            }
            // Dispatch the actual physical block entity tick, before any
            // registry pass can substitute a freshly constructed network.
            mekanism.common.tile.transmitter.TileEntityTransmitter.tickServer(
                    helper.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
            contents.tickServer();
            assertTotals(helper, FIRST, "same-network revive", expected);
            for (int index = 0; index < expected.length; index++) {
                helper.assertTrue(extension(pipe).local(index) == 0,
                        "Live revived pipe left its claimed share outside the network");
            }
        }).thenExecuteAfter(3, () -> {
            assertTotals(helper, FIRST, "after same-tick revive", expected);
        }).thenSucceed();
    }
    private static void seedShare(GameTestHelper helper, BlockPos pos, long... values) {
        pipe(helper, pos).read(helper.getLevel().registryAccess(), shareTag(values));
    }
    private static CompoundTag shareTag(long... values) {
        CompoundTag tag = new CompoundTag();
        CompoundTag shares = new CompoundTag();
        for (int channel = 0; channel < values.length; channel++) {
            if (values[channel] > 0) shares.putLong(LumenResources.IDS.get(channel).toString(), values[channel]);
        }
        tag.put("magic_pipe_lumen_shares", shares);
        return tag;
    }
    private static void place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
    }
    private static MagicSourceTransmitter pipe(GameTestHelper helper, BlockPos pos) {
        return ((com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeBlockEntity)
                helper.getBlockEntity(pos)).getTransmitter();
    }
    private static MagicPipeLumenTransmitter extension(MagicSourceTransmitter pipe) {
        return MagicPipeResourceHooks.pipeExtension(pipe, MagicPipeLumenTransmitter.class);
    }
    private static MagicPipeLumenChannel channel(MagicSourceTransmitter pipe) {
        return MagicPipeResourceHooks.networkExtension(pipe.getTransmitterNetwork(), MagicPipeLumenChannel.class);
    }
    private static void mode(MagicSourceTransmitter pipe, Direction side, ConnectionType type) {
        pipe.setConnectionTypeRaw(side, type);
        pipe.onModeChange(side);
    }
}
