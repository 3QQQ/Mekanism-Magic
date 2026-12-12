package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.ArrayList;

/** Real registered machines with the official Astral recipe manager, not synthetic fixed yields. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StarlightCondenserGameTests {
    private static final BlockPos FIRST = new BlockPos(2, 2, 2);
    private static final BlockPos SECOND = new BlockPos(4, 2, 2);
    private StarlightCondenserGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void absentAeKeepsPhysicalFluidAndDoesNotCreateNetworkState(GameTestHelper helper) {
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        var tile = place(helper, FIRST);
        tile.setControlType(RedstoneControl.HIGH);
        tile.getNativeEnergyContainer().setEnergy(0);
        tile.getOutputTank().setStack(new FluidStack(nativeFluid(helper), 1234));
        for (int tick = 0; tick < 30; tick++) tile.onUpdateServer();
        CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(tile.getOutputTank().getFluidAmount() == 1234
                        && tile.getNativeEnergyContainer().getEnergy() == 0
                        && !com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks
                        .controls(tile).supported()
                        && !saved.contains("mekanism_magic_resource_ae")
                        && !saved.contains("mekanism_magic_direct_ae"),
                "Absent AE must not export paid fluid, consume FE, expose controls, or create a network node");
        var restored = place(helper, SECOND);
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.getOutputTank().getFluidAmount() == 1234,
                "Physical fluid did not survive a save without AE installed");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void producesRealFluidUnderRoofWithoutNativeLightwell(GameTestHelper helper) {
        var tile = place(helper, FIRST);
        helper.setBlock(FIRST.above(), Blocks.STONE);
        prepare(helper, tile, 8);
        var patternInputs = java.util.List.of(new com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack(
                tile.getCatalystFeed().getStack(), 1));
        helper.assertTrue(!tile.mekanismMagicMatchesPattern(patternInputs, java.util.List.of())
                        && tile.mekanismMagicPlanExternalItemInputs(patternInputs, java.util.List.of()).isEmpty(),
                "Direct external pattern calls must reject an unverified variable-fluid generator");
        long energyBefore = tile.getNativeEnergyContainer().getEnergy();
        for (int i = 0; i < 200; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getOutputTank().getFluidAmount() > 0,
                "A standalone condenser under a roof must produce actual native fluid");
        helper.assertTrue(tile.getOutputTank().getFluid().is(nativeFluid(helper)),
                "Output must be registered Astral liquid starlight, not a scalar proxy");
        helper.assertTrue(tile.getNativeEnergyContainer().getEnergy() < energyBefore,
                "Fluid generation did not pay the registered machine energy price");
        helper.assertTrue(tile.getWorkingCatalyst().getCount() == 1
                        && tile.getCatalystFeed().getCount() == 7,
                "The deterministic fixture must commit exactly one active catalyst");
        helper.assertTrue(tile.getWorkingCatalyst().extractItem(1, Action.SIMULATE,
                        AutomationType.EXTERNAL).isEmpty()
                        && tile.getWorkingCatalyst().extractItem(1, Action.EXECUTE,
                        AutomationType.MANUAL).isEmpty(),
                "A committed catalyst must not become a recoverable infinite sample");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fullTankAndRedstoneDoNotSpendOrAdvanceRandomState(GameTestHelper helper) {
        var tile = place(helper, FIRST);
        prepare(helper, tile, 8);
        tile.getOutputTank().setStack(new FluidStack(nativeFluid(helper), tile.getOutputTank().getCapacity()));
        CompoundTag before = state(helper, tile);
        long energy = tile.getNativeEnergyContainer().getEnergy();
        for (int i = 0; i < 50; i++) tile.onUpdateServer();
        helper.assertTrue(before.getLong("random_state") == state(helper, tile).getLong("random_state")
                        && tile.getNativeEnergyContainer().getEnergy() == energy
                        && tile.getWorkingCatalyst().isEmpty() && tile.getCatalystFeed().getCount() == 8,
                "Blocked output must not debit energy, commit catalysts or advance the random stream");
        tile.getOutputTank().setStack(FluidStack.EMPTY);
        tile.setControlType(RedstoneControl.HIGH);
        for (int i = 0; i < 50; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getOutputTank().isEmpty() && tile.getWorkingCatalyst().isEmpty()
                        && tile.getNativeEnergyContainer().getEnergy() == energy
                        && before.getLong("random_state") == state(helper, tile).getLong("random_state"),
                "Unpowered HIGH redstone mode must stop all new generation trials");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void savedStateContinuesIdenticalCatalystFluidAndRandomStream(GameTestHelper helper) {
        var original = place(helper, FIRST);
        prepare(helper, original, 8);
        for (int i = 0; i < 100; i++) original.onUpdateServer();
        CompoundTag saved = original.saveWithoutMetadata(helper.getLevel().registryAccess());
        var restored = place(helper, SECOND);
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.getOutputTank().getFluidAmount() == original.getOutputTank().getFluidAmount()
                        && ItemStack.isSameItemSameComponents(restored.getWorkingCatalyst().getStack(),
                        original.getWorkingCatalyst().getStack()), "Saved real fluid and committed catalyst were lost");
        for (int i = 0; i < 300; i++) {
            original.onUpdateServer();
            restored.onUpdateServer();
            helper.assertTrue(original.getOutputTank().getFluidAmount() == restored.getOutputTank().getFluidAmount()
                            && original.getCatalystFeed().getCount() == restored.getCatalystFeed().getCount()
                            && original.getWorkingCatalyst().getCount() == restored.getWorkingCatalyst().getCount()
                            && state(helper, original).getLong("random_state")
                            == state(helper, restored).getLong("random_state"),
                    "Normal save/load changed already sampled outcomes or restarted the random stream");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeFluidPortSimulatesAndDrainsWithoutAcceptingInputs(GameTestHelper helper) {
        var tile = place(helper, FIRST);
        tile.getOutputTank().setStack(new FluidStack(nativeFluid(helper), 1000));
        var handler = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                tile.getBlockPos(), Direction.UP);
        helper.assertTrue(handler != null, "Top FLUID side configuration must expose a native fluid handler");
        FluidStack preview = handler.drain(300, IFluidHandler.FluidAction.SIMULATE);
        helper.assertTrue(preview.getAmount() == 300 && tile.getOutputTank().getFluidAmount() == 1000,
                "Fluid simulation modified the producer bank");
        helper.assertTrue(handler.fill(new FluidStack(nativeFluid(helper), 100),
                        IFluidHandler.FluidAction.EXECUTE) == 0, "Producer port accepted an external fill");
        FluidStack drained = handler.drain(300, IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(drained.getAmount() == 300 && tile.getOutputTank().getFluidAmount() == 700,
                "External fluid extraction did not debit exactly the transferred amount");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realDropEventAndPlacementKeepPaidFluidCatalystAndRandomState(GameTestHelper helper) {
        var original = place(helper, FIRST);
        prepare(helper, original, 8);
        for (int i = 0; i < 10; i++) original.onUpdateServer();
        original.getOutputTank().setStack(new FluidStack(nativeFluid(helper),
                original.getOutputTank().getCapacity()));
        // Rejected paid output is normally only a defensive remainder. Seed an
        // already-committed remainder in saved data, then exercise the real
        // drop listener and vanilla item placement restoration paths.
        CompoundTag saved = original.saveWithoutMetadata(helper.getLevel().registryAccess());
        CompoundTag machineState = saved.getCompound(StarlightCondenserBlockEntity.STATE_TAG);
        machineState.put("pending_fluid", new FluidStack(nativeFluid(helper), 137)
                .save(helper.getLevel().registryAccess()));
        saved.put(StarlightCondenserBlockEntity.STATE_TAG, machineState);
        original.loadWithComponents(saved, helper.getLevel().registryAccess());
        original.setControlType(RedstoneControl.HIGH);
        long expectedRandom = state(helper, original).getLong("random_state");
        long expectedTrials = state(helper, original).getLong("trials_completed");
        long expectedEnergy = original.getNativeEnergyContainer().getEnergy();
        ItemStack expectedCatalyst = original.getWorkingCatalyst().getStack().copy();
        int expectedFeed = original.getCatalystFeed().getCount();

        original.setRemoved();
        var position = original.getBlockPos();
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(helper.getLevel(), position.getX(), position.getY(), position.getZ(),
                new ItemStack(AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK, 3)));
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(helper.getLevel(), position,
                original.getBlockState(), original, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem)
                .filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1
                        && drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum() == 3,
                "A multi-item block drop must preserve state in exactly one physical machine");
        ItemStack machineItem = ItemStack.parse(helper.getLevel().registryAccess(),
                stateful.getFirst().save(helper.getLevel().registryAccess())).orElseThrow();
        helper.setBlock(FIRST, Blocks.AIR);
        var restored = place(helper, SECOND);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(helper.getLevel(), null,
                        restored.getBlockPos(), machineItem),
                "Vanilla placement did not restore condenser BLOCK_ENTITY_DATA");
        restored.applyComponentsFromItemStack(machineItem);
        CompoundTag restoredState = state(helper, restored);
        helper.assertTrue(restoredState.getLong("random_state") == expectedRandom
                        && restoredState.getLong("trials_completed") == expectedTrials
                        && FluidStack.parseOptional(helper.getLevel().registryAccess(),
                        restoredState.getCompound("pending_fluid")).getAmount() == 137
                        && ItemStack.isSameItemSameComponents(expectedCatalyst,
                        restored.getWorkingCatalyst().getStack())
                        && restored.getWorkingCatalyst().getCount() == 1
                        && restored.getCatalystFeed().getCount() == expectedFeed
                        && restored.getOutputTank().getFluidAmount() == restored.getOutputTank().getCapacity()
                        && restored.getNativeEnergyContainer().getEnergy() == expectedEnergy,
                "Drop/place lost paid fluid, committed catalyst, reserve, energy or random continuation");
        helper.assertTrue(restored.getWorkingCatalyst().extractItem(1, Action.EXECUTE,
                        AutomationType.EXTERNAL).isEmpty(),
                "Drop/place unlocked a committed catalyst");

        restored.getOutputTank().extract(137, Action.EXECUTE, AutomationType.INTERNAL);
        restored.onUpdateServer();
        restored.onUpdateServer();
        CompoundTag deliveredState = state(helper, restored);
        helper.assertTrue(restored.getOutputTank().getFluidAmount() == restored.getOutputTank().getCapacity()
                        && !deliveredState.contains("pending_fluid")
                        && deliveredState.getLong("random_state") == expectedRandom
                        && deliveredState.getLong("trials_completed") == expectedTrials
                        && restored.getNativeEnergyContainer().getEnergy() == expectedEnergy,
                "Restored paid output must deliver once while paused without rerolling or repaying");
        helper.succeed();
    }

    private static StarlightCondenserBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR);
        for (Direction side : Direction.values()) helper.setBlock(pos.relative(side), Blocks.AIR);
        helper.setBlock(pos, AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK.get());
        var tile = (StarlightCondenserBlockEntity) helper.getBlockEntity(pos);
        tile.getEjector().setOutputData(tile.getConfig());
        return tile;
    }

    private static void prepare(GameTestHelper helper, StarlightCondenserBlockEntity tile, int count) {
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("astralsorcery", "aquamarine"));
        tile.getCatalystFeed().setStack(new ItemStack(item, count));
        CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        CompoundTag data = saved.getCompound(StarlightCondenserBlockEntity.STATE_TAG);
        data.putBoolean("random_initialized", true);
        data.putLong("random_state", 1L);
        saved.put(StarlightCondenserBlockEntity.STATE_TAG, data);
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
    }

    private static net.minecraft.world.level.material.Fluid nativeFluid(GameTestHelper helper) {
        return BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("astralsorcery", "liquid_starlight"));
    }
    private static CompoundTag state(GameTestHelper helper, StarlightCondenserBlockEntity tile) {
        return tile.saveWithoutMetadata(helper.getLevel().registryAccess())
                .getCompound(StarlightCondenserBlockEntity.STATE_TAG);
    }
}
