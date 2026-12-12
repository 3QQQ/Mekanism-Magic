package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumRecipeCatalog;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Real world ticks, real Malum recipes and a physical ME drive; never invokes a protected processing tick. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumDirectNetworkGameTests {
    private MalumDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1_600)
    public static void actualInfusionRetainsComponentsWhileOutputOffThenExportsOnce(GameTestHelper helper) {
        verifyDependencies(helper);
        var catalog = MalumRecipeCatalog.snapshot(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
        var recipe = catalog.recipes().stream().filter(MalumInfusionRecipe::carriesComponents)
                .filter(candidate -> !candidate.primary().examples().isEmpty()).findFirst().orElseThrow();
        ItemStack primary = named(recipe.primary().examples().getFirst(), "AE infusion primary");
        ItemStackHandler inventory = inventory();
        inventory.setStackInSlot(0, primary);
        List<MalumInfusionRecipe.Demand> demands = new ArrayList<>(recipe.extras());
        demands.addAll(recipe.spirits());
        for (int index = 0; index < demands.size(); index++) {
            inventory.setStackInSlot(index + 1, demands.get(index).examples().getFirst());
        }
        ItemStack expected = recipe.prepare(helper.getLevel(), inventory).orElseThrow().output();
        helper.assertTrue(primary.get(DataComponents.CUSTOM_NAME).equals(expected.get(DataComponents.CUSTOM_NAME))
                        && primary.get(DataComponents.CUSTOM_DATA).equals(expected.get(DataComponents.CUSTOM_DATA)),
                "The actual native infusion preview did not carry its primary's custom components");
        run(helper, new Job(MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK.get(), inputs(inventory), expected));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1_600)
    public static void actualRuneWaitsWithOutputOffThenExportsOnceWithoutAdvertisingPatterns(GameTestHelper helper) {
        verifyDependencies(helper);
        var recipe = MalumRecipeCatalog.snapshot(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess())
                .runicRecipes().getFirst();
        ItemStackHandler inventory = inventory();
        inventory.setStackInSlot(0, recipe.primary().examples().getFirst());
        inventory.setStackInSlot(1, recipe.secondary().examples().getFirst());
        ItemStack expected = recipe.prepare(inventory).orElseThrow().output();
        run(helper, new Job(MalumRegistries.RUNIC_INSCRIBER_BLOCK.get(), inputs(inventory), expected));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1_600)
    public static void actualRepairRetainsDamageAndComponentsWhileOutputOffThenExportsOnce(GameTestHelper helper) {
        verifyDependencies(helper);
        var catalog = MalumRecipeCatalog.snapshot(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
        var recipe = catalog.repairRecipes().stream().filter(candidate -> candidate.examples().stream()
                .anyMatch(example -> example.input().isDamageableItem())).findFirst().orElseThrow();
        ItemStack target = named(recipe.examples().stream().map(example -> example.input())
                .filter(ItemStack::isDamageableItem).findFirst().orElseThrow(), "AE repair target");
        target.setDamageValue(Math.max(1, target.getMaxDamage() - 1));
        ItemStackHandler inventory = inventory();
        inventory.setStackInSlot(0, target);
        List<MalumInfusionRecipe.Demand> demands = new ArrayList<>();
        demands.add(recipe.material());
        demands.addAll(recipe.spirits());
        for (int index = 0; index < demands.size(); index++) {
            inventory.setStackInSlot(index + 1, demands.get(index).examples().getFirst());
        }
        ItemStack expected = recipe.prepare(inventory).orElseThrow().output();
        helper.assertTrue(expected.getDamageValue() < target.getDamageValue()
                        && target.get(DataComponents.CUSTOM_NAME).equals(expected.get(DataComponents.CUSTOM_NAME))
                        && target.get(DataComponents.CUSTOM_DATA).equals(expected.get(DataComponents.CUSTOM_DATA)),
                "The native repair fixture does not perform a component-preserving durability repair");
        run(helper, new Job(MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK.get(), inputs(inventory), expected));
    }

    private static void run(GameTestHelper helper, Job job) {
        ExtendedAeTestNetwork network = ExtendedAeTestNetwork.place(helper, job.block(), true, AEItems.ITEM_CELL_1K.stack());
        NativeMagicMachineBlockEntity machine = network.machine();
        machine.setControlType(RedstoneControl.DISABLED);
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        network.supplyOff();
        network.setOutputEnabled(false);
        AEItemKey outputKey = AEItemKey.of(job.expected());
        ItemStack unpaidInput = named(job.inputs().get(0).copyWithCount(1), "Unprocessed input must stay local");
        AEItemKey inputKey = AEItemKey.of(unpaidInput);

        helper.startSequence().thenWaitUntil(() -> network.ready(outputKey))
                .thenExecute(() -> {
                    network.assertSingleNode();
                    helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation()
                                    && !machine.mekanismMagicSupportsDirectNetworkOutput()
                                    && MachineAeResourceHooks.outputSupportMask(machine) == MachineAeResourceHooks.OUTPUT_ITEMS,
                            "Malum must export via its sole shared node independently of unsupported patterns");
                    for (var input : job.inputs().entrySet()) insertTop(helper, machine, input.getKey(), input.getValue());
                }).thenWaitUntil(() -> helper.assertTrue(ItemStack.matches(job.expected(), machine.getNativeOutputSlot().getStack()),
                        "Waiting for the real world-ticked Malum operation to finish"))
                .thenExecute(() -> {
                    for (var slot : machine.mekanismMagicPatternInputs()) {
                        helper.assertTrue(slot.isEmpty(), "A completed Malum operation did not pay its exact input batch");
                    }
                    helper.assertTrue(network.stored(outputKey) == 0,
                            "AE exported the paid output while its output master was disabled");
                    machine.setControlType(RedstoneControl.HIGH);
                    insertTop(helper, machine, 0, unpaidInput);
                }).thenIdle(30).thenExecute(() -> {
                    helper.assertTrue(ItemStack.matches(job.expected(), machine.getNativeOutputSlot().getStack())
                                    && network.stored(outputKey) == 0
                                    && ItemStack.matches(unpaidInput, machine.getLogicalSlot(0).getStack()),
                            "Disabled output or stopped processing changed a local paid output or unprocessed input");
                    network.assertSingleNode();
                    network.setOutputEnabled(true);
                }).thenWaitUntil(() -> assertExported(helper, network, job, outputKey, inputKey, unpaidInput))
                .thenIdle(30).thenExecute(() -> {
                    assertExported(helper, network, job, outputKey, inputKey, unpaidInput);
                    helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine),
                            "Returning paid output silently enabled AE input supply");
                }).thenSucceed();
    }

    private static void assertExported(GameTestHelper helper, ExtendedAeTestNetwork network, Job job,
                                       AEItemKey outputKey, AEItemKey inputKey, ItemStack unpaidInput) {
        helper.assertTrue(network.machine().getNativeOutputSlot().isEmpty()
                        && network.stored(outputKey) == job.expected().getCount()
                        && network.stored(inputKey) == 0
                        && ItemStack.matches(unpaidInput, network.machine().getLogicalSlot(0).getStack()),
                "Paid Malum result was lost, duplicated, stripped of components, or confused with its unprocessed input");
        network.assertSingleNode();
    }

    private static void insertTop(GameTestHelper helper, NativeMagicMachineBlockEntity machine,
                                  int logicalSlot, ItemStack stack) {
        var role = machine.getLogicalSlot(logicalSlot);
        int exposed = machine.getInventorySlots(Direction.UP).indexOf(role);
        var top = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(ExtendedAeTestNetwork.MACHINE), Direction.UP);
        helper.assertTrue(top != null && exposed >= 0 && exposed < top.getSlots(),
                "The real top item capability omitted a declared input role");
        helper.assertTrue(top.insertItem(exposed, stack.copy(), true).isEmpty() && role.isEmpty(),
                "Ordinary top-port insertion simulation changed or rejected a valid input");
        helper.assertTrue(top.insertItem(exposed, stack.copy(), false).isEmpty()
                        && ItemStack.matches(stack, role.getStack()),
                "Ordinary top-port insertion did not conserve the actual component-bearing input");
    }

    private static ItemStack named(ItemStack input, String name) {
        ItemStack copy = input.copy();
        copy.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        CompoundTag custom = new CompoundTag();
        custom.putString("extended_ae_fixture", name);
        copy.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return copy;
    }

    private static ItemStackHandler inventory() {
        return new ItemStackHandler(NativeMagicMachineBlockEntity.MACHINE_INVENTORY_SIZE);
    }

    private static Map<Integer, ItemStack> inputs(ItemStackHandler inventory) {
        Map<Integer, ItemStack> inputs = new LinkedHashMap<>();
        for (int slot = 0; slot < NativeMagicMachineBlockEntity.INPUT_SLOTS; slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) inputs.put(slot, inventory.getStackInSlot(slot).copy());
        }
        return inputs;
    }

    private static void verifyDependencies(GameTestHelper helper) {
        helper.assertTrue(ModCompatibility.malumIntegrationEnabled() && ModCompatibility.loaded("ae2"),
                "Malum direct-network acceptance requires the actual verified Malum and AE2 runtimes");
    }

    private record Job(Block block, Map<Integer, ItemStack> inputs, ItemStack expected) {
        private Job { inputs = Map.copyOf(inputs); expected = expected.copy(); }
    }
}
