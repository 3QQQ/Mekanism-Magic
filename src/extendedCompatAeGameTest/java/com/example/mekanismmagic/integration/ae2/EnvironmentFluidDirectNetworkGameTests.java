package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.goety.DarkRitualMatrixBlockEntity;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Real AE/MekE/Goety nodes and physical fluid cells, with one delegating adversarial storage callback. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EnvironmentFluidDirectNetworkGameTests {
    private static final IActionSource ACTOR = IActionSource.empty();
    private static final AEFluidKey WATER = AEFluidKey.of(new FluidStack(Fluids.WATER, 1));
    private static final AEFluidKey LAVA = AEFluidKey.of(new FluidStack(Fluids.LAVA, 1));
    private static final String REFUNDS = "magic_native_ae_pending_refunds";
    private EnvironmentFluidDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 320)
    public static void realFluidDiskPaysOnlyTheTwoDeficitsAndOutputMasterDoesNotGateSupply(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        tile.getWorkingMedium().setStack(new FluidStack(Fluids.WATER, 200));
        tile.getSecondaryMedium().setStack(new FluidStack(Fluids.LAVA, 900));
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> {
            helper.assertTrue((MachineAeResourceHooks.controls(tile).configuredInputMask() & MachineAeResourceHooks.INPUT_FLUIDS) != 0,
                    "A newly placed matrix did not default its environment-fluid input child ON");
            helper.assertTrue(MachineAeResourceHooks.buttonIdForInput(MachineAeResourceHooks.INPUT_FLUIDS) == 9368,
                    "Environment-fluid input did not receive its independent authenticated button");
            seed(helper, network, WATER, 5_000);
            seed(helper, network, LAVA, 7_000);
            network.setOutputEnabled(false);
            supply(helper, tile, true);
        }).thenWaitUntil(() -> full(helper, tile)).thenExecute(() -> {
            stocks(helper, network, 4_200, 6_900);
            helper.assertTrue(!MachineAeResourceHooks.controls(tile).outputMaster(), "Environment supply reenabled the output master");
            helper.assertTrue(tile.getEnvironmentFluidTanks().size() == 2
                            && tile.getEnvironmentFluidTanks().get(0) == tile.getWorkingMedium()
                            && tile.getEnvironmentFluidTanks().get(1) == tile.getSecondaryMedium(),
                    "Host buffers no longer preserve the existing tank-0/new tank-1 order");
        }).thenIdle(30).thenExecute(() -> {
            full(helper, tile);
            stocks(helper, network, 4_200, 6_900);
            network.assertSingleNode();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 360)
    public static void missingWaterDoesNotStarveAvailableLavaAndAnEmptyCellCannotCreateEitherFluid(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> supply(helper, tile, true))
                .thenIdle(30).thenExecute(() -> {
                    helper.assertTrue(tile.getWorkingMedium().isEmpty() && tile.getSecondaryMedium().isEmpty(),
                            "A powered empty physical cell fabricated an environment fluid");
                    stocks(helper, network, 0, 0);
                    seed(helper, network, LAVA, 7_000);
                }).thenWaitUntil(() -> helper.assertTrue(local(tile, Fluids.LAVA) == 1_000,
                        "Unavailable water starved the physically stored lava"))
                .thenExecute(() -> {
                    helper.assertTrue(local(tile, Fluids.WATER) == 0, "Missing network water appeared in a local buffer");
                    stocks(helper, network, 0, 6_000);
                    seed(helper, network, WATER, 5_000);
                }).thenWaitUntil(() -> full(helper, tile)).thenIdle(25).thenExecute(() -> {
                    stocks(helper, network, 4_000, 6_000);
                    network.assertSingleNode();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 420)
    public static void inputMasterChildAndLegacyMaskSurviveReloadWithoutOutputSideEffects(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> {
            seed(helper, network, WATER, 5_000);
            seed(helper, network, LAVA, 7_000);
        }).thenIdle(25).thenExecute(() -> {
            empty(helper, tile);
            stocks(helper, network, 5_000, 7_000);
            child(helper, tile, false);
            supply(helper, tile, true);
        }).thenIdle(25).thenExecute(() -> {
            empty(helper, tile);
            stocks(helper, network, 5_000, 7_000);
            CompoundTag disabled = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(disabled.copy(), helper.getLevel().registryAccess());
            helper.assertTrue(MachineAeResourceHooks.isEnabled(tile)
                            && !MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.INPUT_FLUIDS),
                    "Reload reset the independently disabled fluid child");
            // A legacy mask is present and intentionally lacks the new bit; it must not be upgraded to ON.
            CompoundTag legacy = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            legacy.putInt("magic_native_ae_input_mask", MachineAeResourceHooks.ALL_INPUT_MASK & ~MachineAeResourceHooks.INPUT_FLUIDS);
            tile.loadWithComponents(legacy.copy(), helper.getLevel().registryAccess());
            tile.loadWithComponents(legacy.copy(), helper.getLevel().registryAccess());
        }).thenIdle(25).thenExecute(() -> {
            empty(helper, tile);
            stocks(helper, network, 5_000, 7_000);
            helper.assertTrue(!MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.INPUT_FLUIDS),
                    "Loading a legacy configured mask silently enabled new fluid withdrawals");
            child(helper, tile, true);
            supply(helper, tile, false);
            CompoundTag masterOff = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(masterOff, helper.getLevel().registryAccess());
            helper.assertTrue(!MachineAeResourceHooks.isEnabled(tile)
                            && (MachineAeResourceHooks.controls(tile).configuredInputMask() & MachineAeResourceHooks.INPUT_FLUIDS) != 0,
                    "Reload conflated the input master with its configured fluid child");
        }).thenIdle(25).thenExecute(() -> {
            empty(helper, tile);
            stocks(helper, network, 5_000, 7_000);
            network.setOutputEnabled(false);
            supply(helper, tile, true);
        }).thenWaitUntil(() -> full(helper, tile)).thenExecute(() -> {
            stocks(helper, network, 4_000, 6_000);
            network.assertSingleNode();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 420)
    public static void swappedBuffersResumeOnlyTheirDeficitsAfterDiskSerializationAndPowerLoss(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        AtomicReference<ItemStack> disk = new AtomicReference<>();
        tile.getWorkingMedium().setStack(new FluidStack(Fluids.LAVA, 900));
        tile.getSecondaryMedium().setStack(new FluidStack(Fluids.WATER, 200));
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> {
            seed(helper, network, WATER, 5_000);
            seed(helper, network, LAVA, 7_000);
            disk.set(network.removeDisk());
            supply(helper, tile, true);
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(local(tile, Fluids.WATER) == 200 && local(tile, Fluids.LAVA) == 900,
                    "A drive with its physical fluid cell removed still supplied environment fluid");
            helper.setBlock(ExtendedAeTestNetwork.ENERGY, Blocks.AIR);
            network.install(ItemStack.parse(helper.getLevel().registryAccess(),
                    disk.get().save(helper.getLevel().registryAccess())).orElseThrow());
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        }).thenIdle(30).thenExecute(() -> {
            helper.assertTrue(local(tile, Fluids.WATER) == 200 && local(tile, Fluids.LAVA) == 900,
                    "An unpowered network supplied or erased a serialized buffer deficit");
            // Offline drives unmount their storage from the grid. Inspect the original cell itself
            // to prove serialization preserved its contents, independently of network visibility.
            var physical = network.drive().getOriginalCellInventory(0);
            helper.assertTrue(physical != null, "The unpowered drive lost its physically installed fluid cell");
            var stored = physical.getAvailableStacks();
            helper.assertTrue(stored.get(WATER) == 5_000 && stored.get(LAVA) == 7_000,
                    "Physical fluid-cell serialization lost stored water/lava while the drive was unpowered: "
                            + stored.get(WATER) + "/" + stored.get(LAVA));
            stocks(helper, network, 0, 0);
            helper.setBlock(ExtendedAeTestNetwork.ENERGY, AEBlocks.CREATIVE_ENERGY_CELL.block());
        }).thenWaitUntil(() -> network.ready(WATER, LAVA)).thenWaitUntil(() -> full(helper, tile))
                .thenIdle(25).thenExecute(() -> {
                    helper.assertTrue(tile.getWorkingMedium().getFluid().is(Fluids.LAVA)
                                    && tile.getSecondaryMedium().getFluid().is(Fluids.WATER),
                            "AE forced fixed water/lava slots instead of preserving existing buffer types");
                    stocks(helper, network, 4_200, 6_900);
                    network.assertSingleNode();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 260)
    public static void outputControlsNeverAdvertiseOrExtractTheTwoEnvironmentBuffers(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        tile.getWorkingMedium().setStack(new FluidStack(Fluids.WATER, 1_000));
        tile.getSecondaryMedium().setStack(new FluidStack(Fluids.LAVA, 1_000));
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> {
            network.setOutputEnabled(true);
            helper.assertTrue((MachineAeResourceHooks.inputSupportMask(tile) & MachineAeResourceHooks.INPUT_FLUIDS) != 0
                            && (MachineAeResourceHooks.outputSupportMask(tile) & MachineAeResourceHooks.OUTPUT_FLUIDS) == 0,
                    "Input-only environment buffers leaked into the fluid-output capability mask");
            helper.assertTrue(!MachineAeResourceHooks.toggleFunction(tile,
                            MachineAeResourceHooks.buttonIdForOutput(MachineAeResourceHooks.OUTPUT_FLUIDS)),
                    "A dark matrix accepted an inapplicable fluid-output button");
        }).thenIdle(40).thenExecute(() -> {
            full(helper, tile);
            stocks(helper, network, 0, 0);
            helper.assertTrue(!MachineAeResourceHooks.isEnabled(tile), "Passive output enabled the input master");
            network.assertSingleNode();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 420)
    public static void failedPhysicalExtractionCallbackPersistsTheExactRefundAndSettlesWithSupplyOff(GameTestHelper helper) {
        var network = network(helper);
        var tile = tile(network);
        AtomicReference<ItemStack> disk = new AtomicReference<>();
        AtomicBoolean callback = new AtomicBoolean();
        helper.startSequence().thenWaitUntil(() -> network.ready(WATER, LAVA)).thenExecute(() -> {
            seed(helper, network, WATER, 1_000);
            supply(helper, tile, true);
            IGrid actualGrid = network.drive().getMainNode().getGrid();
            MEStorage physical = network.storage();
            MEStorage interrupted = new MEStorage() {
                @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource actor) {
                    long extracted = physical.extract(key, amount, mode, actor);
                    if (mode == Actionable.MODULATE && extracted > 0 && WATER.equals(key) && callback.compareAndSet(false, true)) {
                        helper.assertTrue(extracted == 1_000, "Fixture did not physically withdraw the intended 1000 mB");
                        // These are explicit external fixture additions. The extracted original water still belongs
                        // to the transaction and must be refunded, never used to overwrite a callback-created tank.
                        tile.getWorkingMedium().setStack(new FluidStack(Fluids.WATER, 1_000));
                        tile.getSecondaryMedium().setStack(new FluidStack(Fluids.LAVA, 1_000));
                        disk.set(network.removeDisk());
                    }
                    return extracted;
                }
                @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource actor) {
                    return physical.insert(key, amount, mode, actor);
                }
                @Override public Component getDescription() { return Component.literal("Delegating real physical-cell callback"); }
            };
            Ae2EnvironmentFluidNetworkAccess.INSTANCE.tick(tile, withStorage(actualGrid, interrupted), ACTOR);
            helper.assertTrue(callback.get() && disk.get() != null, "The real powered storage extraction callback was not exercised");
            full(helper, tile);
            helper.assertTrue(Ae2MachineResourceAccess.hasPendingRefunds(tile) && pending(helper, tile, "minecraft:water") == 1_000
                            && pending(helper, tile, "minecraft:lava") == 0,
                    "Rejected local acceptance lost the physically extracted typed water instead of persisting its refund");
            supply(helper, tile, false);
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            tile.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            helper.assertTrue(pending(helper, tile, "minecraft:water") == 1_000,
                    "Repeated NBT load merged the same owned fluid refund twice");
        }).thenIdle(25).thenExecute(() -> {
            full(helper, tile);
            helper.assertTrue(pending(helper, tile, "minecraft:water") == 1_000,
                    "A missing physical disk silently settled the refund or discarded its debt");
            network.install(ItemStack.parse(helper.getLevel().registryAccess(),
                    disk.get().save(helper.getLevel().registryAccess())).orElseThrow());
        }).thenWaitUntil(() -> network.ready(WATER, LAVA)).thenWaitUntil(() -> helper.assertTrue(
                        !Ae2MachineResourceAccess.hasPendingRefunds(tile) && network.stored(WATER) == 1_000,
                        "Restoring the physical disk did not settle the original water debt while input supply was OFF"))
                .thenIdle(30).thenExecute(() -> {
                    full(helper, tile);
                    stocks(helper, network, 1_000, 0);
                    helper.assertTrue(network.stored(WATER) + local(tile, Fluids.WATER) == 2_000
                                    && local(tile, Fluids.LAVA) == 1_000 && pending(helper, tile, "minecraft:water") == 0
                                    && !MachineAeResourceHooks.isEnabled(tile),
                            "Refund replay violated conservation of original water plus the explicit callback fixture additions");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    private static ExtendedAeTestNetwork network(GameTestHelper helper) {
        for (String id : new String[]{"ae2", "mekenergistics", "goety"}) helper.assertTrue(ModList.get().isLoaded(id),
                "Environment-fluid acceptance requires the actual third-party runtime: " + id);
        var network = ExtendedAeTestNetwork.place(helper, GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(), true, AEItems.FLUID_CELL_1K.stack());
        var tile = tile(network);
        tile.setControlType(RedstoneControl.HIGH);
        tile.getNativeEnergyContainer().setEnergy(0);
        network.supplyOff();
        return network;
    }

    private static DarkRitualMatrixBlockEntity tile(ExtendedAeTestNetwork network) {
        return (DarkRitualMatrixBlockEntity) network.machine();
    }

    private static void seed(GameTestHelper helper, ExtendedAeTestNetwork network, AEFluidKey key, long amount) {
        helper.assertTrue(network.storage().insert(key, amount, Actionable.MODULATE, ACTOR) == amount,
                "Physical ME fluid cell rejected the environment fixture " + key);
    }

    private static void supply(GameTestHelper helper, DarkRitualMatrixBlockEntity tile, boolean enabled) {
        if (MachineAeResourceHooks.isEnabled(tile) != enabled)
            helper.assertTrue(MachineAeResourceHooks.toggleSupply(tile), "Could not toggle the environment input master");
        helper.assertTrue(MachineAeResourceHooks.isEnabled(tile) == enabled, "Environment input master did not retain its preference");
    }

    private static void child(GameTestHelper helper, DarkRitualMatrixBlockEntity tile, boolean enabled) {
        boolean configured = (MachineAeResourceHooks.controls(tile).configuredInputMask() & MachineAeResourceHooks.INPUT_FLUIDS) != 0;
        if (configured != enabled) helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile,
                        MachineAeResourceHooks.buttonIdForInput(MachineAeResourceHooks.INPUT_FLUIDS)),
                "Could not toggle the independent environment-fluid input child");
        helper.assertTrue(((MachineAeResourceHooks.controls(tile).configuredInputMask() & MachineAeResourceHooks.INPUT_FLUIDS) != 0) == enabled,
                "Environment-fluid child did not retain its preference");
    }

    private static int local(DarkRitualMatrixBlockEntity tile, Fluid fluid) {
        return tile.getEnvironmentFluidTanks().stream().filter(tank -> tank.getFluid().is(fluid)).mapToInt(tank -> tank.getFluidAmount()).sum();
    }

    private static void full(GameTestHelper helper, DarkRitualMatrixBlockEntity tile) {
        helper.assertTrue(local(tile, Fluids.WATER) == 1_000 && local(tile, Fluids.LAVA) == 1_000
                        && tile.getEnvironmentFluidTanks().stream().allMatch(tank -> tank.getFluidAmount() == 1_000),
                "Both distinct environment buffers must contain exactly 1000 mB");
    }

    private static void empty(GameTestHelper helper, DarkRitualMatrixBlockEntity tile) {
        helper.assertTrue(tile.getEnvironmentFluidTanks().stream().allMatch(tank -> tank.isEmpty()), "Disabled environment input changed a local buffer");
    }

    private static void stocks(GameTestHelper helper, ExtendedAeTestNetwork network, long water, long lava) {
        helper.assertTrue(network.stored(WATER) == water && network.stored(LAVA) == lava,
                "Physical disk fluid conservation failed: expected water/lava=" + water + "/" + lava
                        + ", actual=" + network.stored(WATER) + "/" + network.stored(LAVA));
    }

    private static long pending(GameTestHelper helper, DarkRitualMatrixBlockEntity tile, String id) {
        long total = 0;
        for (Tag tag : tile.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(REFUNDS)
                .getList("environment_fluids", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) tag;
            if (entry.getString("id").equals(id)) total += entry.getLong("amount");
        }
        return total;
    }

    /** Only the callback is intercepted. Node, AE energy service and every storage debit/credit remain real. */
    private static IGrid withStorage(IGrid real, MEStorage storage) {
        IStorageService service = real.getStorageService();
        IStorageService delegated = (IStorageService) Proxy.newProxyInstance(IStorageService.class.getClassLoader(),
                new Class<?>[]{IStorageService.class}, (proxy, method, arguments) -> method.getName().equals("getInventory")
                        ? storage : method.invoke(service, arguments));
        return (IGrid) Proxy.newProxyInstance(IGrid.class.getClassLoader(), new Class<?>[]{IGrid.class},
                (proxy, method, arguments) -> method.getName().equals("getStorageService") ? delegated : method.invoke(real, arguments));
    }
}
