package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import mekanism.api.SerializationConstants;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.containers.fluid.AttachedFluids;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

/** Actual shared container/pipe ports, native single-tank saves, portable components and real ritual cycles. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyDarkRitualMediumGameTests {
    private static final int VESSEL = 24, RETURNS = 25;
    private GoetyDarkRitualMediumGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void commonFluidPortRoutesBothTypesWithoutDuplicatingAFluidAcrossReserves(GameTestHelper helper) {
        var machine = matrix(helper, MACHINE);
        var port = fluidPort(helper, machine);
        helper.assertTrue(port.getTanks() == 2 && machine.getEnvironmentFluidTanks().size() == 2
                        && machine.getEnvironmentFluidTanks().getFirst() == machine.getWorkingMedium()
                        && machine.getEnvironmentFluidTanks().getLast() == machine.getSecondaryMedium(),
                "Two reserves changed the legacy index-zero tank or omitted the shared port");
        for (var tank : machine.getEnvironmentFluidTanks()) helper.assertTrue(tank.getCapacity() == 1_000,
                "Environment reserves must each be exactly one bucket");
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 1_500), IFluidHandler.FluidAction.SIMULATE) == 1_000,
                "Simulation claimed duplicate same-type reserve capacity");
        assertAmounts(helper, machine, 0, 0);
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 1_500), IFluidHandler.FluidAction.EXECUTE) == 1_000,
                "Shared port filled a second water bank or lost partial acceptance");
        assertAmounts(helper, machine, 1_000, 0);
        helper.assertTrue(port.fill(new FluidStack(Fluids.LAVA, 1_500), IFluidHandler.FluidAction.EXECUTE) == 1_000,
                "Full water reserve blocked the separate lava reserve");
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE) == 0
                        && port.fill(new FluidStack(Fluids.LAVA, 1), IFluidHandler.FluidAction.EXECUTE) == 0,
                "Full reserves accepted overflow");
        helper.assertTrue(port.drain(1_000, IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "An input-only environment port exposed its working medium as a public output");
        assertAmounts(helper, machine, 1_000, 1_000);
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void theSameRealContainerSlotFillsBothBucketOrdersAndReturnsExactlyTwoBuckets(GameTestHelper helper) {
        var waterFirst = matrix(helper, MACHINE);
        var lavaFirst = matrix(helper, OTHER);
        insertTop(helper, waterFirst, waterFirst.getLogicalSlot(VESSEL), new ItemStack(Items.WATER_BUCKET));
        insertTop(helper, lavaFirst, lavaFirst.getLogicalSlot(VESSEL), new ItemStack(Items.LAVA_BUCKET));
        helper.startSequence().thenWaitUntil(() -> {
            assertContainerStep(helper, waterFirst, 1_000, 0, 1);
            assertContainerStep(helper, lavaFirst, 0, 1_000, 1);
        }).thenExecute(() -> {
            insertTop(helper, waterFirst, waterFirst.getLogicalSlot(VESSEL), new ItemStack(Items.LAVA_BUCKET));
            insertTop(helper, lavaFirst, lavaFirst.getLogicalSlot(VESSEL), new ItemStack(Items.WATER_BUCKET));
        }).thenWaitUntil(() -> {
            assertContainerStep(helper, waterFirst, 1_000, 1_000, 2);
            assertContainerStep(helper, lavaFirst, 1_000, 1_000, 2);
        }).thenIdle(5).thenExecute(() -> {
            assertContainerStep(helper, waterFirst, 1_000, 1_000, 2);
            assertContainerStep(helper, lavaFirst, 1_000, 1_000, 2);
            helper.assertTrue(waterFirst.getWorkingMedium().getFluid().is(Fluids.WATER)
                            && lavaFirst.getWorkingMedium().getFluid().is(Fluids.LAVA),
                    "Two bucket orders were silently normalized by overwriting the original tank");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void fullSameTypeAndBlockedReturnNeverConsumeARealBucket(GameTestHelper helper) {
        var full = matrix(helper, MACHINE);
        var blocked = matrix(helper, OTHER);
        helper.assertTrue(fluidPort(helper, full).fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE) == 1_000,
                "Could not prepare one genuinely full reserve");
        var role = full.getLogicalSlot(VESSEL);
        var retainedOutside = insertTopIfAccepted(helper, full, role, new ItemStack(Items.WATER_BUCKET));
        blocked.getLogicalSlot(RETURNS).setStack(new ItemStack(Items.COBBLESTONE, 64));
        insertTop(helper, blocked, blocked.getLogicalSlot(VESSEL), new ItemStack(Items.LAVA_BUCKET));
        helper.startSequence().thenIdle(8).thenExecute(() -> {
            assertAmounts(helper, full, 1_000, 0);
            helper.assertTrue(retainedOutside.getCount() + role.getCount() == 1
                            && (retainedOutside.isEmpty() || retainedOutside.is(Items.WATER_BUCKET))
                            && (role.isEmpty() || role.getStack().is(Items.WATER_BUCKET))
                            && full.getLogicalSlot(RETURNS).isEmpty(),
                    "A full same-type reserve consumed a bucket despite the other empty reserve");
            assertAmounts(helper, blocked, 0, 0);
            helper.assertTrue(blocked.getLogicalSlot(VESSEL).getStack().is(Items.LAVA_BUCKET)
                            && blocked.getLogicalSlot(VESSEL).getCount() == 1
                            && blocked.getLogicalSlot(RETURNS).getStack().is(Items.COBBLESTONE)
                            && blocked.getLogicalSlot(RETURNS).getCount() == 64,
                    "Blocked return committed fluid or consumed/replaced its actual container");
            blocked.getLogicalSlot(RETURNS).setStack(ItemStack.EMPTY);
        }).thenWaitUntil(() -> assertContainerStep(helper, blocked, 0, 1_000, 1)).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void legacySingleTankNbtKeepsEitherOriginalFluidAndPartialAmountsWithoutReplay(GameTestHelper helper) {
        for (Fluid fluid : List.of(Fluids.WATER, Fluids.LAVA)) for (int amount : new int[]{1, 613, 1_000}) {
            var source = matrix(helper, MACHINE);
            source.getWorkingMedium().setStack(new FluidStack(fluid, amount));
            CompoundTag legacy = legacySingleTankSave(helper, source);
            var target = matrix(helper, OTHER);
            target.loadWithComponents(legacy.copy(), helper.getLevel().registryAccess());
            assertLegacyFirst(helper, target, fluid, amount);
            target.getSecondaryMedium().setStack(new FluidStack(fluid == Fluids.WATER ? Fluids.LAVA : Fluids.WATER, 211));
            helper.assertTrue(target.getSecondaryMedium().getFluidAmount() == 211,
                    "Legacy same-instance reload fixture did not contain a stale secondary reserve");
            target.getModuleLibrarySlot(0).setStack(DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.ANIMATION));
            helper.assertTrue(DarkRitualStructureModules.profile(target.getModuleLibrarySlot(0).getStack())
                            .filter(profile -> profile == DarkRitualStructureModules.Profile.ANIMATION).isPresent(),
                    "Legacy same-instance reload fixture did not contain a later-added real library module");
            target.loadWithComponents(legacy.copy(), helper.getLevel().registryAccess());
            assertLegacyFirst(helper, target, fluid, amount);
            helper.assertTrue(target.getModuleLibrarySlot(0).isEmpty(),
                    "Authoritative old native item NBT retained a later-added library slot absent from its saved indices");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void legacySingleImplicitFluidComponentAndOptionalNbtSurviveRealBlockItemPlacement(GameTestHelper helper) {
        try (var owner = new Owner(helper); var profiles = new ProfileServices(helper, owner.player.getGameProfile())) {
            for (Fluid fluid : List.of(Fluids.WATER, Fluids.LAVA)) for (boolean withFluidNbt : new boolean[]{false, true}) {
                var source = matrix(helper, MACHINE);
                source.getWorkingMedium().setStack(new FluidStack(fluid, 827));
                var item = new ItemStack(GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get());
                source.saveToItem(item, helper.getLevel().registryAccess());
                var attached = item.get(MekanismDataComponents.ATTACHED_FLUIDS);
                helper.assertTrue(attached != null && attached.containers().size() == 2,
                        "Native saveToItem did not collect the actual current two-tank fluid component");
                item.set(MekanismDataComponents.ATTACHED_FLUIDS,
                        new AttachedFluids(List.of(attached.containers().getFirst().copy())));
                if (withFluidNbt) item.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(legacySingleTankSave(helper, source)));
                else {
                    var data = item.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
                    data.remove(SerializationConstants.FLUID_TANKS);
                    item.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
                }
                var serialized = ItemStack.parse(helper.getLevel().registryAccess(), item.save(helper.getLevel().registryAccess())).orElseThrow();
                helper.assertTrue(serialized.get(MekanismDataComponents.ATTACHED_FLUIDS).containers().size() == 1,
                        "Old-item fixture accidentally retained the new two-element implicit component");
                helper.getLevel().setBlockAndUpdate(source.getBlockPos(), Blocks.AIR.defaultBlockState());
                var copyForApply = serialized.copy();
                var target = placeActualBlockItem(helper, owner, serialized, OTHER);
                assertLegacyFirst(helper, target, fluid, 827);
                // Reapplying old implicit data is authoritative, never an additive second reservoir.
                target.getSecondaryMedium().setStack(new FluidStack(fluid == Fluids.WATER ? Fluids.LAVA : Fluids.WATER, 211));
                target.applyComponentsFromItemStack(copyForApply);
                target.applyComponentsFromItemStack(copyForApply);
                assertLegacyFirst(helper, target, fluid, 827);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void bothReservesSurviveNewNativeSaveAndActualDroppedItemPlacement(GameTestHelper helper) {
        try (var owner = new Owner(helper); var profiles = new ProfileServices(helper, owner.player.getGameProfile())) {
            var machine = matrix(helper, MACHINE);
            helper.assertTrue(fluidPort(helper, machine).fill(new FluidStack(Fluids.LAVA, 827), IFluidHandler.FluidAction.EXECUTE) == 827
                            && fluidPort(helper, machine).fill(new FluidStack(Fluids.WATER, 613), IFluidHandler.FluidAction.EXECUTE) == 613,
                    "Could not prepare actual two-type partial inventory");
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            assertAmounts(helper, machine, 613, 827);
            var dropped = destroyAndTakeRealDrop(helper, machine);
            var component = dropped.get(MekanismDataComponents.ATTACHED_FLUIDS);
            helper.assertTrue(component != null && component.containers().size() == 2,
                    "Actual drop omitted the two independent implicit fluid containers");
            var restored = placeActualBlockItem(helper, owner, dropped, OTHER);
            assertAmounts(helper, restored, 613, 827);
            helper.assertTrue(restored.getWorkingMedium().getFluid().is(Fluids.LAVA)
                            && restored.getSecondaryMedium().getFluid().is(Fluids.WATER),
                    "Save/item restoration changed the stable legacy/secondary tank indices");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void realForgeThenDeepRitualsReuseBothPaidEnvironmentReservesWithoutConsumingThem(GameTestHelper helper) {
        var owner = trackedOwner(helper);
        var machine = matrix(helper, MACHINE);
        fillBoth(helper, machine);
        machine.getSoulSourceSlot().setStack(totem(1_000));
        var forge = ritual(helper, "medium_forge_cycle", "craft", "forge", "");
        var deep = ritual(helper, "medium_deep_cycle", "craft", "deep", "");
        prepareCycle(machine, DarkRitualStructureModules.Profile.FORGE, new ItemStack(Items.STRING));
        startCycle(helper, machine, owner, forge);
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(forge), () -> tick(machine));
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1 && !machine.isBusy() && machine.getPendingOutputs().isEmpty(),
                    "Waiting for a real Forge ritual completion and physical delivery of its paid output");
        }).thenExecute(() -> {
            assertAmounts(helper, machine, 1_000, 1_000);
            helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 997,
                    "First actual Forge ritual did not pay its native three souls");
            prepareCycle(machine, DarkRitualStructureModules.Profile.DEEP, new ItemStack(Items.STRING));
            startCycle(helper, machine, owner, deep);
        }).thenWaitUntil(() -> {
            withRecipes(helper, List.of(deep), () -> tick(machine));
            helper.assertTrue(owned(machine, Items.DIAMOND) == 2 && !machine.isBusy() && machine.getPendingOutputs().isEmpty(),
                    "Waiting for a real Deep ritual completion and physical delivery of both paid outputs");
        }).thenExecute(() -> {
            assertAmounts(helper, machine, 1_000, 1_000);
            helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 994,
                    "Profile exchange repeated/refunded soul fees or skipped the second ritual");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void fullEnvironmentReservesNeverReplaceRealWaterOrLavaBucketRecipeMaterials(GameTestHelper helper) {
        var owner = trackedOwner(helper);
        var water = matrix(helper, MACHINE);
        var lava = matrix(helper, OTHER);
        var waterRecipe = ritual(helper, "medium_bucket_water", "craft", "deep",
                ",\"ingredients\":[{\"item\":\"minecraft:water_bucket\"}]");
        var lavaRecipe = ritual(helper, "medium_bucket_lava", "craft", "forge",
                ",\"ingredients\":[{\"item\":\"minecraft:lava_bucket\"}]");
        var fixtures = List.of(waterRecipe, lavaRecipe);
        for (var machine : List.of(water, lava)) {
            fillBoth(helper, machine);
            machine.getSoulSourceSlot().setStack(totem(1_000));
            prepareCycle(machine, machine == water ? DarkRitualStructureModules.Profile.DEEP : DarkRitualStructureModules.Profile.FORGE,
                    ItemStack.EMPTY);
            withRecipes(helper, List.of(machine == water ? waterRecipe : lavaRecipe), () -> helper.assertTrue(
                    !whileRunning(machine, () -> machine.configure(owner.player, DarkRitualMatrixContainer.START)),
                    "An environment reserve substituted a missing recipe bucket"));
            helper.assertTrue(machine.getActivationSlot().getCount() == 1
                            && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000,
                    "Rejected missing-bucket start consumed activation or souls");
        }
        insertTop(helper, water, water.getMaterialSlot(0), new ItemStack(Items.WATER_BUCKET));
        insertTop(helper, lava, lava.getMaterialSlot(0), new ItemStack(Items.LAVA_BUCKET));
        startCycle(helper, water, owner, waterRecipe);
        startCycle(helper, lava, owner, lavaRecipe);
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, fixtures, () -> { tick(water); tick(lava); });
            for (var machine : List.of(water, lava)) helper.assertTrue(owned(machine, Items.DIAMOND) == 1
                            && owned(machine, Items.BUCKET) == 1 && machine.getMaterialSlot(0).isEmpty(),
                    "Waiting for real bucket-material consumption, native returned bucket and ritual result");
        }).thenExecute(() -> {
            for (var machine : List.of(water, lava)) {
                assertAmounts(helper, machine, 1_000, 1_000);
                helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 997,
                        "Bucket material fixture omitted its native soul fee");
            }
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void switchingStructureModulesWithNoSupplyCannotInventEitherEnvironmentLiquid(GameTestHelper helper) {
        var owner = trackedOwner(helper);
        var machine = matrix(helper, MACHINE);
        machine.getSoulSourceSlot().setStack(totem(1_000));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        for (var profile : List.of(DarkRitualStructureModules.Profile.FORGE, DarkRitualStructureModules.Profile.DEEP)) {
            prepareCycle(machine, profile, new ItemStack(Items.STRING));
            var fixture = ritual(helper, "medium_empty_" + profile.id(), "craft", profile.id(), "");
            withRecipes(helper, List.of(fixture), () -> helper.assertTrue(!whileRunning(machine,
                            () -> machine.configure(owner.player, DarkRitualMatrixContainer.START)),
                    "Static module invented its required water/lava environment"));
        }
        helper.startSequence().thenIdle(30).thenExecute(() -> {
            assertAmounts(helper, machine, 0, 0);
            helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy
                            && machine.getActivationSlot().getCount() == 1 && machine.getMaterialSlot(0).getCount() == 1
                            && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                            && owned(machine, Items.DIAMOND) == 0 && machine.getLogicalSlot(RETURNS).isEmpty(),
                    "No-source setup fabricated liquid/results/containers or billed an invalid environment");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void partialAndWrongMediaCannotSatisfyAFullOppositeProfile(GameTestHelper helper) {
        var machine = matrix(helper, MACHINE);
        var port = fluidPort(helper, machine);
        helper.assertTrue(port.fill(new FluidStack(Fluids.FLOWING_WATER, 50), IFluidHandler.FluidAction.SIMULATE) == 0
                        && port.fill(new FluidStack(Fluids.FLOWING_WATER, 50), IFluidHandler.FluidAction.EXECUTE) == 0,
                "A source-water/lava-only environment accepted another fluid identity");
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 999), IFluidHandler.FluidAction.EXECUTE) == 999
                        && port.fill(new FluidStack(Fluids.LAVA, 1_000), IFluidHandler.FluidAction.EXECUTE) == 1_000,
                "Partial/full opposite-type fixture did not enter separate reserves");
        var deep = DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.DEEP);
        var forge = DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.FORGE);
        helper.assertTrue(!DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.DEEP, helper.getLevel(), machine.getBlockPos(),
                        deep, ItemStack.EMPTY, machine.getRitualMedium(DarkRitualStructureModules.Profile.DEEP))
                        && DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.FORGE, helper.getLevel(), machine.getBlockPos(),
                        forge, ItemStack.EMPTY, machine.getRitualMedium(DarkRitualStructureModules.Profile.FORGE)),
                "A full wrong-type reserve or partial correct type satisfied Deep, or hid valid Forge lava");
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE) == 1,
                "Could not complete the final real millibucket");
        helper.assertTrue(DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.DEEP, helper.getLevel(), machine.getBlockPos(),
                        deep, ItemStack.EMPTY, machine.getRitualMedium(DarkRitualStructureModules.Profile.DEEP)),
                "Two-profile lookup did not find the now-full correct reserve");
        assertAmounts(helper, machine, 1_000, 1_000);
        helper.succeed();
    }

    private static DarkRitualMatrixBlockEntity matrix(GameTestHelper helper, BlockPos pos) {
        return place(helper, pos, GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(), DarkRitualMatrixBlockEntity.class);
    }
    private static IFluidHandler fluidPort(GameTestHelper helper, DarkRitualMatrixBlockEntity machine) {
        var port = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, machine.getBlockPos(), Direction.UP);
        helper.assertTrue(port != null, "Real top-side fluid capability is absent");
        return port;
    }
    private static void fillBoth(GameTestHelper helper, DarkRitualMatrixBlockEntity machine) {
        var port = fluidPort(helper, machine);
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE) == 1_000
                        && port.fill(new FluidStack(Fluids.LAVA, 1_000), IFluidHandler.FluidAction.EXECUTE) == 1_000,
                "Real shared port did not admit both independently paid working media");
        assertAmounts(helper, machine, 1_000, 1_000);
    }
    private static void assertAmounts(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, int water, int lava) {
        int actualWater = 0, actualLava = 0;
        for (IExtendedFluidTank tank : machine.getEnvironmentFluidTanks()) {
            if (tank.getFluid().is(Fluids.WATER)) actualWater += tank.getFluidAmount();
            else if (tank.getFluid().is(Fluids.LAVA)) actualLava += tank.getFluidAmount();
            else helper.assertTrue(tank.isEmpty(), "Unexpected fluid was converted or mixed into an environment reserve");
        }
        helper.assertTrue(actualWater == water && actualLava == lava,
                "Real medium balance differs: water=" + actualWater + "/" + water + ", lava=" + actualLava + "/" + lava);
    }
    private static void assertContainerStep(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, int water, int lava, int buckets) {
        assertAmounts(helper, machine, water, lava);
        helper.assertTrue(machine.getLogicalSlot(VESSEL).isEmpty() && machine.getLogicalSlot(RETURNS).getStack().is(Items.BUCKET)
                        && machine.getLogicalSlot(RETURNS).getCount() == buckets,
                "Waiting for real shared-slot admission and exactly one return per filled bucket");
    }
    private static ItemStack insertTopIfAccepted(GameTestHelper helper, DarkRitualMatrixBlockEntity machine,
                                                IInventorySlot role, ItemStack stack) {
        var slots = machine.getInventorySlots(Direction.UP);
        int index = slots.indexOf(role);
        var handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, machine.getBlockPos(), Direction.UP);
        helper.assertTrue(handler != null && index >= 0 && index < handler.getSlots() && role.isEmpty(),
                "Real top-side item capability omitted the declared role");
        var simulated = handler.insertItem(index, stack.copy(), true);
        helper.assertTrue(role.isEmpty(), "Item insertion simulation mutated the actual container role");
        var remainder = handler.insertItem(index, stack.copy(), false);
        helper.assertTrue(ItemStack.matches(simulated, remainder)
                        && remainder.getCount() + role.getCount() == stack.getCount(),
                "Real/simulated input admission differed or did not conserve the physical item");
        return remainder;
    }
    private static void insertTop(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, IInventorySlot role, ItemStack stack) {
        helper.assertTrue(insertTopIfAccepted(helper, machine, role, stack).isEmpty()
                        && ItemStack.matches(role.getStack(), stack), "Shared real input port rejected its valid material/container");
    }
    private static CompoundTag legacySingleTankSave(GameTestHelper helper, DarkRitualMatrixBlockEntity machine) {
        var saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess());
        var serialized = saved.getList(SerializationConstants.FLUID_TANKS, Tag.TAG_COMPOUND);
        var legacy = new ListTag();
        for (Tag value : serialized) {
            var record = (CompoundTag) value;
            if (record.getInt(SerializationConstants.TANK) == 0) legacy.add(record.copy());
        }
        helper.assertTrue(legacy.size() == 1 && legacy.getCompound(0).contains(SerializationConstants.STORED),
                "Native serialization did not provide exactly the pre-existing tank-zero record");
        saved.put(SerializationConstants.FLUID_TANKS, legacy);
        return saved;
    }
    private static void assertLegacyFirst(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, Fluid fluid, int amount) {
        helper.assertTrue(machine.getWorkingMedium().getFluid().getFluid() == fluid
                        && machine.getWorkingMedium().getFluidAmount() == amount && machine.getSecondaryMedium().isEmpty(),
                "Old single-tank state was erased, retyped, moved or applied additively");
    }
    private static ItemStack destroyAndTakeRealDrop(GameTestHelper helper, DarkRitualMatrixBlockEntity machine) {
        var captured = new ArrayList<ItemEntity>();
        BlockPos position = machine.getBlockPos().immutable();
        Consumer<BlockDropsEvent> observer = event -> {
            if (event.getLevel() == helper.getLevel() && event.getPos().equals(position)) {
                for (var drop : event.getDrops()) if (drop.getItem().is(GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get().asItem())) captured.add(drop);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockDropsEvent.class, observer);
        try { helper.assertTrue(helper.getLevel().destroyBlock(position, true), "Real machine destruction failed"); }
        finally { NeoForge.EVENT_BUS.unregister(observer); }
        helper.assertTrue(captured.size() == 1 && captured.getFirst().getItem().getCount() == 1,
                "Actual block loot duplicated/omitted the stateful workstation");
        ItemStack actual = captured.getFirst().getItem().copy();
        captured.getFirst().setItem(ItemStack.EMPTY);
        captured.getFirst().discard();
        return ItemStack.parse(helper.getLevel().registryAccess(), actual.save(helper.getLevel().registryAccess())).orElseThrow();
    }
    private static DarkRitualMatrixBlockEntity placeActualBlockItem(GameTestHelper helper, Owner owner, ItemStack stack, BlockPos target) {
        var level = helper.getLevel();
        BlockPos position = helper.absolutePos(target);
        level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
        owner.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(position.below()).add(0, .5, 0), Direction.UP, position.below(), false);
        var result = ((BlockItem) stack.getItem()).place(new BlockPlaceContext(new UseOnContext(owner.player, InteractionHand.MAIN_HAND, hit)));
        helper.assertTrue(result.consumesAction() && level.getBlockEntity(position) instanceof DarkRitualMatrixBlockEntity,
                "Actual BlockItem placement did not restore the machine at its new position");
        var restored = (DarkRitualMatrixBlockEntity) level.getBlockEntity(position);
        restored.setControlType(RedstoneControl.HIGH);
        return restored;
    }
    private static void prepareCycle(DarkRitualMatrixBlockEntity machine, DarkRitualStructureModules.Profile profile, ItemStack material) {
        machine.getStructureModuleSlot().setStack(DarkRitualStructureModules.create(profile));
        machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));
        machine.getMaterialSlot(0).setStack(material);
    }
    private static void startCycle(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, Owner owner, RecipeHolder<?> fixture) {
        withRecipes(helper, List.of(fixture), () -> helper.assertTrue(whileRunning(machine,
                        () -> machine.configure(owner.player, DarkRitualMatrixContainer.START)),
                "Actual paid ritual did not start with its corresponding retained medium: " + fixture.id()));
    }
    private static Owner trackedOwner(GameTestHelper helper) {
        var owner = new Owner(helper);
        var closed = new AtomicBoolean();
        helper.testInfo.addListener(new GameTestListener() {
            private void close() { if (closed.compareAndSet(false, true)) owner.close(); }
            @Override public void testStructureLoaded(GameTestInfo test) { }
            @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
            @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
        });
        return owner;
    }

    /** GameTestServer omits the vanilla profile cache required by real Mekanism placement ownership. */
    private static final class ProfileServices implements AutoCloseable {
        private final MinecraftServer server;
        private java.lang.reflect.Field servicesField;
        private Services previous;
        private Path directory;
        private GameProfileCache cache;

        ProfileServices(GameTestHelper helper, GameProfile operator) {
            server = helper.getLevel().getServer();
            try {
                servicesField = MinecraftServer.class.getDeclaredField("services");
                servicesField.setAccessible(true);
                previous = (Services) servicesField.get(server);
                directory = Files.createTempDirectory("goety-medium-gametest-profiles-");
                Path file = directory.resolve("usercache.json");
                // Keep the server's actual repository, session service and signing keys. No fake player/name lookup.
                cache = new GameProfileCache(previous.profileRepository(), file.toFile());
                cache.add(operator);
                helper.assertTrue(Files.isRegularFile(file)
                                && new GameProfileCache(previous.profileRepository(), file.toFile()).get(operator.getId()).filter(operator::equals).isPresent(),
                        "Actual vanilla profile cache did not persist the test operator");
                servicesField.set(server, new Services(previous.sessionService(), previous.servicesKeySet(), previous.profileRepository(), cache));
                helper.assertTrue(server.getProfileCache() == cache
                                && mekanism.common.util.MekanismUtils.getLastKnownUsername(operator.getId()).equals(operator.getName()),
                        "Real Mekanism ownership lookup cannot resolve the actual test operator");
            } catch (ReflectiveOperationException | java.io.IOException failure) {
                close();
                throw new AssertionError("Cannot initialize the GameTestServer's missing vanilla profile service", failure);
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        @Override public void close() {
            try {
                if (servicesField != null && previous != null) servicesField.set(server, previous);
            } catch (IllegalAccessException failure) {
                throw new AssertionError("Cannot restore original GameTestServer services", failure);
            } finally {
                if (cache != null) cache.clearExecutor();
                if (directory != null) {
                    try {
                        Files.deleteIfExists(directory.resolve("usercache.json"));
                        Files.deleteIfExists(directory);
                    } catch (java.io.IOException failure) {
                        MekanismMagic.LOGGER.warn("Could not remove temporary Goety medium test profile cache {}", directory, failure);
                    }
                }
            }
        }
    }
}
