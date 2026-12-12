package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondenserBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Astral-specific output tests; hard AE classes stay out of the ordinary no-AE source sets. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralDirectNetworkGameTests {
    private static final IActionSource ACTOR = IActionSource.empty();
    private static final BlockPos RESTORED = new BlockPos(4, 1, 2);
    private AstralDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void condenserExportsThreeNativeFluidTypesWithoutInterfaceOrPatterns(GameTestHelper helper) {
        var network = condenserNetwork(helper, true);
        var tile = condenser(network);
        FluidStack[] outputs = {starlight(1234), new FluidStack(Fluids.WATER, 2345), new FluidStack(Fluids.LAVA, 3456)};
        var sequence = helper.startSequence().thenWaitUntil(() -> network.ready());
        for (FluidStack output : outputs) {
            AEFluidKey key = AEFluidKey.of(output);
            sequence.thenExecute(() -> {
                helper.assertTrue((MachineAeResourceHooks.outputSupportMask(tile) & MachineAeResourceHooks.OUTPUT_FLUIDS) != 0,
                        "Condenser did not expose its actual fluid-output control");
                helper.assertTrue(!tile.mekanismMagicSupportsPatternAutomation(),
                        "Passive fluid return must not enable unverified variable-output patterns");
                tile.getOutputTank().setStack(output.copy());
            }).thenWaitUntil(() -> helper.assertTrue(tile.getOutputTank().isEmpty()
                            && network.stored(key) == output.getAmount(),
                    "A directly connected real ME fluid cell did not receive " + output.getFluid()));
        }
        sequence.thenIdle(25).thenExecute(() -> {
            for (FluidStack output : outputs) helper.assertTrue(network.stored(AEFluidKey.of(output)) == output.getAmount(),
                    "A paid fluid was duplicated, retyped or replayed");
            helper.assertTrue(tile.getNativeEnergyContainer().getEnergy() == 0
                            && !MachineAeResourceHooks.isEnabled(tile) && tile.getWorkingCatalyst().isEmpty(),
                    "Passive output enabled resource supply, spent machine FE, or generated from a sample");
            network.assertSingleNode();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void outputMasterAndFluidKindPauseAndResumeTheSameTank(GameTestHelper helper) {
        var network = condenserNetwork(helper, true);
        var tile = condenser(network);
        var output = starlight(4567);
        var key = AEFluidKey.of(output);
        helper.startSequence().thenWaitUntil(() -> network.ready(key)).thenExecute(() -> {
            network.setOutputEnabled(false);
            flipFluid(helper, tile);
            tile.getOutputTank().setStack(output.copy());
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(tile.getOutputTank().getFluidAmount() == 4567 && network.stored(key) == 0,
                    "Output master OFF did not preserve the local fluid");
            network.setOutputEnabled(true);
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(tile.getOutputTank().getFluidAmount() == 4567 && network.stored(key) == 0,
                    "Fluid kind OFF was ignored when the output master was reenabled");
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(!MachineAeResourceHooks.isOutputEnabled(tile, MachineAeResourceHooks.OUTPUT_FLUIDS),
                    "Saving/reloading reset the per-kind fluid return preference");
            flipFluid(helper, tile);
        }).thenWaitUntil(() -> helper.assertTrue(tile.getOutputTank().isEmpty() && network.stored(key) == 4567,
                "Reenabled fluid output did not deliver the retained real fluid once"))
                .thenIdle(25).thenExecute(() -> {
                    helper.assertTrue(network.stored(key) == 4567, "Reenabling output replayed the paid tank");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 320)
    public static void unpoweredNetworkDoesNotDrainFluidAndResumesOnTheOriginalNode(GameTestHelper helper) {
        var network = condenserNetwork(helper, false);
        var tile = condenser(network);
        var output = starlight(2345);
        var key = AEFluidKey.of(output);
        tile.getOutputTank().setStack(output.copy());
        helper.startSequence().thenIdle(30).thenExecute(() -> {
            helper.assertTrue(tile.getOutputTank().getFluidAmount() == 2345,
                    "An unpowered ME network debited the local fluid tank");
            helper.setBlock(ExtendedAeTestNetwork.ENERGY, AEBlocks.CREATIVE_ENERGY_CELL.block());
        }).thenWaitUntil(() -> network.ready(key))
                .thenWaitUntil(() -> helper.assertTrue(tile.getOutputTank().isEmpty() && network.stored(key) == 2345,
                        "Restoring network power did not deliver the original fluid once"))
                .thenExecute(network::assertSingleNode).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 380)
    public static void fullAndPartlyFreedPhysicalCellNeverLoseOrDuplicateFluid(GameTestHelper helper) {
        var network = condenserNetwork(helper, true);
        var tile = condenser(network);
        AEFluidKey key = AEFluidKey.of(new FluidStack(Fluids.WATER, 1));
        AtomicLong capacity = new AtomicLong();
        helper.startSequence().thenWaitUntil(() -> network.ready(key)).thenExecute(() -> {
            long fill = network.storage().insert(key, Long.MAX_VALUE, Actionable.SIMULATE, ACTOR);
            helper.assertTrue(fill > 4000 && network.storage().insert(key, fill, Actionable.MODULATE, ACTOR) == fill,
                    "Could not fill the real fluid cell to capacity");
            capacity.set(fill);
            tile.getOutputTank().setStack(new FluidStack(Fluids.WATER, 4000));
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(tile.getOutputTank().getFluidAmount() == 4000 && network.stored(key) == capacity.get(),
                    "A full physical cell consumed or duplicated the local fluid");
            helper.assertTrue(network.storage().extract(key, 137, Actionable.MODULATE, ACTOR) == 137,
                    "Could not free the intended partial amount of fluid capacity");
        }).thenWaitUntil(() -> helper.assertTrue(tile.getOutputTank().getFluidAmount() == 3863
                        && network.stored(key) == capacity.get(),
                "The partially freed disk did not accept exactly 137 mB"))
                .thenExecute(() -> {
                    CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
                    tile.loadWithComponents(saved, helper.getLevel().registryAccess());
                    ItemStack disk = network.removeDisk();
                    network.install(ItemStack.parse(helper.getLevel().registryAccess(),
                            disk.save(helper.getLevel().registryAccess())).orElseThrow());
                }).thenWaitUntil(network::ready).thenIdle(25).thenExecute(() -> {
                    helper.assertTrue(tile.getOutputTank().getFluidAmount() == 3863 && network.stored(key) == capacity.get(),
                            "Normal machine/disk reload replayed a partial fluid export");
                    helper.assertTrue(network.storage().extract(key, Long.MAX_VALUE, Actionable.MODULATE, ACTOR) == capacity.get(),
                            "The physical cell's preexisting and newly exported fluids were not conserved");
                }).thenWaitUntil(() -> helper.assertTrue(tile.getOutputTank().isEmpty() && network.stored(key) == 3863,
                        "Remaining fluid did not resume after storage capacity was restored"))
                .thenIdle(25).thenExecute(() -> {
                    helper.assertTrue(network.stored(key) == 3863, "Partial export resumed more than once");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void partialAndRejectedCommitsReserveActualFluidThenRestoreTheExactRemainder(GameTestHelper helper) {
        var tile = placeStandalone(helper, ExtendedAeTestNetwork.MACHINE);
        var extension = new Ae2AstralOutputExtension();
        var output = starlight(1000);
        var key = AEFluidKey.of(output);
        tile.getOutputTank().setStack(output.copy());
        AtomicLong accepted = new AtomicLong();
        AtomicInteger executions = new AtomicInteger();
        extension.export(tile, grid((what, amount, mode) -> {
            helper.assertTrue(key.equals(what), "Network commit was offered the wrong typed fluid");
            if (mode == Actionable.SIMULATE) return amount;
            executions.incrementAndGet();
            helper.assertTrue(tile.getOutputTank().isEmpty() && pending(helper, tile, key) == 1000,
                    "Actual fluid was still locally available or not persistently reserved during commit");
            accepted.addAndGet(137);
            return 137;
        }), ACTOR);
        helper.assertTrue(accepted.get() == 137 && executions.get() == 1
                        && tile.getOutputTank().getFluidAmount() == 863 && pending(helper, tile, key) == 0,
                "A partial MODULATE response did not restore exactly the 863 rejected mB");

        var rejected = placeStandalone(helper, RESTORED);
        rejected.getOutputTank().setStack(output.copy());
        extension.export(rejected, grid((what, amount, mode) -> mode == Actionable.SIMULATE ? amount : 0), ACTOR);
        helper.assertTrue(rejected.getOutputTank().getFluidAmount() == 1000 && pending(helper, rejected, key) == 0,
                "Storage rejection after simulation failed to restore the complete local fluid reservation");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void incompatibleRollbackStaysInPersistentEscrowAndSettlesOnlyOnce(GameTestHelper helper) {
        var tile = placeStandalone(helper, ExtendedAeTestNetwork.MACHINE);
        var extension = new Ae2AstralOutputExtension();
        var output = starlight(1000);
        var key = AEFluidKey.of(output);
        AtomicLong inserted = new AtomicLong();
        tile.getOutputTank().setStack(output.copy());
        extension.export(tile, grid((what, amount, mode) -> {
            if (mode == Actionable.SIMULATE) return amount;
            helper.assertTrue(tile.getOutputTank().isEmpty(), "Commit did not reserve the real tank first");
            tile.getOutputTank().setStack(new FluidStack(Fluids.LAVA, 16000));
            inserted.addAndGet(250);
            return 250;
        }), ACTOR);
        helper.assertTrue(pending(helper, tile, key) == 750
                        && tile.getOutputTank().getFluid().is(Fluids.LAVA)
                        && tile.getOutputTank().getFluidAmount() == 16000,
                "Rollback overwrote callback-created fluid or discarded the still-owned 750 mB");
        CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        var restored = placeStandalone(helper, RESTORED);
        restored.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        restored.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        helper.assertTrue(pending(helper, restored, key) == 750, "Repeated loading duplicated the fluid escrow");
        IGrid accepting = grid((what, amount, mode) -> {
            helper.assertTrue(key.equals(what), "Saved escrow changed its canonical fluid key");
            if (mode == Actionable.MODULATE) inserted.addAndGet(amount);
            return amount;
        });
        helper.assertTrue(Ae2MachineOutputAccess.flushPending(restored, accepting, ACTOR)
                        && Ae2MachineOutputAccess.flushPending(restored, accepting, ACTOR)
                        && pending(helper, restored, key) == 0 && inserted.get() == 1000
                        && restored.getOutputTank().getFluid().is(Fluids.LAVA)
                        && restored.getOutputTank().getFluidAmount() == 16000,
                "Restored fluid escrow was lost, replayed twice or mixed with independent local output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralExtensionLeavesInputTanksAndTheOldDrygmyPaidQueueUntouched(GameTestHelper helper) {
        var extension = new Ae2AstralOutputExtension();
        helper.setBlock(ExtendedAeTestNetwork.MACHINE, AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK.get());
        BlockEntity infusion = helper.getBlockEntity(ExtendedAeTestNetwork.MACHINE);
        helper.setBlock(RESTORED, AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK.get());
        helper.assertTrue(extension.outputMask(infusion) == 0 && extension.outputMask(helper.getBlockEntity(RESTORED)) == 0,
                "Astral output adapter exposed input-only infusion/reaction tanks");
        var drygmy = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "drygmy_simulator"));
        if (drygmy.isEmpty()) {
            helper.succeed();
            return;
        }
        var network = ExtendedAeTestNetwork.place(helper, drygmy.get(), true, AEItems.FLUID_CELL_1K.stack());
        var tile = network.machine();
        network.supplyOff();
        tile.getNativeEnergyContainer().setEnergy(0);
        tile.setControlType(RedstoneControl.HIGH);
        helper.assertTrue(extension.outputMask(tile) == 0, "Astral extension claimed ownership of the old Drygmy output");
        var milk = net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(
                new ItemStack(net.minecraft.world.item.Items.MILK_BUCKET)).orElseThrow();
        var key = AEFluidKey.of(milk);
        helper.startSequence().thenWaitUntil(() -> network.ready(key)).thenExecute(() -> {
            network.setOutputEnabled(false);
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            ListTag paid = new ListTag();
            paid.add(milk.copyWithAmount(1000).save(helper.getLevel().registryAccess()));
            saved.put("drygmy_paid_fluid_outputs", paid);
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        }).thenWaitUntil(() -> helper.assertTrue(network.stored(key) == 1000
                        && tile.saveWithoutMetadata(helper.getLevel().registryAccess())
                        .getList("drygmy_paid_fluid_outputs", Tag.TAG_COMPOUND).isEmpty(),
                "Astral adapter changed the old Drygmy's already-paid queue settlement while output was OFF"))
                .thenIdle(25).thenExecute(() -> {
                    helper.assertTrue(network.stored(key) == 1000 && !MachineAeResourceHooks.controls(tile).outputMaster(),
                            "Old Drygmy settlement replayed or reenabled fresh output");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    private static ExtendedAeTestNetwork condenserNetwork(GameTestHelper helper, boolean powered) {
        var network = ExtendedAeTestNetwork.place(helper, AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK.get(),
                powered, AEItems.FLUID_CELL_1K.stack());
        network.supplyOff();
        var tile = condenser(network);
        tile.setControlType(RedstoneControl.HIGH);
        tile.getNativeEnergyContainer().setEnergy(0);
        tile.getEjector().setOutputData(tile.getConfig());
        return network;
    }

    private static StarlightCondenserBlockEntity condenser(ExtendedAeTestNetwork network) {
        return (StarlightCondenserBlockEntity) network.machine();
    }

    private static StarlightCondenserBlockEntity placeStandalone(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK.get());
        var tile = (StarlightCondenserBlockEntity) helper.getBlockEntity(position);
        tile.setControlType(RedstoneControl.HIGH);
        tile.getNativeEnergyContainer().setEnergy(0);
        tile.getEjector().setOutputData(tile.getConfig());
        return tile;
    }

    private static FluidStack starlight(int amount) {
        return new FluidStack(BuiltInRegistries.FLUID.getOptional(
                ResourceLocation.fromNamespaceAndPath("astralsorcery", "liquid_starlight")).orElseThrow(), amount);
    }

    private static void flipFluid(GameTestHelper helper, BlockEntity tile) {
        helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile,
                        MachineAeResourceHooks.buttonIdForOutput(MachineAeResourceHooks.OUTPUT_FLUIDS)),
                "The server rejected the applicable fluid-output setting");
    }

    private static long pending(GameTestHelper helper, BlockEntity tile, AEKey key) {
        CompoundTag saved = new CompoundTag();
        Ae2MachineOutputAccess.save(tile, saved, helper.getLevel().registryAccess());
        long amount = 0;
        for (Tag entry : saved.getList(Ae2MachineOutputAccess.PENDING_TAG, Tag.TAG_COMPOUND)) {
            GenericStack stack = GenericStack.readTag(helper.getLevel().registryAccess(), (CompoundTag) entry);
            if (stack != null && key.equals(stack.what())) amount += stack.amount();
        }
        return amount;
    }

    /** Adversarial storage changes only the callback; the real output helper still calls AE's poweredInsert. */
    private static IGrid grid(Insertion insertion) {
        MEStorage storage = new MEStorage() {
            @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource actor) {
                return insertion.insert(key, amount, mode);
            }
            @Override public Component getDescription() { return Component.literal("Astral transaction test storage"); }
        };
        IStorageService storageService = (IStorageService) Proxy.newProxyInstance(IStorageService.class.getClassLoader(),
                new Class<?>[]{IStorageService.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("getInventory")) return storage;
                    throw new UnsupportedOperationException(method.toString());
                });
        IEnergyService energyService = (IEnergyService) Proxy.newProxyInstance(IEnergyService.class.getClassLoader(),
                new Class<?>[]{IEnergyService.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("extractAEPower")) return arguments[0];
                    throw new UnsupportedOperationException(method.toString());
                });
        return (IGrid) Proxy.newProxyInstance(IGrid.class.getClassLoader(), new Class<?>[]{IGrid.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getStorageService" -> storageService;
                    case "getEnergyService" -> energyService;
                    default -> throw new UnsupportedOperationException(method.toString());
                });
    }

    @FunctionalInterface private interface Insertion {
        long insert(AEKey key, long amount, Actionable mode);
    }
}
