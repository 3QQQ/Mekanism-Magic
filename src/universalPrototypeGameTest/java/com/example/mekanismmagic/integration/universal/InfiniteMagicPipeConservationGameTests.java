package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeBlockEntity;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeTier;
import com.example.mekanismmagic.integration.common.network.MagicPipeRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InfiniteMagicPipeConservationGameTests {
    private static final BlockPos PIPE = new BlockPos(1, 2, 1);
    private static final int LIMIT = MagicSourcePipeTier.INFINITE.capacity();

    private InfiniteMagicPipeConservationGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void infinitePipeSameTickSaveUsesLiveSourceBalance(GameTestHelper helper) {
        place(helper, PIPE);
        helper.startSequence().thenExecuteAfter(6, () -> {
            var tile = tile(helper, PIPE);
            var pipe = tile.getTransmitter();
            var network = pipe.getTransmitterNetwork();
            helper.assertTrue(network != null && save(helper, tile).getInt("magic_source_save_share") == 0,
                    "Expected a fresh empty infinite pipe");
            helper.assertTrue(network.getBuffer().receiveSource(LIMIT, false) == LIMIT, "Infinite pipe did not fill");
            helper.assertTrue(network.getBuffer().receiveSource(1, false) == 0, "Full pipe accepted excess Source");
            helper.assertTrue(save(helper, tile).getInt("magic_source_save_share") == LIMIT,
                    "A second save in the transfer tick wrote the stale Source share");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void infinitePipeUnloadKeepsSourceReceivedLaterInTheSameTick(GameTestHelper helper) {
        place(helper, PIPE);
        helper.startSequence().thenExecuteAfter(6, () -> {
            var tile = tile(helper, PIPE);
            var network = tile.getTransmitter().getTransmitterNetwork();
            save(helper, tile);
            helper.assertTrue(network.getBuffer().receiveSource(LIMIT, false) == LIMIT, "Infinite pipe did not fill");
            tile.chunkAccessibilityChange(false);
            helper.assertTrue(tile.getTransmitter().getShare().getSource() == LIMIT && network.getStoredLong() == 0,
                    "Chunk unload left the newly received Source in the old network");
            tile.chunkAccessibilityChange(true);
        }).thenExecuteAfter(6, () -> {
            var network = tile(helper, PIPE).getTransmitter().getTransmitterNetwork();
            helper.assertTrue(network != null && network.getStoredLong() == LIMIT,
                    "Reviving the pipe lost or duplicated its Source");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fiveInfinitePipesKeepLongBalancesThroughSaveAndSplit(GameTestHelper helper) {
        var positions = List.of(PIPE, PIPE.east(), PIPE.east(2), PIPE.east(3), PIPE.east(4));
        var middle = positions.get(2);
        positions.forEach(pos -> place(helper, pos));
        helper.startSequence().thenExecuteAfter(6, () -> {
            var network = tile(helper, PIPE).getTransmitter().getTransmitterNetwork();
            helper.assertTrue(network != null && network.getCapacity() == positions.size() * (long) LIMIT,
                    "Infinite pipe network did not form");
            positions.forEach(pos -> helper.assertTrue(network.getBuffer().receiveSource(LIMIT, false) == LIMIT,
                    "Connected pipes rejected volume within long capacity"));
            helper.assertTrue(network.getBuffer().receiveSource(1, false) == 0, "More than full capacity was accepted");
            long total = positions.stream().mapToLong(pos -> save(helper, tile(helper, pos)).getInt("magic_source_save_share")).sum();
            helper.assertTrue(total == positions.size() * (long) LIMIT, "Source shares overflowed a 32-bit total");
            var displaced = tile(helper, middle);
            displaced.getTransmitter().validateAndTakeShare();
            helper.assertTrue(displaced.getTransmitter().getShare().getSource() == LIMIT, "Missing middle pipe share");
            helper.setBlock(middle, Blocks.AIR);
        }).thenExecuteAfter(6, () -> {
            var left = tile(helper, PIPE).getTransmitter().getTransmitterNetwork();
            var right = tile(helper, positions.getLast()).getTransmitter().getTransmitterNetwork();
            helper.assertTrue(left != right && left.getStoredLong() == 2L * LIMIT && right.getStoredLong() == 2L * LIMIT,
                    "Network split lost the remaining four shares");
            place(helper, middle);
            var saved = new CompoundTag();
            saved.putInt("magic_source_save_share", LIMIT);
            tile(helper, middle).getTransmitter().read(helper.getLevel().registryAccess(), saved);
        }).thenExecuteAfter(6, () -> {
            var network = tile(helper, PIPE).getTransmitter().getTransmitterNetwork();
            helper.assertTrue(network == tile(helper, positions.getLast()).getTransmitter().getTransmitterNetwork()
                            && network.getStoredLong() == positions.size() * (long) LIMIT,
                    "Network merge or share reload lost Source above an int total");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void infinitePipeKeepsCommonMagicRejectedByANearFullTarget(GameTestHelper helper) {
        var sinkPos = PIPE.east();
        helper.setBlock(sinkPos, UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get());
        UniversalMagicMachineBlockEntity sink = helper.getBlockEntity(sinkPos);
        var magic = UniversalMagicResources.COMMON;
        int room = 45;
        int capacity = sink.getResourceCapacity(magic);
        helper.assertTrue(sink.insertResource(magic, capacity - room, false) == capacity - room,
                "Target did not receive the initial balance");
        place(helper, PIPE);
        var saved = new CompoundTag();
        saved.putLong("magic_pipe_common_magic_share", 192);
        tile(helper, PIPE).getTransmitter().read(helper.getLevel().registryAccess(), saved);
        helper.startSequence().thenExecuteAfter(8, () -> {
            long held = save(helper, tile(helper, PIPE)).getLong("magic_pipe_common_magic_share");
            helper.assertTrue(sink.getResource(magic) == capacity && held == 192 - room,
                    "The infinite pipe lost Common Magic that the full target could not accept");
        }).thenSucceed();
    }

    private static void place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, MagicPipeRegistries.INFINITE_MAGIC_SOURCE_PIPE_BLOCK.get());
    }

    private static MagicSourcePipeBlockEntity tile(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos);
    }

    private static CompoundTag save(GameTestHelper helper, MagicSourcePipeBlockEntity pipe) {
        return pipe.getTransmitter().write(helper.getLevel().registryAccess(), new CompoundTag());
    }
}
