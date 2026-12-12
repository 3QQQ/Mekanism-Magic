package com.example.mekanismmagic.integration.common.resource.pipe;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeBlockEntity;
import com.example.mekanismmagic.integration.arsnouveau.MagicSourceTransmitter;
import com.example.mekanismmagic.integration.common.network.MagicPipeRegistries;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResourceCapabilities;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralLumenBuffer;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import mekanism.api.Action;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Test-only finite typed endpoints on real physical pipes; no runtime synthetic inventories. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class LumenTransportGameTests {
    private static final Map<BlockEntity, Bank> BANKS = new WeakHashMap<>();
    private static final BlockPos SOURCE = new BlockPos(1, 2, 3);
    private static final BlockPos FIRST = new BlockPos(2, 2, 3);
    private static final BlockPos LAST = new BlockPos(3, 2, 3);
    private static final BlockPos SINK = new BlockPos(4, 2, 3);
    private LumenTransportGameTests() { }

    @SubscribeEvent public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(LumenResourceCapabilities.LUMEN, BlockEntityType.BARREL,
                (tile, side) -> BANKS.get(tile));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void nativeMachinePortsUseTheirSingleActualInventoryAndPhysicalSides(GameTestHelper helper) {
        BlockPos donorPos = new BlockPos(1, 3, 3), firstPos = new BlockPos(1, 2, 3);
        BlockPos lastPos = new BlockPos(2, 2, 3), receiverPos = new BlockPos(2, 1, 3);
        helper.setBlock(donorPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism_magic:lumen_generator")));
        helper.setBlock(receiverPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism_magic:tree_beacon_harvester")));
        AstralAdvancedMachineBlockEntity donor = helper.getBlockEntity(donorPos), receiver = helper.getBlockEntity(receiverPos);
        donor.setControlType(RedstoneControl.HIGH); receiver.setControlType(RedstoneControl.HIGH);
        var firstId = LumenResources.IDS.getFirst(); var lastId = LumenResources.IDS.getLast();
        helper.assertTrue(donor.lumen().fill(AstralLumenBuffer.resolve(firstId).stack(777), ILumenHandler.Action.EXECUTE) == 777
                        && donor.lumen().fill(AstralLumenBuffer.resolve(lastId).stack(6), ILumenHandler.Action.EXECUTE) == 6,
                "Actual native source fixture was rejected");
        helper.setBlock(firstPos, MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
        helper.setBlock(lastPos, MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
        mode(pipe(helper, firstPos), Direction.UP, ConnectionType.PULL);
        mode(pipe(helper, lastPos), Direction.DOWN, ConnectionType.PUSH);
        helper.startSequence().thenExecuteAfter(28, () -> {
            helper.assertTrue(donor.getStoredLumen(firstId) == 0 && receiver.getStoredLumen(firstId) == 777
                            && receiver.lumen().amount(AstralLumenBuffer.resolve(firstId)) == 777
                            && donor.getStoredLumen(lastId) == 6 && receiver.getStoredLumen(lastId) == 0,
                    "Native sided ports used a duplicate inventory, drained an unselected bank or changed point units");
            helper.assertTrue(!receiver.canInputLumen(firstId, Direction.DOWN)
                            && !donor.canOutputLumen(firstId, Direction.UP),
                    "Typed capability bridge bypassed original physical side restrictions");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void fourteenTypesUseFiniteOrderedBanksAndDoNotConvertFlasks(GameTestHelper helper) {
        Bank source = fixture(helper, SOURCE, true, -1);
        Bank sink = fixture(helper, SINK, false, -1);
        long[] amounts = new long[LumenResources.CHANNELS];
        for (int i = 0; i < amounts.length; i++) source.values[i] = amounts[i] = 501 + i;
        pipes(helper);
        helper.startSequence().thenExecuteAfter(3, () -> {
            helper.assertTrue(sink.values[13] == 0, "Ordered transport skipped directly to the last type");
        }).thenExecuteAfter(90, () -> {
            for (int i = 0; i < amounts.length; i++) helper.assertTrue(source.values[i] == 0
                            && sink.values[i] == amounts[i] && channel(helper).stored(i) == 0,
                    "Native integer points were lost, multiplied by 500, mixed or duplicated in channel " + i + diagnostics(helper, source, sink, i));
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void singleLastTypeConsumerIsReachedAndNoneModeStopsExtraction(GameTestHelper helper) {
        Bank source = fixture(helper, SOURCE, true, -1);
        Bank sink = fixture(helper, SINK, false, 13);
        source.values[0] = 611;
        source.values[13] = 713;
        pipes(helper);
        mode(pipe(helper, FIRST), Direction.WEST, ConnectionType.NONE);
        helper.startSequence().thenExecuteAfter(22, () -> {
            helper.assertTrue(source.values[13] == 713 && sink.values[13] == 0,
                    "NONE connection extracted from a real finite source");
            mode(pipe(helper, FIRST), Direction.WEST, ConnectionType.PULL);
        }).thenExecuteAfter(40, () -> {
            helper.assertTrue(source.values[0] == 611 && source.values[13] == 0 && sink.values[13] == 713,
                    "Consumer accepting only Prismatic was starved by fourteen-type cursor or drained an unsupported type" + diagnostics(helper, source, sink, 13));
            for (int i = 0; i < LumenResources.CHANNELS; i++) helper.assertTrue(channel(helper).stored(i) == 0,
                    "Unsupported lumen remained speculatively drained into pipe channel " + i);
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void consumerThresholdAndFullBankDoNotDrainBlockedType(GameTestHelper helper) {
        Bank source = fixture(helper, SOURCE, true, -1);
        Bank sink = fixture(helper, SINK, false, -1);
        source.values[0] = 311; source.values[1] = 433;
        sink.values[0] = 10_000;
        sink.threshold = 200;
        pipes(helper);
        helper.startSequence().thenExecuteAfter(35, () -> {
            helper.assertTrue(source.values[0] == 311 && sink.values[0] == 10_000
                            && source.values[1] == 233 && sink.values[1] == 200,
                    "Pipe ignored native simulated threshold/full-bank rejection or failed to switch typed banks");
            sink.threshold = 10_000;
        }).thenExecuteAfter(35, () -> {
            helper.assertTrue(source.values[0] == 311 && source.values[1] == 0 && sink.values[1] == 433,
                    "Raising receiver threshold failed to resume the same finite amount");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void partialInsertCallbackUpgradesEveryPhysicalSegmentWithoutCopyingTheReservedBalance(GameTestHelper helper) {
        fixture(helper, SOURCE, true, -1); Bank sink = fixture(helper, SINK, false, -1); pipes(helper);
        sink.executeLimit = 5; AtomicBoolean callback = new AtomicBoolean();
        sink.afterInsert = () -> {
            if (callback.getAndSet(true)) return;
            sink.threshold = 5; upgradeBoth(helper);
        };
        var seed = new net.minecraft.nbt.CompoundTag(); var shares = new net.minecraft.nbt.CompoundTag(); shares.putLong(LumenResources.IDS.getFirst().toString(), 500); seed.put("magic_pipe_lumen_shares", shares);
        pipe(helper, FIRST).read(helper.getLevel().registryAccess(), seed);
        helper.startSequence().thenExecuteAfter(35, () -> {
            helper.assertTrue(callback.get() && sink.values[0] == 5, "Did not execute the real endpoint's partial-insert topology callback");
            helper.assertTrue(totalOnPhysicalPipes(helper, 0) == 495, "Reserved Lumen was copied into frozen upgrade payloads or its rejected remainder was lost");
            for (int channel = 0; channel < LumenResources.CHANNELS; channel++) helper.assertTrue(channel(helper).stored(channel) >= 0, "A departing network became a negative resource bank");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void extractionCallbackUpgradesEveryPhysicalSegmentAndCreditsTheNewOwnerNotAnOrphanNetwork(GameTestHelper helper) {
        Bank source = fixture(helper, SOURCE, true, -1), sink = fixture(helper, SINK, false, -1); source.values[0] = 500; source.executeLimit = 31; pipes(helper);
        AtomicBoolean callback = new AtomicBoolean(); source.afterExtract = () -> {
            if (callback.getAndSet(true)) return;
            source.outputDisabled = true; upgradeBoth(helper);
        };
        helper.startSequence().thenExecuteAfter(35, () -> {
            helper.assertTrue(callback.get() && source.values[0] == 469 && sink.values[0] == 31,
                    "Actual finite extraction result was credited to an orphan network or changed integer units");
            helper.assertTrue(totalOnPhysicalPipes(helper, 0) == 0 && source.values[0] + sink.values[0] == 500,
                    "Callback upgrade lost or duplicated extracted native points");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void frozenUpgradeOwnerRecoversSavedTransferCreditAfterEveryOldSegmentIsGone(GameTestHelper helper) {
        Bank source = fixture(helper, SOURCE, true, -1), sink = fixture(helper, SINK, false, -1); source.values[0] = 500; source.executeLimit = 31; pipes(helper);
        var payload = new com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeUpgradeData[2];
        AtomicBoolean callback = new AtomicBoolean(); source.afterExtract = () -> {
            if (callback.getAndSet(true)) return; source.outputDisabled = true;
            var first = pipe(helper, FIRST); var last = pipe(helper, LAST); first.startUpgrading(); last.startUpgrading();
            payload[0] = first.getUpgradeData(); payload[1] = last.getUpgradeData(); helper.setBlock(FIRST, Blocks.AIR); helper.setBlock(LAST, Blocks.AIR);
        };
        helper.startSequence().thenExecuteAfter(12, () -> {
            helper.assertTrue(callback.get() && payload[0] != null && source.values[0] == 469 && sink.values[0] == 0, "Did not exercise frozen payloads after all physical owners departed");
            var ledger = MagicPipeLumenTransfers.get(helper.getLevel()); var serialized = ledger.save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess());
            var owner = payload[0].resources.getUUID("magic_pipe_lumen_owner"); var copy = MagicPipeLumenTransfers.load(serialized, helper.getLevel().registryAccess());
            helper.assertTrue(copy.hasPending(owner) && !copy.quarantined(owner)
                            && serialized.equals(copy.save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess())),
                    "World-persisted settled credit was lost, reinterpreted as a new extraction or not tied to the frozen owner");
            helper.setBlock(FIRST, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get()); helper.setBlock(LAST, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get());
            pipe(helper, FIRST).parseUpgradeData(payload[0]); pipe(helper, LAST).parseUpgradeData(payload[1]);
        }).thenExecuteAfter(30, () -> {
            helper.assertTrue(source.values[0] == 469 && sink.values[0] == 31 && totalOnPhysicalPipes(helper, 0) == 0,
                    "Delayed physical owner did not recover precisely its one saved credit");
            helper.assertTrue(!MagicPipeLumenTransfers.get(helper.getLevel()).hasPending(payload[0].resources.getUUID("magic_pipe_lumen_owner")), "A normal settled ticket was retained for replay after being claimed");
        }).thenSucceed();
    }

    private static void upgradeBoth(GameTestHelper helper) {
        var first = pipe(helper, FIRST); var last = pipe(helper, LAST); first.startUpgrading(); last.startUpgrading();
        var firstData = first.getUpgradeData(); var lastData = last.getUpgradeData();
        helper.setBlock(FIRST, Blocks.AIR); helper.setBlock(LAST, Blocks.AIR);
        helper.setBlock(FIRST, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get()); helper.setBlock(LAST, MagicPipeRegistries.ADVANCED_MAGIC_SOURCE_PIPE_BLOCK.get());
        pipe(helper, FIRST).parseUpgradeData(firstData); pipe(helper, LAST).parseUpgradeData(lastData);
    }
    private static long totalOnPhysicalPipes(GameTestHelper helper, int channel) {
        var first = pipe(helper, FIRST); var last = pipe(helper, LAST);
        var left = MagicPipeResourceHooks.networkExtension(first.getTransmitterNetwork(), MagicPipeLumenChannel.class);
        var right = MagicPipeResourceHooks.networkExtension(last.getTransmitterNetwork(), MagicPipeLumenChannel.class);
        var a = MagicPipeResourceHooks.pipeExtension(first, MagicPipeLumenTransmitter.class); var b = MagicPipeResourceHooks.pipeExtension(last, MagicPipeLumenTransmitter.class);
        return left.stored(channel) + (left == right ? 0 : right.stored(channel)) + a.local(channel) + b.local(channel);
    }
    private static String diagnostics(GameTestHelper helper, Bank source, Bank sink, int index) {
        var first = pipe(helper, FIRST); var last = pipe(helper, LAST); var network = channel(helper);
        var a = MagicPipeResourceHooks.pipeExtension(first, MagicPipeLumenTransmitter.class); var b = MagicPipeResourceHooks.pipeExtension(last, MagicPipeLumenTransmitter.class);
        var ledger = MagicPipeLumenTransfers.get(helper.getLevel()).save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess());
        return " [source=" + source.values[index] + ",sink=" + sink.values[index] + ",network=" + network.stored(index)
                + ",cursor=" + network.currentChannel() + ",local=" + a.local(index) + "/" + b.local(index)
                + ",owners=" + a.ownerId() + "/" + b.ownerId() + ",tickets=" + ledger + "]";
    }

    private static Bank fixture(GameTestHelper helper, BlockPos position, boolean output, int accepted) {
        helper.setBlock(position, Blocks.BARREL);
        BlockEntity tile = helper.getBlockEntity(position);
        Bank bank = new Bank(output, accepted);
        BANKS.put(tile, bank);
        helper.getLevel().invalidateCapabilities(tile.getBlockPos());
        return bank;
    }
    private static void pipes(GameTestHelper helper) {
        helper.setBlock(FIRST, MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
        helper.setBlock(LAST, MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
        mode(pipe(helper, FIRST), Direction.WEST, ConnectionType.PULL);
        mode(pipe(helper, LAST), Direction.EAST, ConnectionType.PUSH);
    }
    private static MagicSourceTransmitter pipe(GameTestHelper helper, BlockPos position) {
        return ((MagicSourcePipeBlockEntity) helper.getBlockEntity(position)).getTransmitter();
    }
    private static MagicPipeLumenChannel channel(GameTestHelper helper) {
        return MagicPipeResourceHooks.networkExtension(pipe(helper, FIRST).getTransmitterNetwork(), MagicPipeLumenChannel.class);
    }
    private static void mode(MagicSourceTransmitter pipe, Direction side, ConnectionType mode) {
        pipe.setConnectionTypeRaw(side, mode); pipe.onModeChange(side);
    }
    private static final class Bank implements LumenResourceHost {
        final long[] values = new long[LumenResources.CHANNELS];
        final boolean output;
        final int accepted;
        int threshold = 10_000;
        int executeLimit = Integer.MAX_VALUE;
        boolean outputDisabled;
        Runnable afterInsert = () -> { }, afterExtract = () -> { };
        Bank(boolean output, int accepted) { this.output = output; this.accepted = accepted; }
        public long getStoredLumen(ResourceLocation id) { int c = LumenResources.channel(id); return c < 0 ? 0 : values[c]; }
        public long getLumenCapacity(ResourceLocation id) { return LumenResources.contains(id) ? 10_000 : 0; }
        public boolean canInputLumen(ResourceLocation id, Direction side) {
            int c = LumenResources.channel(id); return !output && c >= 0 && (accepted < 0 || c == accepted);
        }
        public boolean canOutputLumen(ResourceLocation id, Direction side) { return output && !outputDisabled && LumenResources.contains(id); }
        public long insertLumen(ResourceLocation id, long request, Action action) {
            if (!canInputLumen(id, null)) return 0;
            int c = LumenResources.channel(id);
            long amount = Math.max(0, Math.min(request, Math.max(0, threshold - values[c])));
            if (action.execute()) { amount = Math.min(amount, executeLimit); values[c] += amount; afterInsert.run(); }
            return amount;
        }
        public long extractLumen(ResourceLocation id, long request, Action action) {
            if (!canOutputLumen(id, null)) return 0;
            int c = LumenResources.channel(id); long amount = Math.max(0, Math.min(request, values[c]));
            if (action.execute()) { amount = Math.min(amount, executeLimit); values[c] -= amount; afterExtract.run(); }
            return amount;
        }
    }
}
