package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MohistConcurrentGameTests {
    private static final int CPU_BATCH = 128;
    private static final int BURST = 64;
    private static final int BLOCKED_TICKS = 80;
    private static final int VAULT_CAPACITY = 4 * MohistCoreBlockEntity.PATTERN_SLOTS;

    private record Endpoint(MohistCoreBlockEntity core, AEItemKey material, AEItemKey product) { }

    private static Endpoint build(GameTestHelper helper, BlockPos center, Direction front, AEItemKey material, AEItemKey product) {
        var level = helper.getLevel();
        var pos = center.relative(front.getOpposite(), 2);
        level.setBlockAndUpdate(pos, MohistContent.CORE_BLOCK.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, front));
        var core = (MohistCoreBlockEntity) level.getBlockEntity(pos);
        for (var cell : MohistStructure.cells()) {
            level.setBlockAndUpdate(MohistStructure.worldPos(pos, front, cell), MohistStructure.blockFor(cell.part()).defaultBlockState());
        }
        helper.assertTrue(PartHelper.setPart(level, pos.relative(front), null, FakePlayerFactory.getMinecraft(level),
                AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT)) != null, "Cannot wire a second core");
        for (int bank = 0; bank < 4; bank++) {
            var socket = MohistStructure.vaultSockets().get(bank);
            level.setBlockAndUpdate(MohistStructure.worldPos(pos, front, socket), MohistContent.VAULT_BLOCK.get().defaultBlockState());
            for (int slot = 0; slot < MohistCoreBlockEntity.PATTERN_SLOTS; slot++) {
                var input = material.toStack(1);
                if (bank != 0 || slot != 0) input.set(DataComponents.CUSTOM_NAME, Component.literal("Load " + bank + "/" + slot));
                core.vault(bank).setItem(slot, PatternDetailsHelper.encodeProcessingPattern(
                        List.of(GenericStack.fromItemStack(input)), List.of(new GenericStack(product, 1))));
            }
        }
        return new Endpoint(core, material, product);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_concurrent", timeoutTicks = 1600)
    public static void twoCoresAndTwoCpusShareOneFullDrive(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(3, 12, 3));
        var ends = List.of(build(helper, center, Direction.NORTH, AEItemKey.of(Items.STRUCTURE_VOID), AEItemKey.of(Items.GOLD_INGOT)),
                build(helper, center, Direction.SOUTH, AEItemKey.of(Items.STRUCTURE_BLOCK), AEItemKey.of(Items.IRON_INGOT)));
        // An ME drive's front cannot carry a cable. Use the energy cell as the four-way junction.
        level.setBlockAndUpdate(center, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(center.above(), AEBlocks.DRIVE.block().defaultBlockState());
        level.setBlockAndUpdate(center.east(), AEBlocks.CRAFTING_STORAGE_4K.block().defaultBlockState());
        level.setBlockAndUpdate(center.west(), AEBlocks.CRAFTING_STORAGE_4K.block().defaultBlockState());
        var drive = (DriveBlockEntity) level.getBlockEntity(center.above());
        helper.assertTrue(drive.getInternalInventory().insertItem(0, AEItems.ITEM_CELL_1K.stack(), false).isEmpty(), "Disk rejected");
        var first = ends.getFirst().core();
        var source = IActionSource.ofMachine(first);
        var plans = new ArrayList<Future<ICraftingPlan>>();
        var filler = AEItemKey.of(Items.COBBLESTONE);
        var cpuFiller = AEItemKey.of(Items.GRANITE);
        long[] clock = new long[4];
        var times = new ArrayList<Long>();
        var sequence = helper.startSequence().thenWaitUntil(() -> {
            var grid = first.getMainNode().getGrid();
            helper.assertTrue(grid != null && ends.stream().allMatch(end -> end.core().online()
                            && end.core().getMainNode().getGrid() == grid && end.core().publishedCount() == VAULT_CAPACITY
                            && grid.getCraftingService().isCraftable(end.product()))
                            && grid.getCraftingService().getCpus().size() == 2,
                    "Waiting for a grid with two cores: cpus=" + (grid == null ? -1 : grid.getCraftingService().getCpus().size())
                            + ", cores=" + ends.stream().map(end -> end.core().online() + "/" + end.core().publishedCount()
                            + "/" + end.core().missing() + "/" + end.core().patternCapacity()
                            + "/" + (end.core().getMainNode().getGrid() == grid)).toList());
        }).thenExecute(() -> {
            for (var end : ends) {
                helper.assertTrue(first.storage().insert(end.material(), CPU_BATCH, Actionable.MODULATE, source) == CPU_BATCH,
                        "Could not fund CPU batch");
            }
        }).thenExecuteAfter(6, () -> {
            var service = first.getMainNode().getGrid().getCraftingService();
            for (var end : ends) {
                plans.add(service.beginCraftingCalculation(level, () -> source, end.product(), CPU_BATCH, CalculationStrategy.REPORT_MISSING_ITEMS));
            }
        }).thenWaitUntil(() -> helper.assertTrue(plans.stream().allMatch(Future::isDone), "Waiting for simultaneous plans"))
        .thenExecute(() -> {
            var service = first.getMainNode().getGrid().getCraftingService();
            var cpus = List.copyOf(service.getCpus());
            clock[0] = level.getGameTime();
            for (int index = 0; index < plans.size(); index++) {
                try {
                    var plan = plans.get(index).get();
                    helper.assertTrue(!plan.simulation() && plan.missingItems().isEmpty(), "Unexpected simulation");
                    var result = service.submitJob(plan, null, cpus.get(index), false, source);
                    helper.assertTrue(result.successful(), "AE CPU rejected simultaneous job: " + result.errorCode());
                } catch (java.util.concurrent.ExecutionException | InterruptedException error) {
                    throw new IllegalStateException("Plan calculation failed", error);
                }
            }
            helper.assertTrue(cpus.stream().allMatch(cpu -> cpu.isBusy()), "Both CPUs must be active together");
            var storage = first.storage();
            helper.assertTrue(storage.insert(cpuFiller, 1_000_000, Actionable.MODULATE, source) > 0
                            && ends.stream().allMatch(end -> storage.insert(end.product(), 1, Actionable.SIMULATE, source) == 0),
                    "Could not block the physical drive during both CPU jobs");
        }).thenExecuteAfter(100, () -> {
            var storage = first.storage();
            helper.assertTrue(storage.extract(cpuFiller, 1_000_000, Actionable.MODULATE, source) > 0,
                    "Could not resume the shared drive");
        }).thenWaitUntil(() -> {
            var stock = first.storage().getAvailableStacks();
            helper.assertTrue(ends.stream().allMatch(end -> stock.get(end.material()) == 0 && stock.get(end.product()) == CPU_BATCH
                            && !end.core().hasPending()), "CPU batches did not settle exactly once");
        }).thenExecuteAfter(8, () -> {
            clock[1] = level.getGameTime();
            var storage = first.storage();
            for (var end : ends) {
                helper.assertTrue(storage.extract(end.product(), Long.MAX_VALUE, Actionable.MODULATE, source) == CPU_BATCH,
                        "CPU delivery count changed");
            }
            helper.assertTrue(storage.insert(filler, 1_000_000, Actionable.MODULATE, source) > 0
                            && ends.stream().allMatch(end -> storage.insert(end.product(), 1, Actionable.SIMULATE, source) == 0),
                    "Physical disk was not full");
        });
        // Exercise the provider limit separately from CPU throughput. One additional call per controller must fail.
        for (int tick = 0; tick < BLOCKED_TICKS; tick++) {
            int offset = tick * BURST;
            sequence.thenExecuteAfter(1, () -> {
                long started = System.nanoTime();
                for (var end : ends) {
                    var patterns = end.core().getAvailablePatterns();
                    for (int index = 0; index <= BURST; index++) {
                        var pattern = patterns.get((index + offset) % patterns.size());
                        var supply = new KeyCounter();
                        supply.add(pattern.getInputs()[0].getPossibleInputs()[0].what(), 1);
                        helper.assertTrue(end.core().pushPattern(pattern, new KeyCounter[]{supply}) == (index < BURST),
                                "A controller stole the other controller's allowance or exceeded its own");
                    }
                }
                times.add(System.nanoTime() - started);
            });
        }
        sequence.thenExecuteAfter(4, () -> {
            var storage = first.storage();
            var stock = storage.getAvailableStacks();
            helper.assertTrue(ends.stream().allMatch(end -> stock.get(end.product()) == 0 && end.core().hasPending()),
                    "Pending outputs leaked while the shared cell was full");
            clock[2] = level.getGameTime();
            helper.assertTrue(storage.extract(filler, 1_000_000, Actionable.MODULATE, source) > 0, "Missing filler");
        }).thenExecuteAfter(5, () -> {
            // The first empty disk cannot hold both queues. Verify the persisted remainder before adding another disk.
            var stock = first.storage().getAvailableStacks();
            long stored = 0;
            long queued = 0;
            for (var end : ends) {
                var snapshot = end.core().portableState(level.registryAccess());
                var pending = new java.util.LinkedHashMap<appeng.api.stacks.AEKey, Long>();
                MohistCoreBlockEntity.loadKeys(level.registryAccess(),
                        snapshot.getList("pending", net.minecraft.nbt.Tag.TAG_COMPOUND), pending);
                long onDisk = stock.get(end.product());
                long balance = pending.getOrDefault(end.product(), 0L);
                helper.assertTrue(onDisk + balance == BLOCKED_TICKS * BURST,
                        "Partial delivery lost or duplicated product " + end.product() + ": " + onDisk + " + " + balance);
                stored += onDisk;
                queued += balance;
            }
            helper.assertTrue(stored > 0 && queued > 0, "The disk must exercise a partial insert");
            MekanismMagic.LOGGER.info("MOHIST_PARTIAL stored={} queued={}", stored, queued);
            helper.assertTrue(drive.getInternalInventory().insertItem(1, AEItems.ITEM_CELL_1K.stack(), false).isEmpty(), "Second disk rejected");
            clock[3] = level.getGameTime();
        }).thenWaitUntil(() -> {
            var stock = first.storage().getAvailableStacks();
            helper.assertTrue(ends.stream().allMatch(end -> !end.core().hasPending() && stock.get(end.product()) == BLOCKED_TICKS * BURST),
                    "Could not recover both pending-output buffers");
        }).thenExecute(() -> {
            times.sort(Long::compare);
            MekanismMagic.LOGGER.info("MOHIST_DUAL cpus=2 cpuUnits={} cpuTicks={} blockedTicks={} recovered={} drainTicks={} afterDiskTicks={} "
                            + "nsMean={} nsP95={} nsP99={} nsMax={}",
                    2 * CPU_BATCH, clock[1] - clock[0] - 8, BLOCKED_TICKS, BLOCKED_TICKS * BURST * 2, level.getGameTime() - clock[2],
                    level.getGameTime() - clock[3], times.stream().mapToLong(Long::longValue).sum() / times.size(), times.get((times.size() * 95 - 1) / 100),
                    times.get((times.size() * 99 - 1) / 100), times.getLast());
        }).thenExecuteAfter(10, () -> {
            var stock = first.storage().getAvailableStacks();
            helper.assertTrue(ends.stream().allMatch(end -> stock.get(end.material()) == 0 && stock.get(end.product()) == BLOCKED_TICKS * BURST
                    && !end.core().hasPending()), "Recovered orders replayed");
        }).thenSucceed();
    }
}
