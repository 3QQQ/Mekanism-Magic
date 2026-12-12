package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.StarlightImmersionVatBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputDropItem;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/** Real native wood, bucket conversion, world ticks and a physical item cell; never invokes a processing tick. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImmersionDirectNetworkGameTests {
    private ImmersionDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1_200)
    public static void realWoodAndBucketReturnOnlyAfterOutputOnWithoutExportingUnpaidMaterialVesselOrBattery(GameTestHelper helper) {
        helper.assertTrue(ModCompatibility.astralSorceryIntegrationEnabled() && ModCompatibility.loaded("ae2"),
                "Immersion direct-network acceptance requires the actual verified Astral and AE2 runtimes");
        var recipe = AstralImmersionRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream()
                .filter(holder -> holder.value().getOutputModifiers().getFirst() instanceof LiquidStarlightOutputDropItem)
                .filter(holder -> holder.id().equals(ResourceLocation.fromNamespaceAndPath("astralsorcery", "liquid_starlight/infused_wood")))
                .findFirst().orElseThrow();
        ItemStack input = Arrays.stream(recipe.value().getInput().ingredient().getItems()).filter(stack -> !stack.isEmpty()).findFirst().orElseThrow().copyWithCount(recipe.value().getInput().count());
        ItemStack expected = ((LiquidStarlightOutputDropItem) recipe.value().getOutputModifiers().getFirst()).getResult();
        helper.assertTrue(!recipe.value().consumesLiquid() && !input.isEmpty() && expected.is(BuiltInRegistries.ITEM.get(
                        ResourceLocation.fromNamespaceAndPath("astralsorcery", "infused_wood"))),
                "The test did not select the real nonconsumptive Astral wood conversion");
        ItemStack fullBucket = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("astralsorcery", "liquid_starlight_bucket")));
        helper.assertTrue(!fullBucket.isEmpty() && !fullBucket.is(Items.AIR), "The actual Astral liquid starlight bucket was not registered");
        ItemStack emptyBucket = new ItemStack(Items.BUCKET);
        AEItemKey outputKey = AEItemKey.of(expected), emptyBucketKey = AEItemKey.of(emptyBucket);

        ExtendedAeTestNetwork network = ExtendedAeTestNetwork.place(helper,
                AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK.get(), true, AEItems.ITEM_CELL_1K.stack());
        var machine = (StarlightImmersionVatBlockEntity) network.machine();
        machine.setControlType(RedstoneControl.DISABLED);
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        network.supplyOff(); network.setOutputEnabled(false);
        ItemStack guardedInput = named(input, "Unprocessed immersion material");
        ItemStack guardedBucket = named(fullBucket, "Unconverted full starlight bucket");
        ItemStack battery = StorageUtils.getFilledEnergyVariant(new ItemStack(MekanismItems.ENERGY_TABLET.get()));
        helper.assertTrue(StorageUtils.getEnergyContainer(battery, 0) != null && StorageUtils.getEnergyContainer(battery, 0).getEnergy() > 0,
                "Fixture did not create a real fully charged energy tablet");

        helper.startSequence().thenWaitUntil(() -> network.ready(outputKey, emptyBucketKey))
                .thenExecute(() -> {
                    network.assertSingleNode();
                    helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation()
                                    && !machine.mekanismMagicSupportsDirectNetworkOutput()
                                    && MachineAeResourceHooks.outputSupportMask(machine) == MachineAeResourceHooks.OUTPUT_ITEMS
                                    && machine.mekanismMagicPatternInputs().contains(machine.getMaterialSlot(0))
                                    && machine.mekanismMagicPatternInputs().contains(machine.getLogicalSlot(5))
                                    && machine.mekanismMagicPatternOutputs().contains(machine.getProductSlot(0))
                                    && machine.mekanismMagicPatternOutputs().contains(machine.getLogicalSlot(6))
                                    && !machine.mekanismMagicPatternOutputs().contains(machine.getNativeEnergySlot()),
                            "Immersion role declarations bypassed its sole shared item-output node or exposed a non-output role");
                    insertTop(helper, machine, machine.getMaterialSlot(0), input);
                    insertTop(helper, machine, machine.getLogicalSlot(5), fullBucket);
                }).thenWaitUntil(() -> assertLocalOutputs(helper, machine, expected))
                .thenExecute(() -> {
                    helper.assertTrue(machine.getMaterialSlot(0).isEmpty() && machine.getLogicalSlot(5).isEmpty()
                                    && machine.getPendingOutputs().isEmpty() && machine.getFluidTank().getFluidAmount() == 1000
                                    && network.stored(outputKey) == 0 && network.stored(emptyBucketKey) == 0,
                            "A real input/bucket was not paid once, retained its working medium, or exported while output was disabled");
                    machine.setControlType(RedstoneControl.HIGH);
                    // Native vessel maintenance continues while redstone-paused: fill the real tank first.
                    machine.getFluidTank().setStack(FluidsAS.LIQUID_STARLIGHT.stack(StarlightImmersionVatBlockEntity.FLUID_CAPACITY));
                    machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
                    machine.getNativeEnergySlot().setStack(battery.copy());
                    helper.assertTrue(AstralImmersionRecipeBridge.find(helper.getLevel(), List.of(guardedInput,
                                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY)).isPresent(),
                            "The unpaid component-bearing sentinel is not valid real Astral material");
                    insertTop(helper, machine, machine.getMaterialSlot(0), guardedInput);
                    // Native FluidInventorySlot.fill intentionally refuses automated insertion
                    // against a full tank; a player can still retain a real full vessel here.
                    machine.getLogicalSlot(5).setStack(guardedBucket.copy());
                }).thenIdle(30).thenExecute(() -> {
                    assertLocalOutputs(helper, machine, expected);
                    helper.assertTrue(network.stored(outputKey) == 0 && network.stored(emptyBucketKey) == 0,
                            "Output master off did not retain both the wood and empty vessel across real ticks");
                    assertProtected(helper, network, machine, guardedInput, guardedBucket, battery);
                    network.assertSingleNode(); network.setOutputEnabled(true);
                }).thenWaitUntil(() -> assertExported(helper, network, machine, expected, outputKey, emptyBucketKey, guardedInput, guardedBucket, battery))
                .thenIdle(40).thenExecute(() -> {
                    assertExported(helper, network, machine, expected, outputKey, emptyBucketKey, guardedInput, guardedBucket, battery);
                    helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine), "Returning immersion outputs silently re-enabled AE input supply");
                }).thenSucceed();
    }

    private static void assertLocalOutputs(GameTestHelper helper, StarlightImmersionVatBlockEntity machine, ItemStack expected) {
        helper.assertTrue(ItemStack.matches(expected, machine.getProductSlot(0).getStack())
                        && machine.getProductSlot(1).isEmpty() && machine.getProductSlot(2).isEmpty() && machine.getProductSlot(3).isEmpty()
                        && ItemStack.matches(new ItemStack(Items.BUCKET), machine.getLogicalSlot(6).getStack()),
                "Waiting for world-ticked native wood conversion and its actual bucket remainder");
    }

    private static void assertExported(GameTestHelper helper, ExtendedAeTestNetwork network,
            StarlightImmersionVatBlockEntity machine, ItemStack expected, AEItemKey output, AEItemKey emptyBucket,
            ItemStack input, ItemStack fullBucket, ItemStack battery) {
        for (int slot = 0; slot < 4; slot++) helper.assertTrue(machine.getProductSlot(slot).isEmpty(), "Waiting for paid immersion output to leave its declared role");
        helper.assertTrue(machine.getLogicalSlot(6).isEmpty() && machine.getPendingOutputs().isEmpty()
                        && network.stored(output) == expected.getCount() && network.stored(emptyBucket) == 1,
                "Physical ME drive lost, duplicated, or confused the paid wood and empty bucket");
        assertProtected(helper, network, machine, input, fullBucket, battery); network.assertSingleNode();
    }

    private static void assertProtected(GameTestHelper helper, ExtendedAeTestNetwork network,
            StarlightImmersionVatBlockEntity machine, ItemStack input, ItemStack bucket, ItemStack battery) {
        helper.assertTrue(ItemStack.matches(input, machine.getMaterialSlot(0).getStack())
                        && ItemStack.matches(bucket, machine.getLogicalSlot(5).getStack())
                        && ItemStack.matches(battery, machine.getNativeEnergySlot().getStack())
                        && machine.getFluidTank().getFluidAmount() == StarlightImmersionVatBlockEntity.FLUID_CAPACITY
                        && network.stored(AEItemKey.of(input)) == 0 && network.stored(AEItemKey.of(bucket)) == 0
                        && network.stored(AEItemKey.of(battery)) == 0,
                "Passive AE return exported an unpaid component-bearing input, unused full vessel, or charged battery");
        helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine), "Passive item return changed the supply-off setting");
    }

    private static void insertTop(GameTestHelper helper, StarlightImmersionVatBlockEntity machine, IInventorySlot role, ItemStack stack) {
        int slot = machine.getInventorySlots(Direction.UP).indexOf(role);
        var handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(ExtendedAeTestNetwork.MACHINE), Direction.UP);
        helper.assertTrue(handler != null && slot >= 0 && slot < handler.getSlots(), "Real top capability omitted an immersion input/vessel role");
        helper.assertTrue(role.isEmpty() && handler.insertItem(slot, stack.copy(), true).isEmpty() && role.isEmpty(),
                "Top-port simulation modified or rejected the real native input/vessel");
        helper.assertTrue(handler.insertItem(slot, stack.copy(), false).isEmpty() && ItemStack.matches(stack, role.getStack()),
                "Top-port insertion lost native item count or sentinel components");
        helper.assertTrue(handler.extractItem(slot, 1, true).isEmpty(), "Ordinary top extraction bypassed the input-role protection");
    }

    private static ItemStack named(ItemStack stack, String name) {
        ItemStack copy = stack.copyWithCount(1); copy.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        CompoundTag tag = new CompoundTag(); tag.putString("immersion_ae_input_guard", name); copy.set(DataComponents.CUSTOM_DATA, CustomData.of(tag)); return copy;
    }
}
