package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.items.ModItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatBatch;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatBlockEntity;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.StorageUtils;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/** A real zero-soul native cauldron batch and all three paid servings, never seeded fake products. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrewingDirectNetworkGameTests {
    private BrewingDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 2_000)
    public static void actualThreeServingCauldronReturnsProductsAndWaterBucketWithoutExportingSoulSource(GameTestHelper helper) {
        var nativeRecipe = WitchBrewingVatRecipeBridge.catalog(helper.getLevel().getRecipeManager()).crafts().stream()
                .filter(view -> view.id().getPath().endsWith("/candle")).findFirst().orElseThrow();
        helper.assertTrue(nativeRecipe.source().getSoulCost() == 0 && nativeRecipe.source().getLevelLeft() == 3,
                "Fixture must use the actual native three-serving zero-soul candle recipe");
        helper.assertTrue(nativeRecipe.source().getIngredients().size() == 2
                        && nativeRecipe.source().getIngredients().stream().allMatch(ingredient -> ingredient.test(new ItemStack(Items.HONEYCOMB))),
                "Fixture must consume the native recipe's actual two honeycombs rather than seed a completed batch");
        ItemStack portion = nativeRecipe.source().getResultItem(helper.getLevel().registryAccess()).copy();
        helper.assertTrue(!portion.isEmpty() && nativeRecipe.source().getTakeWith().test(new ItemStack(Items.STRING)),
                "Native candle take-with/result differs from the audited recipe");
        Map<AEItemKey, Long> expected = new LinkedHashMap<>();
        expected.merge(AEItemKey.of(portion), portion.getCount() * 3L, Long::sum);
        expected.merge(AEItemKey.of(new ItemStack(Items.BUCKET)), 1L, Long::sum);
        var network = ExtendedAeTestNetwork.place(helper, GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get(), true, AEItems.ITEM_CELL_1K.stack());
        var machine = (WitchBrewingVatBlockEntity) network.machine();
        machine.setControlType(RedstoneControl.DISABLED);
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        long initialEnergy = machine.getNativeEnergyContainer().getEnergy();
        long heatFee = MekanismUtils.getEnergyPerTick(machine, WitchBrewingVatBlockEntity.BASE_ENERGY_PER_TICK);
        network.supplyOff(); network.setOutputEnabled(false);
        Map<Integer, ItemStack> protectedRoles = new LinkedHashMap<>();
        helper.startSequence().thenWaitUntil(() -> network.ready(expected.keySet().toArray(AEItemKey[]::new)))
                .thenExecute(() -> {
                    network.assertSingleNode();
                    helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation()
                                    && MachineAeResourceHooks.outputSupportMask(machine) == MachineAeResourceHooks.OUTPUT_ITEMS
                                    && machine.mekanismMagicPatternOutputs().size() == 2,
                            "Vat must expose only the two real product/remainder roles through its sole passive node");
                    insertTop(helper, machine, machine.getWaterVesselSlot(), new ItemStack(Items.WATER_BUCKET));
                    insertTop(helper, machine, machine.getFeedSlot(), new ItemStack(ModItems.NIGHTSHADE_BLOSSOM.get()));
                }).thenWaitUntil(() -> helper.assertTrue(machine.getMode() == WitchBrewingVatBatch.Mode.CRAFTING && machine.getFeedSlot().isEmpty(),
                        "Waiting for native heat and actual nightshade admission"))
                .thenExecute(() -> insertTop(helper, machine, machine.getFeedSlot(), new ItemStack(Items.HONEYCOMB, 2)))
                .thenWaitUntil(() -> helper.assertTrue(machine.getFeedSlot().isEmpty()
                                && machine.getMode() == WitchBrewingVatBatch.Mode.CRAFTED
                                && ItemStack.matches(machine.getPreparedPortion(), portion)
                                && machine.getSoulCost() == nativeRecipe.source().getSoulCost() && machine.getSoulTime() == 0
                                && machine.getWaterLevel() == 3
                                && !machine.saveWithoutMetadata(helper.getLevel().registryAccess())
                                        .getCompound(WitchBrewingVatBlockEntity.STATE_TAG).hasUUID("operator"),
                        "Waiting for both real honeycombs to enter the ownerless automatic native crafting batch"))
                .thenExecute(() -> insertTop(helper, machine, machine.getTakeWithSlot(), new ItemStack(Items.STRING, 3)))
                .thenWaitUntil(() -> assertLocal(helper, machine, expected))
                .thenExecute(() -> {
                    helper.assertTrue(machine.getWaterLevel() == 0 && machine.getFeedSlot().isEmpty()
                                    && machine.getTakeWithSlot().isEmpty() && machine.getPendingOutput().isEmpty()
                                    && initialEnergy - machine.getNativeEnergyContainer().getEnergy()
                                        == WitchBrewingVatBlockEntity.HEAT_TICKS * heatFee,
                            "A real three-serving batch did not consume its water/materials/take-with exactly once");
                    machine.setControlType(RedstoneControl.HIGH);
                    machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
                    machine.getWaterTank().setStack(new FluidStack(Fluids.WATER, WitchBrewingVatBlockEntity.WATER_CAPACITY));
                    ItemStack unpaid = new ItemStack(Items.HONEYCOMB);
                    unpaid.set(DataComponents.CUSTOM_NAME, Component.literal("Unprocessed vat material"));
                    machine.getFeedSlot().setStack(unpaid); protectedRoles.put(0, unpaid.copy());
                    ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
                    machine.getWaterVesselSlot().setStack(bucket); protectedRoles.put(2, bucket.copy());
                    var totem = BuiltInRegistries.ITEM.stream().filter(item -> item instanceof ITotem).findFirst().orElseThrow().getDefaultInstance();
                    machine.getSoulSourceSlot().setStack(totem); protectedRoles.put(3, totem.copy());
                    ItemStack battery = StorageUtils.getFilledEnergyVariant(new ItemStack(MekanismItems.ENERGY_TABLET.get()));
                    machine.getNativeEnergySlot().setStack(battery);
                    protectedRoles.put(-1, battery.copy());
                }).thenIdle(30).thenExecute(() -> {
                    assertLocal(helper, machine, expected); assertProtected(helper, network, machine, protectedRoles);
                    for (var entry : expected.entrySet()) helper.assertTrue(network.stored(entry.getKey()) == 0,
                            "Disabled output exported a native serving or an empty water bucket");
                    network.setOutputEnabled(true);
                }).thenWaitUntil(() -> assertExported(helper, network, machine, expected, protectedRoles))
                .thenIdle(30).thenExecute(() -> assertExported(helper, network, machine, expected, protectedRoles)).thenSucceed();
    }
    private static void assertLocal(GameTestHelper helper, WitchBrewingVatBlockEntity machine, Map<AEItemKey, Long> expected) {
        Map<AEItemKey, Long> actual = new LinkedHashMap<>();
        for (var role : machine.mekanismMagicPatternOutputs()) if (!role.isEmpty()) actual.merge(AEItemKey.of(role.getStack()), (long)role.getCount(), Long::sum);
        helper.assertTrue(actual.equals(expected), "Waiting for actual world-ticked native servings and a real returned water bucket");
    }
    private static void assertProtected(GameTestHelper helper, ExtendedAeTestNetwork network, WitchBrewingVatBlockEntity machine, Map<Integer, ItemStack> roles) {
        for (var guard : roles.entrySet()) {
            var slot = guard.getKey() < 0 ? machine.getNativeEnergySlot() : machine.getLogicalSlot(guard.getKey());
            helper.assertTrue(ItemStack.matches(guard.getValue(), slot.getStack()) && network.stored(AEItemKey.of(guard.getValue())) == 0,
                    "Passive export changed or stole an unpaid input, full vessel, soul source or battery");
        }
        network.assertSingleNode();
        helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine), "Returning paid products enabled AE supply");
    }
    private static void assertExported(GameTestHelper helper, ExtendedAeTestNetwork network, WitchBrewingVatBlockEntity machine,
                                       Map<AEItemKey, Long> expected, Map<Integer, ItemStack> guards) {
        helper.assertTrue(machine.mekanismMagicPatternOutputs().stream().allMatch(IInventorySlot::isEmpty) && machine.getPendingOutput().isEmpty(),
                "Waiting for both declared output roles to return paid items");
        for (var entry : expected.entrySet()) helper.assertTrue(network.stored(entry.getKey()) == entry.getValue(),
                "ME disk lost or duplicated a native serving/returned bucket");
        assertProtected(helper, network, machine, guards);
    }
    private static void insertTop(GameTestHelper helper, WitchBrewingVatBlockEntity machine, IInventorySlot role, ItemStack stack) {
        int slot = machine.getInventorySlots(Direction.UP).indexOf(role);
        var capability = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(ExtendedAeTestNetwork.MACHINE), Direction.UP);
        helper.assertTrue(capability != null && slot >= 0 && slot < capability.getSlots(), "Top item port omitted a declared vat input");
        helper.assertTrue(capability.insertItem(slot, stack.copy(), true).isEmpty() && role.isEmpty(), "Insertion simulation mutated/rejected a native input");
        helper.assertTrue(capability.insertItem(slot, stack.copy(), false).isEmpty() && ItemStack.matches(stack, role.getStack()), "Real input port failed exact admission");
    }
}
