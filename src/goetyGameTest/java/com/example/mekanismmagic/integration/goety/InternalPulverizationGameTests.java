package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.PulverizeRecipe;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

/** Physical inputs, exact native recipe outcomes and recoverable paid inventory transitions. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InternalPulverizationGameTests {
    private InternalPulverizationGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void newInternalModeAppendsTwoSlotsAndLegacyFourItemComponentsRemainWorldMode(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var machine = ready(helper, scope.owner, false);
            var slots = machine.getInventorySlots(null);
            helper.assertTrue(machine.isInternalMode() && slots.size() == 6
                            && slots.get(0) == machine.getNativeEnergySlot() && slots.get(1) == machine.getFocusSlot()
                            && slots.get(2) == machine.getSoulSourceSlot() && slots.get(3) == machine.getNativeOutputSlot()
                            && slots.get(4) == machine.getBlockInputSlot() && slots.get(5) == machine.getBlockOutputSlot(),
                    "Internal mode moved a legacy native index or failed to append real material/output roles");
            machine.getNativeOutputSlot().setStack(new ItemStack(Items.AMETHYST_SHARD, 7));
            ItemStack old = new ItemStack(GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get());
            machine.saveToItem(old, helper.getLevel().registryAccess());
            var attached = old.get(MekanismDataComponents.ATTACHED_ITEMS);
            old.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(attached.containers().subList(0, 4)));
            var data = old.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
            data.getCompound("goety_pulverization").remove("internal_mode");
            old.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
            var target = place(helper, OTHER, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
            target.getBlockInputSlot().setStack(new ItemStack(Items.STONE, 9));
            target.getBlockOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 8));
            target.applyComponentsFromItemStack(old);
            target.applyComponentsFromItemStack(old);
            helper.assertTrue(!target.isInternalMode() && target.getBlockInputSlot().isEmpty() && target.getBlockOutputSlot().isEmpty()
                            && target.getNativeOutputSlot().getCount() == 7 && target.getFocusSlot().getCount() == 1
                            && ITotem.currentSouls(target.getSoulSourceSlot().getStack()) == 1_000,
                    "Old four-slot attachment restoration duplicated new roles or discarded the legacy prefix");
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            saved.getCompound("goety_pulverization").remove("internal_mode");
            target.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(!target.isInternalMode(), "Old NBT without an explicit mode did not remain world processing");
            ItemStack nbtOnly = new ItemStack(GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get());
            nbtOnly.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(saved));
            target = place(helper, OTHER, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
            helper.assertTrue(target.isInternalMode(), "Fresh target fixture did not start with the new inventory-mode default");
            helper.assertTrue(net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(helper.getLevel(), scope.owner.player, target.getBlockPos(), nbtOnly),
                    "Native BlockItem merge rejected old custom data");
            target.applyComponentsFromItemStack(nbtOnly);
            helper.assertTrue(!target.isInternalMode() && target.getBlockInputSlot().isEmpty() && target.getBlockOutputSlot().isEmpty(),
                    "Old raw block-item NBT inherited the new BE default when no legacy implicit inventory component existed");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void oneInputProducesBothNativeTransformedBlockAndByproductWithoutTouchingTheWorld(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = ready(helper, scope.owner, true);
        var fixture = fixture("both_outcomes", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
        machine.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var front = machine.getBlockPos().relative(machine.getDirection());
        helper.getLevel().setBlockAndUpdate(front, Blocks.CHEST.defaultBlockState());
        var frontEntity = helper.getLevel().getBlockEntity(front);
        var spell = new PulverizeSpell();
        int duration = Math.max(1, spell.defaultCastDuration());
        int cost = spell.defaultSoulCost();
        long energy = machine.getNativeEnergyContainer().getEnergy();
        long fee = MekanismUtils.getEnergyPerTick(machine, PulverizationActuatorBlockEntity.BASE_ENERGY_PER_TICK);
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(fixture), () -> tick(machine));
            helper.assertTrue(count(machine, Items.ANDESITE) == 1 && count(machine, Items.DIAMOND) == 3,
                    "Waiting for both native physical outcomes of one paid internal input");
        }).thenExecute(() -> {
            helper.assertTrue(machine.getBlockInputSlot().isEmpty() && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000 - cost
                            && energy - machine.getNativeEnergyContainer().getEnergy() == fee * duration,
                    "Internal processing changed one-input counts, native cast time or actual soul/FE prices");
            helper.assertTrue(helper.getLevel().getBlockState(front).is(Blocks.CHEST)
                            && helper.getLevel().getBlockEntity(front) == frontEntity,
                    "Internal processing borrowed, replaced or attached a fake context to the real front block");
            helper.assertTrue(machine.mekanismMagicPatternInputs().contains(machine.getBlockInputSlot())
                            && machine.mekanismMagicPatternOutputs().contains(machine.getBlockOutputSlot())
                            && !machine.mekanismMagicPatternOutputs().contains(machine.getFocusSlot()),
                    "Real input/transformed-block output were omitted from native logistics or a retained core became a product");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void nativeAirOutcomeKeepsOnlyTheOriginalByproductAndDoesNotInventABlockItem(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = ready(helper, scope.owner, true);
        machine.getBlockInputSlot().setStack(new ItemStack(Items.AMETHYST_BLOCK));
        helper.startSequence().thenWaitUntil(() -> {
            tick(machine);
            helper.assertTrue(count(machine, Items.AMETHYST_SHARD) == 4, "Waiting for the real native amethyst pulverization result");
        }).thenExecute(() -> helper.assertTrue(machine.getBlockInputSlot().isEmpty()
                        && machine.getBlockOutputSlot().isEmpty() && machine.getPendingBlockOutput().isEmpty(),
                "Native air result was converted into an extra physical block item")).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockEntitiesSpecialComponentsAndUnrepresentableResultsDoNotConsumeAnything(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var machine = ready(helper, scope.owner, true);
            var chest = fixture("unsafe_chest", Items.CHEST, Blocks.STONE, new ItemStack(Items.DIAMOND));
            reject(helper, machine, chest, new ItemStack(Items.CHEST));
            var renamed = new ItemStack(Items.POLISHED_ANDESITE, 3);
            renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Retain my components"));
            reject(helper, machine, fixture("unsafe_components", Items.POLISHED_ANDESITE, Blocks.ANDESITE, ItemStack.EMPTY), renamed);
            reject(helper, machine, fixture("unsafe_output", Items.POLISHED_ANDESITE, Blocks.CHEST, ItemStack.EMPTY), new ItemStack(Items.POLISHED_ANDESITE));
            reject(helper, machine, fixture("unsafe_unbreakable", Items.BEDROCK, Blocks.STONE, ItemStack.EMPTY), new ItemStack(Items.BEDROCK));
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void eitherBlockedOutputStopsBeforeChargingOrShrinkingTheRealInput(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var machine = ready(helper, scope.owner, true);
            var fixture = fixture("blocked_both", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
            machine.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE, 5));
            machine.getBlockOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withRecipes(helper, List.of(fixture), () -> tick(machine));
            helper.assertTrue(machine.getBlockInputSlot().getCount() == 5 && machine.getNativeEnergyContainer().getEnergy() == energy
                            && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000,
                    "Blocked transformed-block output charged or consumed the material");
            machine.getBlockOutputSlot().setStack(ItemStack.EMPTY);
            machine.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            withRecipes(helper, List.of(fixture), () -> tick(machine));
            helper.assertTrue(machine.getBlockInputSlot().getCount() == 5 && machine.getNativeEnergyContainer().getEnergy() == energy
                            && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000,
                    "Blocked byproduct output charged or consumed the material");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void inputDebitCallbackReplacementRestoresOnePaidJournalAndBothOutputsWithoutReplay(GameTestHelper helper) {
        var scope = new Scope(helper);
        var original = ready(helper, scope.owner, true);
        original.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var fixture = fixture("saved_both", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
        int cost = new PulverizeSpell().defaultSoulCost();
        var current = new AtomicReference<>(original); var replacements = new AtomicInteger();
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(fixture), () -> {
                if (current.get() == original) withListener(original.getBlockInputSlot(), () -> {
                    if (original.getBlockInputSlot().isEmpty() && replacements.compareAndSet(0, 1)) {
                        current.set(replaceSnapshot(helper, original, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),
                                PulverizationActuatorBlockEntity.class, original.saveWithoutMetadata(helper.getLevel().registryAccess())));
                    }
                }, () -> tick(original)); else tick(current.get());
            });
            helper.assertTrue(count(current.get(), Items.ANDESITE) == 1 && count(current.get(), Items.DIAMOND) == 3
                            && current.get().saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_pulverization")
                            .getCompound("item_settlement").isEmpty(),
                    "Waiting for the paid internal journal to settle its real input/source and restore both conserved outcomes");
        }).thenExecute(() -> {
            var restored = current.get();
            helper.assertTrue(replacements.get() == 1 && restored != original && restored.isInternalMode()
                            && restored.getBlockInputSlot().isEmpty()
                            && ITotem.currentSouls(restored.getSoulSourceSlot().getStack()) == 1_000 - cost,
                    "Saved internal item/source transaction copied a material, lost a source fee or changed its processing mode");
            for (int retry = 0; retry < 5; retry++) tick(restored);
            helper.assertTrue(count(restored, Items.ANDESITE) == 1 && count(restored, Items.DIAMOND) == 3
                            && ITotem.currentSouls(restored.getSoulSourceSlot().getStack()) == 1_000 - cost,
                    "Repeated resume replayed a paid input, fee or either output");
        }).thenSucceed();
    }

    private static PulverizationActuatorBlockEntity ready(GameTestHelper helper, Owner owner, boolean enabled) {
        var machine = place(helper, MACHINE, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
        machine.getFocusSlot().setStack(new ItemStack(ModItems.PULVERIZE_FOCUS.get()));
        machine.getSoulSourceSlot().setStack(totem(1_000));
        helper.assertTrue(machine.isInternalMode(), "A new actuator must default to internal processing");
        if (enabled) helper.assertTrue(whileRunning(machine, () -> machine.toggle(owner.player)), "Real operator could not authorize internal processing");
        return machine;
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void sameInstanceReloadDuringInputWriteDoesNotClearTheRestoredRealSoulSource(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = ready(helper, scope.owner, false);
        machine.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var previous = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        var fixture = fixture("same_instance_old_snapshot", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
        helper.assertTrue(whileRunning(machine, () -> machine.toggle(scope.owner.player)), "Could not authorize the real cast");
        var loaded = new AtomicInteger();
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(fixture), () -> withListener(machine.getBlockInputSlot(), () -> {
                if (machine.getBlockInputSlot().isEmpty() && loaded.compareAndSet(0, 1))
                    machine.loadWithComponents(previous.copy(), helper.getLevel().registryAccess());
            }, () -> tick(machine)));
            helper.assertTrue(loaded.get() == 1, "Waiting for a real input-debit listener to reload the same block entity");
        }).thenExecute(() -> {
            helper.assertTrue(!machine.isEnabled() && machine.getBlockInputSlot().getCount() == 1
                            && machine.getFocusSlot().getCount() == 1
                            && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                            && machine.getPendingOutput().isEmpty() && machine.getPendingBlockOutput().isEmpty(),
                    "Outer settlement continued after a different load epoch and erased/charged restored inventory");
            for (int i = 0; i < 4; i++) tick(machine);
            helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                            && machine.getBlockInputSlot().getCount() == 1 && count(machine, Items.DIAMOND) == 0,
                    "A stale settlement resumed after same-instance replacement and replayed paid outcomes");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void foreignSourceReplacementDuringAWriteBlocksRatherThanOverwritingTheNewPhysicalTotem(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = ready(helper, scope.owner, true);
        machine.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var foreign = totem(777); foreign.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this real replacement"));
        var fixture = fixture("foreign_source_during_write", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
        var changed = new AtomicInteger();
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(fixture), () -> withListener(machine.getBlockInputSlot(), () -> {
                if (machine.getBlockInputSlot().isEmpty() && changed.compareAndSet(0, 1)) machine.getSoulSourceSlot().setStack(foreign.copy());
            }, () -> tick(machine)));
            helper.assertTrue(changed.get() == 1, "Waiting for a real synchronous source replacement");
        }).thenExecute(() -> {
            helper.assertTrue(ItemStack.matches(machine.getSoulSourceSlot().getStack(), foreign)
                            && machine.getNativeOutputSlot().isEmpty() && machine.getBlockOutputSlot().isEmpty()
                            && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_pulverization")
                            .getCompound("item_settlement").getBoolean("blocked"),
                    "Journal overwrote an unrelated totem or published output before both accepted debits settled");
            long energy = machine.getNativeEnergyContainer().getEnergy();
            for (int i = 0; i < 4; i++) tick(machine);
            helper.assertTrue(ItemStack.matches(machine.getSoulSourceSlot().getStack(), foreign)
                            && machine.getNativeEnergyContainer().getEnergy() == energy
                            && machine.getNativeOutputSlot().isEmpty() && machine.getBlockOutputSlot().isEmpty(),
                    "Blocked replay charged again, replaced the foreign source, or released unsettled output");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void realOwnerSoulTransferRequestPrecedesPortableJournalAndIsNeverRepeatedByItsRestoration(GameTestHelper helper) {
        var scope = new Scope(helper);
        var original = ready(helper, scope.owner, true);
        original.getSoulSourceSlot().setStack(gem(scope.owner.player.getUUID()));
        original.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var fixture = fixture("owner_request_receipt", Items.POLISHED_ANDESITE, Blocks.ANDESITE, new ItemStack(Items.DIAMOND, 3));
        int cost = new PulverizeSpell().defaultSoulCost();
        var current = new AtomicReference<>(original); var replaced = new AtomicInteger();
        helper.startSequence().thenWaitUntil(() -> {
            withRecipes(helper, List.of(fixture), () -> {
                if (current.get() == original) withListener(original.getBlockInputSlot(), () -> {
                    if (original.getBlockInputSlot().isEmpty() && replaced.compareAndSet(0, 1)) {
                        helper.assertTrue(SEHelper.getSESouls(scope.owner.player) == 1_000 - cost,
                                "Portable receipt was exposed before its original real-owner soul request");
                        current.set(replaceSnapshot(helper, original, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),
                                PulverizationActuatorBlockEntity.class, original.saveWithoutMetadata(helper.getLevel().registryAccess())));
                    }
                }, () -> tick(original)); else tick(current.get());
            });
            helper.assertTrue(count(current.get(), Items.ANDESITE) == 1 && count(current.get(), Items.DIAMOND) == 3,
                    "Waiting for accepted owner-funded inventory receipt to restore both original outcomes");
        }).thenExecute(() -> {
            for (int i = 0; i < 5; i++) tick(current.get());
            helper.assertTrue(replaced.get() == 1 && SEHelper.getSESouls(scope.owner.player) == 1_000 - cost
                            && current.get().getBlockInputSlot().isEmpty()
                            && count(current.get(), Items.ANDESITE) == 1 && count(current.get(), Items.DIAMOND) == 3,
                    "Restored receipt repeated the real owner's opaque native request or duplicated the material/results");
        }).thenSucceed();
    }
    private static RecipeHolder<PulverizeRecipe> fixture(String name, net.minecraft.world.item.Item input, Block output, ItemStack byproduct) {
        var id = id("internal_pulverization/" + name);
        return new RecipeHolder<>(id, new PulverizeRecipe(id, Ingredient.of(input), byproduct, output));
    }
    private static int count(PulverizationActuatorBlockEntity machine, net.minecraft.world.item.Item item) {
        int count = machine.mekanismMagicPatternOutputs().stream().filter(slot -> slot.getStack().is(item)).mapToInt(slot -> slot.getCount()).sum();
        if (machine.getPendingOutput().is(item)) count += machine.getPendingOutput().getCount();
        if (machine.getPendingBlockOutput().is(item)) count += machine.getPendingBlockOutput().getCount();
        return count;
    }
    private static void reject(GameTestHelper helper, PulverizationActuatorBlockEntity machine, RecipeHolder<PulverizeRecipe> recipe, ItemStack input) {
        machine.getBlockInputSlot().setStack(input.copy()); long energy = machine.getNativeEnergyContainer().getEnergy();
        withRecipes(helper, List.of(recipe), () -> tick(machine));
        helper.assertTrue(ItemStack.matches(input, machine.getBlockInputSlot().getStack())
                        && machine.getNativeEnergyContainer().getEnergy() == energy
                        && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                        && machine.getPendingOutput().isEmpty() && machine.getPendingBlockOutput().isEmpty(),
                "Unsupported item/block semantics lost or transformed components, paid a fee or produced an invented outcome");
    }
    private static final class Scope implements AutoCloseable, GameTestListener {
        final Owner owner; private boolean closed;
        Scope(GameTestHelper helper) { owner = new Owner(helper); helper.testInfo.addListener(this); }
        @Override public void close() { if (!closed) { closed = true; owner.close(); } }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }
}
