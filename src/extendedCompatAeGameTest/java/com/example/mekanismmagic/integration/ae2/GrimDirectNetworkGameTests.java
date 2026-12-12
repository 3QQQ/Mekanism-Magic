package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.GrimInfusionChamberBlockEntity;
import com.example.mekanismmagic.integration.goety.GrimInfusionRecipeBridge;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Four real Goety operations return their declared output roles through one passive AE node. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GrimDirectNetworkGameTests {
    private GrimDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 4_000)
    public static void mixedNormalAndGrimLanesRetainDisabledOutputThenExportWithoutInputsOrBattery(GameTestHelper helper) {
        helper.assertTrue(ModCompatibility.goetyIntegrationEnabled() && ModCompatibility.loaded("ae2"),
                "Grim direct-network acceptance requires the actual verified Goety and AE2 runtimes");
        List<Job> normal = candidates(helper, false);
        List<Job> grim = candidates(helper, true);
        helper.assertTrue(!normal.isEmpty() && !grim.isEmpty(), "Native recipe manager omitted normal or grim infusion");
        // The audited Goety sample need not have two distinct grim recipes.
        // Repeating its first native grim recipe also exercises equal-key output grouping across lanes.
        List<Job> jobs = List.of(normal.getFirst(), grim.getFirst(),
                normal.get(Math.min(1, normal.size() - 1)), grim.getFirst());
        helper.assertTrue(jobs.stream().anyMatch(Job::grim) && jobs.stream().anyMatch(job -> !job.grim()),
                "Four-lane fixture did not actually mix native normal and grim definitions");
        Map<AEItemKey, Long> expected = new LinkedHashMap<>();
        for (Job job : jobs) expected.merge(AEItemKey.of(job.output()), (long) job.output().getCount(), Long::sum);
        helper.assertTrue(expected.size() >= 2, "Mixed recipe fixture must produce distinguishable native results");

        ExtendedAeTestNetwork network = ExtendedAeTestNetwork.place(helper,
                GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK.get(), true, AEItems.ITEM_CELL_1K.stack());
        GrimInfusionChamberBlockEntity machine = (GrimInfusionChamberBlockEntity) network.machine();
        machine.setControlType(RedstoneControl.DISABLED);
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        network.supplyOff();
        network.setOutputEnabled(false);
        List<ItemStack> protectedInputs = new ArrayList<>();
        ItemStack battery = StorageUtils.getFilledEnergyVariant(new ItemStack(MekanismItems.ENERGY_TABLET.get()));
        var batteryEnergy = StorageUtils.getEnergyContainer(battery, 0);
        helper.assertTrue(batteryEnergy != null && batteryEnergy.getEnergy() > 0, "Fixture has no real charged FE battery");
        AEItemKey batteryKey = AEItemKey.of(battery);

        helper.startSequence().thenWaitUntil(() -> network.ready(expected.keySet().toArray(AEItemKey[]::new)))
                .thenExecute(() -> {
                    network.assertSingleNode();
                    helper.assertTrue(machine.mekanismMagicPatternInputs().size() == 4
                                    && machine.mekanismMagicPatternOutputs().size() == 4
                                    && !machine.mekanismMagicSupportsPatternAutomation()
                                    && MachineAeResourceHooks.outputSupportMask(machine) == MachineAeResourceHooks.OUTPUT_ITEMS,
                            "Grim must expose four physical input/output roles without advertising unsupported patterns");
                    for (int lane = 0; lane < 4; lane++) {
                        helper.assertTrue(machine.mekanismMagicPatternInputs().contains(machine.getLaneInput(lane))
                                        && machine.mekanismMagicPatternOutputs().contains(machine.getLaneOutput(lane)),
                                "Grim lane is absent from its declared automation roles: " + lane);
                        insertTop(helper, machine, machine.getLaneInput(lane), jobs.get(lane).input());
                    }
                }).thenWaitUntil(() -> assertLocalOutputs(helper, machine, jobs))
                .thenExecute(() -> {
                    for (int lane = 0; lane < 4; lane++) {
                        helper.assertTrue(machine.getLaneInput(lane).isEmpty()
                                        && machine.getLanePendingOutput(lane).isEmpty(),
                                "Completed lane did not consume exactly one input and deliver its paid pending result: " + lane);
                    }
                    for (var entry : expected.entrySet()) helper.assertTrue(network.stored(entry.getKey()) == 0,
                            "Output master off still exported a Grim lane");
                    machine.setControlType(RedstoneControl.HIGH);
                    // Stop further work and top up the local buffer before installing the
                    // charged battery; ordinary battery refill cannot change our sentinel afterward.
                    machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
                    machine.getNativeEnergySlot().setStack(battery.copy());
                    for (int lane = 0; lane < 4; lane++) {
                        ItemStack guarded = named(jobs.get(lane).input(), "Unpaid Grim lane " + lane);
                        helper.assertTrue(GrimInfusionRecipeBridge.find(helper.getLevel(), guarded).isPresent(),
                                "Unprocessed-input guard is not a valid real Goety material");
                        protectedInputs.add(guarded);
                        insertTop(helper, machine, machine.getLaneInput(lane), guarded);
                    }
                }).thenIdle(30).thenExecute(() -> {
                    assertLocalOutputs(helper, machine, jobs);
                    for (var entry : expected.entrySet()) helper.assertTrue(network.stored(entry.getKey()) == 0,
                            "Disabled four-lane output did not remain local across world ticks");
                    assertProtected(helper, network, machine, protectedInputs, battery, batteryKey);
                    network.assertSingleNode();
                    network.setOutputEnabled(true);
                }).thenWaitUntil(() -> assertExported(helper, network, machine, expected, protectedInputs, battery, batteryKey))
                .thenIdle(40).thenExecute(() -> {
                    assertExported(helper, network, machine, expected, protectedInputs, battery, batteryKey);
                    helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine),
                            "Four-lane output export silently enabled AE input supply");
                }).thenSucceed();
    }

    private static List<Job> candidates(GameTestHelper helper, boolean grim) {
        List<Job> result = new ArrayList<>();
        Set<AEItemKey> seenOutputs = new java.util.HashSet<>();
        var recipes = GrimInfusionRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream()
                .filter(view -> view.grim() == grim)
                .sorted(Comparator.comparingInt(GrimInfusionRecipeBridge.RecipeView::duration)
                        .thenComparing(view -> view.id().toString())).toList();
        for (var recipe : recipes) for (ItemStack example : recipe.input().getItems()) {
            ItemStack input = example.copyWithCount(1);
            var winner = GrimInfusionRecipeBridge.find(helper.getLevel(), input);
            if (winner.isEmpty() || !winner.get().id().equals(recipe.id())) continue;
            ItemStack output = recipe.source().assemble(new SingleRecipeInput(input.copy()), helper.getLevel().registryAccess());
            if (output.isEmpty() || output.getCount() > output.getMaxStackSize()) continue;
            if (seenOutputs.add(AEItemKey.of(output))) result.add(new Job(input, output, recipe.grim()));
            break;
        }
        return List.copyOf(result);
    }

    private static void assertLocalOutputs(GameTestHelper helper, GrimInfusionChamberBlockEntity machine, List<Job> jobs) {
        for (int lane = 0; lane < 4; lane++) helper.assertTrue(
                ItemStack.matches(jobs.get(lane).output(), machine.getLaneOutput(lane).getStack()),
                "Waiting for four independent world-ticked native infusion results; lane " + lane);
    }

    private static void assertExported(GameTestHelper helper, ExtendedAeTestNetwork network,
                                       GrimInfusionChamberBlockEntity machine, Map<AEItemKey, Long> expected,
                                       List<ItemStack> inputs, ItemStack battery, AEItemKey batteryKey) {
        for (int lane = 0; lane < 4; lane++) helper.assertTrue(machine.getLaneOutput(lane).isEmpty()
                        && machine.getLanePendingOutput(lane).isEmpty(),
                "Waiting for the declared output role to export its paid result once; lane " + lane);
        for (var entry : expected.entrySet()) helper.assertTrue(network.stored(entry.getKey()) == entry.getValue(),
                "Shared AE node lost or duplicated a grouped Grim output: " + entry.getKey());
        assertProtected(helper, network, machine, inputs, battery, batteryKey);
        network.assertSingleNode();
    }

    private static void assertProtected(GameTestHelper helper, ExtendedAeTestNetwork network,
                                        GrimInfusionChamberBlockEntity machine, List<ItemStack> inputs,
                                        ItemStack battery, AEItemKey batteryKey) {
        helper.assertTrue(ItemStack.matches(battery, machine.getNativeEnergySlot().getStack())
                        && network.stored(batteryKey) == 0,
                "Passive AE export removed or changed the charged machine FE battery");
        for (int lane = 0; lane < inputs.size(); lane++) helper.assertTrue(
                ItemStack.matches(inputs.get(lane), machine.getLaneInput(lane).getStack())
                        && network.stored(AEItemKey.of(inputs.get(lane))) == 0,
                "Passive AE export removed an unpaid material or crossed input/output roles; lane " + lane);
    }

    private static void insertTop(GameTestHelper helper, GrimInfusionChamberBlockEntity machine,
                                  IInventorySlot role, ItemStack stack) {
        int index = machine.getInventorySlots(Direction.UP).indexOf(role);
        var top = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(ExtendedAeTestNetwork.MACHINE), Direction.UP);
        helper.assertTrue(top != null && index >= 0 && index < top.getSlots(), "Top item port omitted a Grim input lane");
        helper.assertTrue(top.insertItem(index, stack.copy(), true).isEmpty() && role.isEmpty(),
                "Single-lane top-port insertion simulation changed or rejected its native input");
        helper.assertTrue(top.insertItem(index, stack.copy(), false).isEmpty() && ItemStack.matches(stack, role.getStack()),
                "Single-lane ordinary top-port insertion did not conserve its exact material");
    }

    private static ItemStack named(ItemStack input, String name) {
        ItemStack result = input.copyWithCount(1);
        result.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        CompoundTag tag = new CompoundTag();
        tag.putString("grim_ae_input_guard", name);
        result.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return result;
    }

    private record Job(ItemStack input, ItemStack output, boolean grim) {
        private Job { input = input.copyWithCount(1); output = output.copy(); }
        @Override public ItemStack input() { return input.copy(); }
        @Override public ItemStack output() { return output.copy(); }
    }
}
