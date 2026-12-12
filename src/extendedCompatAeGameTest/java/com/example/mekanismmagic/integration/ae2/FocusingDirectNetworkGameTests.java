package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.SpiritFocusingCrucibleBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.List;

/** Genuine focusing cycles and a physical ordinary item cell; no protected tick or fabricated paid output. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FocusingDirectNetworkGameTests {
    private static final int BATCHES = 4;
    private FocusingDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 12_000)
    public static void actualFocusingExportsFourPaidOutputRolesWithoutSpiritsImpetusOrChargedBattery(GameTestHelper helper) {
        helper.assertTrue(ModCompatibility.malumIntegrationEnabled() && ModCompatibility.loaded("ae2"),
                "Focusing direct-network acceptance requires actual verified Malum and AE2 runtimes");
        Job job = shortestNativeJob(helper);
        ItemStack expected = job.recipe().source().output.copy();
        long expectedCount = (long) expected.getCount() * BATCHES;
        AEItemKey outputKey = AEItemKey.of(expected);
        ExtendedAeTestNetwork network = ExtendedAeTestNetwork.place(helper,
                MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK.get(), true, AEItems.ITEM_CELL_1K.stack());
        SpiritFocusingCrucibleBlockEntity machine = (SpiritFocusingCrucibleBlockEntity) network.machine();
        machine.setControlType(RedstoneControl.DISABLED);
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        network.supplyOff(); network.setOutputEnabled(false);
        ItemStack guardedSpirit = named(job.spirits().getFirst().copyWithCount(1), "Unprocessed focusing spirit");
        AEItemKey spiritKey = AEItemKey.of(guardedSpirit);
        ItemStack battery = StorageUtils.getFilledEnergyVariant(new ItemStack(MekanismItems.ENERGY_TABLET.get()));
        var batteryEnergy = StorageUtils.getEnergyContainer(battery, 0);
        helper.assertTrue(batteryEnergy != null && batteryEnergy.getEnergy() > 0, "Fixture requires a genuine charged FE battery");
        AEItemKey batteryKey = AEItemKey.of(battery);
        ItemStack[] wornImpetus = {ItemStack.EMPTY};

        helper.startSequence().thenWaitUntil(() -> network.ready(outputKey, spiritKey, batteryKey, AEItemKey.of(job.impetus())))
                .thenExecute(() -> {
                    network.assertSingleNode();
                    helper.assertTrue(machine.mekanismMagicPatternInputs().size() == 5
                                    && machine.mekanismMagicPatternOutputs().size() == 4
                                    && !machine.mekanismMagicSupportsPatternAutomation()
                                    && !machine.mekanismMagicSupportsDirectNetworkOutput()
                                    && MachineAeResourceHooks.outputSupportMask(machine) == MachineAeResourceHooks.OUTPUT_ITEMS,
                            "Focusing must use its sole ordinary AE node with four spirit/fuel inputs and four physical outputs, not unsigned patterns");
                    for (int index = 0; index < 4; index++) {
                        helper.assertTrue(machine.mekanismMagicPatternInputs().contains(machine.getLogicalSlot(index + 1))
                                        && machine.mekanismMagicPatternOutputs().contains(machine.getLogicalSlot(16 + index)),
                                "Declared spirit/output role is absent at index " + index);
                    }
                    helper.assertTrue(machine.mekanismMagicPatternInputs().contains(machine.getLogicalSlot(28))
                                    && !machine.mekanismMagicPatternOutputs().contains(machine.getLogicalSlot(0))
                                    && !machine.mekanismMagicPatternOutputs().contains(machine.getNativeEnergySlot()),
                            "Retained impetus or FE battery was declared as a passive output");
                    assertNoAugments(helper, machine);
                    // The retained native impetus is installed by the player, never fabricated as a consumed ingredient.
                    machine.getLogicalSlot(0).setStack(job.impetus());
                    for (int index = 0; index < job.spirits().size(); index++) {
                        ItemStack stack = job.spirits().get(index);
                        insertTop(helper, machine, machine.getLogicalSlot(index + 1), stack.copyWithCount(stack.getCount() * BATCHES));
                    }
                }).thenWaitUntil(() -> {
                    helper.assertTrue(machine.getPendingOutputs().isEmpty() && localCount(machine, outputKey) == expectedCount,
                            "Waiting for four actual world-ticked native focusing cycles to deliver their fixed paid outputs");
                    for (int index = 1; index <= 4; index++) helper.assertTrue(machine.getLogicalSlot(index).isEmpty(),
                            "Four actual focusing cycles did not pay the exact classified spirit batches");
                }).thenExecute(() -> {
                    helper.assertTrue(network.stored(outputKey) == 0, "Output-off focusing exported a paid result");
                    machine.setControlType(RedstoneControl.HIGH);
                    wornImpetus[0] = machine.getLogicalSlot(0).getStack().copy();
                    helper.assertTrue(wornImpetus[0].getCount() == 1 && wornImpetus[0].is(job.impetus().getItem())
                                    && wornImpetus[0].getDamageValue() > job.impetus().getDamageValue(),
                            "Fixture did not retain its genuinely damaged native impetus after four paid cycles");
                    helper.assertTrue(localCount(machine, outputKey) == expectedCount, "Local paid-output accounting changed before redistribution");
                    // Reposition only the four legitimately paid native batches. The aggregate
                    // key/count is unchanged, while every declared output role becomes observable.
                    for (int index = 16; index < 20; index++) machine.getLogicalSlot(index).setEmpty();
                    for (int index = 16; index < 20; index++) machine.getLogicalSlot(index).setStack(expected.copy());
                    helper.assertTrue(localCount(machine, outputKey) == expectedCount, "Redistribution created or discarded a paid native product");
                    insertTop(helper, machine, machine.getLogicalSlot(1), guardedSpirit);
                    machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
                    machine.getNativeEnergySlot().setStack(battery.copy());
                }).thenIdle(30).thenExecute(() -> {
                    for (int index = 16; index < 20; index++) helper.assertTrue(ItemStack.matches(expected, machine.getLogicalSlot(index).getStack()),
                            "Output-off failed to retain a physical focusing result at " + index);
                    helper.assertTrue(network.stored(outputKey) == 0, "Disabled output leaked a result during ordinary world ticks");
                    assertProtected(helper, network, machine, wornImpetus[0], guardedSpirit, battery, batteryKey);
                    network.assertSingleNode(); network.setOutputEnabled(true);
                }).thenWaitUntil(() -> assertExported(helper, network, machine, outputKey, expectedCount,
                        wornImpetus[0], guardedSpirit, battery, batteryKey))
                .thenIdle(30).thenExecute(() -> {
                    assertExported(helper, network, machine, outputKey, expectedCount, wornImpetus[0], guardedSpirit, battery, batteryKey);
                    helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine), "Passive focusing output silently enabled disabled AE supply");
                }).thenSucceed();
    }

    private static Job shortestNativeJob(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess()).stream()
                .sorted(Comparator.comparingInt((SpiritFocusingRecipeBridge.View view) -> view.source().time)
                        .thenComparing(view -> view.id().toString())).toList();
        for (var recipe : recipes) {
            var source = recipe.source();
            if (source.durabilityCost <= 0 || source.spirits.isEmpty() || source.spirits.size() > 4) continue;
            List<ItemStack> spirits = source.spirits.stream().map(spirit -> spirit.asItemStack()).toList();
            if (spirits.stream().anyMatch(stack -> stack.getCount() * BATCHES > stack.getMaxStackSize())) continue;
            for (ItemStack example : source.input.getItems()) {
                ItemStack impetus = example.copyWithCount(1);
                // No shield or restoration augments: the random instability branch can only
                // double the native fee. Ensure all four real cycles retain the same tool.
                if (!impetus.isDamageableItem() || impetus.getMaxDamage() - impetus.getDamageValue() <= (long) source.durabilityCost * 2 * BATCHES) continue;
                var winner = SpiritFocusingRecipeBridge.find(level, impetus, spirits);
                if (winner.isPresent() && winner.get().id().equals(recipe.id())) return new Job(recipe, impetus, spirits);
            }
        }
        throw new IllegalStateException("No shortest real native focusing recipe supports four fixed paid cycles with its retained native impetus");
    }

    private static void assertNoAugments(GameTestHelper helper, SpiritFocusingCrucibleBlockEntity machine) {
        for (int slot : new int[]{10, 11, 12, 13, 14, 15, 20, 21, 22, 23, 24, 25, 26, 27, 28}) {
            helper.assertTrue(machine.getLogicalSlot(slot).isEmpty(), "Deterministic native focusing fixture unexpectedly contains an augment/catalyzer/fuel");
        }
        helper.assertTrue(machine.getAttributes().fortuneChance.getValue(machine.getAttributes()) == 0,
                "Unaugmented native focusing fixture has random extra outputs");
    }

    private static void assertExported(GameTestHelper helper, ExtendedAeTestNetwork network, SpiritFocusingCrucibleBlockEntity machine,
                                       AEItemKey outputKey, long count, ItemStack impetus, ItemStack spirit, ItemStack battery, AEItemKey batteryKey) {
        for (int index = 16; index < 20; index++) helper.assertTrue(machine.getLogicalSlot(index).isEmpty(),
                "Waiting for all four declared physical focusing output roles to return paid items; slot " + index);
        helper.assertTrue(machine.getPendingOutputs().isEmpty() && network.stored(outputKey) == count,
                "Ordinary AE item cell lost, multiplied, or replayed a fixed focusing result");
        assertProtected(helper, network, machine, impetus, spirit, battery, batteryKey);
        network.assertSingleNode();
    }

    private static void assertProtected(GameTestHelper helper, ExtendedAeTestNetwork network, SpiritFocusingCrucibleBlockEntity machine,
                                        ItemStack impetus, ItemStack spirit, ItemStack battery, AEItemKey batteryKey) {
        helper.assertTrue(ItemStack.matches(impetus, machine.getLogicalSlot(0).getStack()) && network.stored(AEItemKey.of(impetus)) == 0,
                "Passive output removed, repaired or changed the actually damaged retained impetus");
        helper.assertTrue(ItemStack.matches(spirit, machine.getLogicalSlot(1).getStack()) && network.stored(AEItemKey.of(spirit)) == 0,
                "Passive output stole an unprocessed classified spirit or resumed redstone-paused work");
        helper.assertTrue(ItemStack.matches(battery, machine.getNativeEnergySlot().getStack()) && network.stored(batteryKey) == 0,
                "Passive output removed or changed the real charged FE battery");
        helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine), "Returning a paid result implicitly enabled AE supply");
    }

    private static long localCount(SpiritFocusingCrucibleBlockEntity machine, AEItemKey key) {
        long result = 0;
        for (int index = 16; index < 20; index++) {
            ItemStack stack = machine.getLogicalSlot(index).getStack();
            if (!stack.isEmpty() && key.equals(AEItemKey.of(stack))) result += stack.getCount();
        }
        return result;
    }

    private static void insertTop(GameTestHelper helper, SpiritFocusingCrucibleBlockEntity machine, IInventorySlot role, ItemStack stack) {
        int index = machine.getInventorySlots(Direction.UP).indexOf(role);
        var top = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(ExtendedAeTestNetwork.MACHINE), Direction.UP);
        helper.assertTrue(top != null && index >= 0 && index < top.getSlots(), "Real ordinary top capability omitted a classified focusing spirit input");
        helper.assertTrue(top.insertItem(index, stack.copy(), true).isEmpty() && role.isEmpty(), "Top insertion simulation changed or rejected a real classified spirit batch");
        helper.assertTrue(top.insertItem(index, stack.copy(), false).isEmpty() && ItemStack.matches(stack, role.getStack()),
                "Ordinary top-port insertion did not conserve its true classified spirit components/count");
    }

    private static ItemStack named(ItemStack input, String name) {
        ItemStack result = input.copy(); result.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        CompoundTag custom = new CompoundTag(); custom.putString("focusing_ae_guard", name); result.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return result;
    }

    private record Job(SpiritFocusingRecipeBridge.View recipe, ItemStack impetus, List<ItemStack> spirits) {
        private Job { impetus = impetus.copyWithCount(1); spirits = spirits.stream().map(ItemStack::copy).toList(); }
        @Override public ItemStack impetus() { return impetus.copy(); }
        @Override public List<ItemStack> spirits() { return spirits.stream().map(ItemStack::copy).toList(); }
    }
}
