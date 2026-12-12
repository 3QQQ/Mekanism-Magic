package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.RitualRecipe;
import com.Polarice3.Goety.common.research.ResearchList;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.SerializationConstants;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.SecurityMode;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

/** Real registered matrices, retained physical modules and explicitly authorized real-player automation. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyDarkRitualAutomationGameTests {
    private static final String STATE = "goety_dark_ritual";
    private GoetyDarkRitualAutomationGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fifteenPhysicalModulePositionsKeepLegacyNativeIndicesAndRetainExactComponents(GameTestHelper helper) {
        var machine = matrix(helper);
        helper.assertTrue(!machine.isAutomaticCraftingEnabled() && machine.getModuleLibrarySize() == 14,
                "New automatic crafting must be opt-in and expose fourteen extra physical module positions");
        List<IInventorySlot> legacy = legacyNativeSlots(machine);
        var nativeSlots = machine.getInventorySlots(null);
        helper.assertTrue(legacy.size() == 24 && nativeSlots.size() == 38, "Physical module library changed the existing native slot count");
        for (int i = 0; i < 24; i++) helper.assertTrue(nativeSlots.get(i) == legacy.get(i), "Legacy native item index moved: " + i);
        var profiles = DarkRitualStructureModules.Profile.values();
        machine.getStructureModuleSlot().setStack(namedModule(profiles[0]));
        for (int i = 0; i < 14; i++) {
            var slot = machine.getModuleLibrarySlot(i);
            ItemStack module = namedModule(profiles[i + 1]);
            helper.assertTrue(slot == machine.getLogicalSlot(26 + i) && nativeSlots.get(24 + i) == slot
                            && slot.getLimit(module) == 1,
                    "Library logical/native index or single-module limit changed: " + i);
            slot.setStack(module);
        }
        Map<String, Integer> before = moduleInventory(helper, machine);
        helper.assertTrue(before.size() == 15, "Fixture did not retain fifteen distinct paid module payloads");
        helper.assertTrue(machine.getModuleLibrarySlot(0).insertItem(new ItemStack(Items.DIAMOND), Action.EXECUTE,
                        AutomationType.EXTERNAL).getCount() == 1,
                "Retained module position accepted ordinary recipe materials");
        CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        helper.assertTrue(moduleInventory(helper, machine).equals(before), "Repeated save loading copied, omitted or retyped a paid module");
        helper.assertTrue(machine.mekanismMagicPatternOutputs().stream().noneMatch(slot -> slots(machine).contains(slot)),
                "A retained module position was exposed as an AE product");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 150)
    public static void explicitUnattendedAuthorityRunsExactlyTwoActuallySuppliedCraftBatches(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_two_batches", "animation", "");
        ready(machine);
        machine.getModuleLibrarySlot(11).setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        var modules = moduleInventory(helper, machine);
        authorize(helper, machine, scope.owner);
        var pos = machine.getBlockPos();
        scope.owner.player.setPos(pos.getX() + 48, pos.getY() + 1, pos.getZ());
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Authorized unattended crafting did not finish its first real batch");
        }).thenExecute(() -> {
            helper.assertTrue(machine.getActivationSlot().isEmpty() && machine.getMaterialSlot(0).getCount() == 2,
                    "First batch did not consume exactly one real activation and material");
            machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 2, "Second physically supplied activation did not make exactly one further product");
        }).thenExecute(() -> {
            helper.assertTrue(machine.getActivationSlot().isEmpty() && machine.getMaterialSlot(0).getCount() == 1
                            && souls(machine) == 994 && moduleInventory(helper, machine).equals(modules),
                    "Two batches duplicated products, overcharged souls, or consumed a retained structure module");
            helper.assertTrue(scope.owner.player.distanceToSqr(machine.getBlockPos().getCenter()) > 64,
                    "Unattended authorization was only exercised within the manual interaction radius");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 150)
    public static void forgeThenDeepSelectTheirOwnPaidModulesAndRealMediaFromArbitraryLibraryPositions(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var forge = craft(helper, "auto_forge", "forge", "");
        var deep = craft(helper, "auto_deep", "deep", "");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.MAGIC));
        machine.getModuleLibrarySlot(12).setStack(namedModule(DarkRitualStructureModules.Profile.FORGE));
        machine.getModuleLibrarySlot(2).setStack(namedModule(DarkRitualStructureModules.Profile.DEEP));
        machine.getWorkingMedium().setStack(new FluidStack(Fluids.WATER, 1_000));
        machine.getSecondaryMedium().setStack(new FluidStack(Fluids.LAVA, 1_000));
        var modules = moduleInventory(helper, machine);
        authorize(helper, machine, scope.owner);
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, forge);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Forge craft did not select its retained module and actual lava");
        }).thenExecute(() -> {
            profile(helper, machine, DarkRitualStructureModules.Profile.FORGE);
            machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));
        }).thenWaitUntil(() -> {
            advance(helper, machine, deep);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 2, "Changing to Deep did not select its module and actual water");
        }).thenExecute(() -> {
            profile(helper, machine, DarkRitualStructureModules.Profile.DEEP);
            helper.assertTrue(moduleInventory(helper, machine).equals(modules) && souls(machine) == 994
                            && machine.getWorkingMedium().getFluidAmount() == 1_000 && machine.getSecondaryMedium().getFluidAmount() == 1_000,
                    "Recipe-driven module swaps consumed a paid module, changed its payload, or treated environment media as ingredients");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void missingModuleSoulsAndOutputSpaceWaitWithoutDebitsThenRecoverWithoutAStickyFault(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_missing_prerequisites", "forge", "");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        machine.getWorkingMedium().setStack(new FluidStack(Fluids.LAVA, 1_000));
        authorize(helper, machine, scope.owner);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(12, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            helper.assertTrue(!machine.isBusy(), "Missing module left a phantom active job");
            machine.getModuleLibrarySlot(7).setStack(namedModule(DarkRitualStructureModules.Profile.FORGE));
            machine.getSoulSourceSlot().setStack(totem(0));
        }).thenExecuteFor(12, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 0, 3);
            machine.getSoulSourceSlot().setStack(totem(1_000));
            for (int role = 16; role <= 19; role++) machine.getLogicalSlot(role).setStack(new ItemStack(Items.COBBLESTONE, 64));
        }).thenExecuteFor(12, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            machine.getLogicalSlot(16).setStack(ItemStack.EMPTY);
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Restoring all real prerequisites did not recover the waiting automatic job");
        }).thenExecute(() -> {
            helper.assertTrue(souls(machine) == 997 && machine.getMaterialSlot(0).getCount() == 2,
                    "Waiting/recovery replayed a rejected start or overcharged inputs");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void redstonePauseAndCancelDoNotRearmOrChargeAnAutomaticJob(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_cancel_pause", "animation", ",\"duration\":3");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        authorize(helper, machine, scope.owner);
        AtomicReference<CompoundTag> paused = new AtomicReference<>();
        AtomicReference<Budget> budget = new AtomicReference<>();
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(machine.isBusy(), "Automatic fixture did not enter its real active job");
        }).thenExecute(() -> {
                    paused.set(machine.saveWithoutMetadata(helper.getLevel().registryAccess()));
                    budget.set(new Budget(machine.getNativeEnergyContainer().getEnergy(), souls(machine)));
                })
                .thenExecuteFor(20, () -> withRecipes(helper, List.of(recipe), machine::onUpdateServer))
                .thenExecute(() -> {
                    CompoundTag after = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.assertTrue(after.getCompound(STATE).getInt("seconds") == paused.get().getCompound(STATE).getInt("seconds")
                                    && after.getCompound(STATE).getInt("consumed") == paused.get().getCompound(STATE).getInt("consumed")
                                    && machine.getNativeEnergyContainer().getEnergy() == budget.get().energy() && souls(machine) == budget.get().souls(),
                            "Redstone pause progressed or consumed the automatic job");
                    helper.assertTrue(machine.configure(scope.owner.player, DarkRitualMatrixContainer.CANCEL)
                                    && !machine.isAutomaticCraftingEnabled() && !machine.isBusy(),
                            "Cancel did not clear the active job and disarm automatic crafting");
                    budget.set(new Budget(machine.getNativeEnergyContainer().getEnergy(), souls(machine)));
                }).thenExecuteFor(30, () -> advance(helper, machine, recipe)).thenExecute(() -> {
                    helper.assertTrue(!machine.isBusy() && owned(machine, Items.DIAMOND) == 0
                                    && machine.getActivationSlot().getCount() == 1
                                    && souls(machine) == budget.get().souls()
                                    && machine.getNativeEnergyContainer().getEnergy() == budget.get().energy(),
                            "Cancel was undone by a later automatic tick or charged the canceled job again");
                    scope.close();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void switchingAutoOffFinishesOnlyTheAlreadyAuthorizedCurrentBatch(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_off_current", "animation", ",\"duration\":2");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        authorize(helper, machine, scope.owner);
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(machine.isBusy(), "Automatic craft did not start");
        }).thenExecute(() -> {
            helper.assertTrue(machine.configure(scope.owner.player, DarkRitualMatrixContainer.AUTO)
                            && !machine.isAutomaticCraftingEnabled() && machine.isBusy(),
                    "Disabling future automatic starts canceled the current authorized job");
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Current automatic job stopped when only future starts were disabled");
        }).thenExecute(() -> machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD)))
                .thenExecuteFor(30, () -> advance(helper, machine, recipe)).thenExecute(() -> {
                    helper.assertTrue(owned(machine, Items.DIAMOND) == 1 && machine.getActivationSlot().getCount() == 1
                                    && machine.getMaterialSlot(0).getCount() == 2 && souls(machine) == 994,
                            "Disabled automatic crafting began a second supplied batch or replayed the completed one");
                    scope.close();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void exactSafetyPolicyAndTheNativeDangerousFirstWinnerCannotBeSkippedForALaterSafeRecipe(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var safe = craft(helper, "z_auto_safe_after_dangerous", "animation", "");
        var dangerous = ritual(helper, "a_auto_dangerous_first", "summon", "animation", ",\"entity_to_summon\":\"goety:zombie_servant\"");
        for (var profile : DarkRitualStructureModules.Profile.values()) {
            var fixture = craft(helper, "policy_" + profile.id(), profile.id(), "");
            boolean expected = profile != DarkRitualStructureModules.Profile.NECROTURGY && profile != DarkRitualStructureModules.Profile.STORM;
            helper.assertTrue(DarkRitualAutomationPolicy.isSafe(view(fixture), helper.getLevel()) == expected,
                    "Automatic safe-profile whitelist changed: " + profile);
        }
        for (var unsafe : List.of(
                ritual(helper, "policy_enchant", "enchant", "magic", ",\"enchantment\":\"minecraft:unbreaking\""),
                dangerous,
                ritual(helper, "policy_convert", "convert", "animation", ",\"entity_to_convert\":{\"tag\":\"minecraft:skeletons\",\"display_name\":\"Skeleton\"},\"entity_to_convert_into\":\"goety:necromancer_servant\""),
                ritual(helper, "policy_locate", "locate", "divination", ",\"structure_to_locate\":{\"tag\":\"minecraft:village\",\"display_name\":\"Village\"}"),
                ritual(helper, "policy_teleport", "teleport", "animation", ""),
                craft(helper, "policy_sacrifice", "animation", ",\"entity_to_sacrifice\":{\"tag\":\"minecraft:skeletons\",\"display_name\":\"Skeleton\"}"),
                craft(helper, "policy_craft_entity", "animation", ",\"entity_to_summon\":\"goety:zombie_servant\""),
                rawPolicyFixture("policy_empty_product", ItemStack.EMPTY, false),
                rawPolicyFixture("policy_unknown_subclass", new ItemStack(Items.DIAMOND), true))) {
            helper.assertTrue(!DarkRitualAutomationPolicy.isSafe(view(unsafe), helper.getLevel()), "Unsafe native definition passed automatic eligibility: " + unsafe.id());
        }
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        authorize(helper, machine, scope.owner);
        var recipes = List.of(dangerous, safe);
        withRecipes(helper, recipes, () -> helper.assertTrue(DarkRitualRecipeBridge.find(helper.getLevel(), scope.owner.player,
                        machine.getActivationSlot().getStack(), materials(machine)).orElseThrow().id().equals(dangerous.id()),
                "Fixture did not establish the dangerous native first recipe winner"));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(25, () -> advance(helper, machine, recipes)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            helper.assertTrue(!machine.isBusy() && owned(machine, Items.DIAMOND) == 0,
                    "Automatic recipe selection skipped the native dangerous winner to start a weaker later craft");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void retainedLampModulesNeverLightThemselvesAndOnlyTheCompletedModuleLosesItsPaidBits(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_paid_lamps", "sabbath", "");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.SABBATH));
        ItemStack other = DarkRitualStructureModules.withLights(namedModule(DarkRitualStructureModules.Profile.DIVINATION), 7);
        machine.getModuleLibrarySlot(9).setStack(other.copy());
        var igniter = new ItemStack(Items.FLINT_AND_STEEL);
        igniter.setDamageValue(igniter.getMaxDamage() - 4);
        machine.getIgniterSlot().setStack(igniter);
        authorize(helper, machine, scope.owner);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(12, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            helper.assertTrue(DarkRitualStructureModules.lights(machine.getStructureModuleSlot().getStack()) == 0
                            && machine.getIgniterSlot().getStack().getDamageValue() == igniter.getMaxDamage() - 4,
                    "Automatic crafting invented ignition bits or silently used the retained igniter");
            for (int lights = 1; lights <= 4; lights++) {
                helper.assertTrue(machine.configure(scope.owner.player, DarkRitualMatrixContainer.LIGHT), "Explicit ignition was refused");
                helper.assertTrue(Integer.bitCount(DarkRitualStructureModules.lights(machine.getStructureModuleSlot().getStack())) == lights,
                        "One real durability point lit more than one module position");
            }
            helper.assertTrue(machine.getIgniterSlot().isEmpty(), "Four paid ignition steps did not consume the last four real durability points");
            CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            helper.assertTrue(DarkRitualStructureModules.lights(machine.getStructureModuleSlot().getStack()) == 15,
                    "Module loading lost or replenished its actual paid ignition state");
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Explicitly paid lamp module did not permit automatic safe crafting");
        }).thenExecute(() -> {
            helper.assertTrue(DarkRitualStructureModules.lights(machine.getStructureModuleSlot().getStack()) == 0
                            && ItemStack.matches(other, machine.getModuleLibrarySlot(9).getStack()) && souls(machine) == 997,
                    "Completion relit the active module, cleared another module's paid lights, or repeated a batch");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void activeAutomaticSnapshotKeepsThirtyOnePhysicalJournalEntriesAndCannotAutoStartADangerousReplacement(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_snapshot", "animation", ",\"duration\":2");
        var dangerous = ritual(helper, "auto_snapshot_summon", "summon", "animation", ",\"entity_to_summon\":\"goety:zombie_servant\"");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        machine.getModuleLibrarySlot(5).setStack(namedModule(DarkRitualStructureModules.Profile.FORGE));
        var modules = moduleInventory(helper, machine);
        authorize(helper, machine, scope.owner);
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(machine.isBusy(), "Snapshot fixture did not start its safe automatic job");
        }).thenExecute(() -> {
            CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            helper.assertTrue(saved.getCompound(STATE).getList("expected", Tag.TAG_COMPOUND).size() == 31,
                    "Active automatic job did not journal every retained physical module position");
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            helper.assertTrue(machine.isAutomaticCraftingEnabled() && moduleInventory(helper, machine).equals(modules),
                    "Safe automatic snapshot failed to retain authorization or copied its library");
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Safe saved automatic job did not complete once");
        }).thenExecute(() -> {
            helper.assertTrue(souls(machine) == 994 && moduleInventory(helper, machine).equals(modules), "Saved work replayed a paid second or mutated a library module");
            machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));
            CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        }).thenExecuteFor(25, () -> advance(helper, machine, dangerous)).thenExecute(() -> {
            helper.assertTrue(!machine.isBusy() && machine.getActivationSlot().getCount() == 1
                            && owned(machine, Items.DIAMOND) == 1 && souls(machine) == 994,
                    "Persisted safe automatic authorization started a dangerous replacement recipe after loading");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void legacyTwentyFourNativeSlotsAndSeventeenEntryPaidJournalMigrateWithoutReplayingCosts(GameTestHelper helper) {
        var scope = new Scope(helper);
        var original = matrix(helper);
        var recipe = craft(helper, "legacy_auto_journal", "animation", "");
        ready(original);
        original.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        AtomicReference<DarkRitualMatrixBlockEntity> current = new AtomicReference<>(original);
        AtomicReference<CompoundTag> captured = new AtomicReference<>();
        withRecipes(helper, List.of(recipe), () -> helper.assertTrue(whileRunning(original,
                        () -> original.configure(scope.owner.player, DarkRitualMatrixContainer.START)),
                "Legacy manual paid-work fixture did not start"));
        helper.startSequence().thenWaitUntil(() -> {
            withListener(original.getSoulSourceSlot(), () -> {
                CompoundTag saved = original.saveWithoutMetadata(helper.getLevel().registryAccess());
                if (captured.get() == null && saved.getCompound(STATE).getList("settlement", Tag.TAG_COMPOUND).size() == 31) captured.set(saved);
            }, () -> advance(helper, original, recipe));
            helper.assertTrue(captured.get() != null, "Did not capture a real in-flight physical source settlement");
        }).thenExecute(() -> {
            CompoundTag legacy = captured.get().copy();
            var state = legacy.getCompound(STATE);
            for (String name : List.of("expected", "settlement")) {
                ListTag old = new ListTag();
                var complete = state.getList(name, Tag.TAG_COMPOUND);
                for (int i = 0; i < 17; i++) old.add(complete.getCompound(i).copy());
                state.put(name, old);
            }
            // Old saves have only the existing native item indices. Remove new empty library records.
            ListTag items = new ListTag();
            for (Tag tag : legacy.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
                var item = (CompoundTag) tag;
                if (item.getByte(SerializationConstants.SLOT) >= 0 && item.getByte(SerializationConstants.SLOT) < 24) items.add(item.copy());
            }
            legacy.put(SerializationConstants.ITEMS, items);
            current.set(replaceSnapshot(helper, original, GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(), DarkRitualMatrixBlockEntity.class, legacy));
        }).thenWaitUntil(() -> {
            advance(helper, current.get(), recipe);
            helper.assertTrue(owned(current.get(), Items.DIAMOND) == 1, "Legacy seventeen-entry paid journal could not finish after migration");
        }).thenExecute(() -> {
            var restored = current.get();
            helper.assertTrue(souls(restored) == 997 && restored.getActivationSlot().isEmpty()
                            && restored.getMaterialSlot(0).getCount() == 2 && !restored.isAutomaticCraftingEnabled(),
                    "Legacy migration replayed a paid cost, rearmed automatic starts or lost a native inventory role");
            for (int i = 0; i < 14; i++) helper.assertTrue(restored.getModuleLibrarySlot(i).isEmpty(), "Legacy migration fabricated a paid library module");
            helper.assertTrue(moduleInventory(helper, restored).size() == 1, "Legacy native module slot was moved or copied");
            scope.close();
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 240)
    public static void researchSecuritySpectatorAndOfflineOwnerAreRecheckedBeforeUnattendedStarts(GameTestHelper helper) {
        var scope = new Scope(helper);
        var denied = new GameProfile(UUID.randomUUID(), "OtherRitualOwner");
        scope.profiles = new ProfileServices(helper, List.of(scope.owner.player.getGameProfile(), denied));
        var machine = matrix(helper);
        var recipe = craft(helper, "auto_authority", "animation", ",\"research\":\"" + ResearchList.RAVAGING.getId() + "\"");
        ready(machine);
        machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
        SEHelper.removeResearch(scope.owner.player, ResearchList.RAVAGING);
        helper.assertTrue(!DarkRitualExecution.research(scope.owner.player, view(recipe)), "Fixture did not establish a real missing Goety research permission");
        authorize(helper, machine, scope.owner);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(10, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            SEHelper.addResearch(scope.owner.player, ResearchList.RAVAGING);
            machine.getSecurity().setOwnerUUID(denied.getId());
            machine.getSecurity().setMode(SecurityMode.PRIVATE);
        }).thenExecuteFor(10, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            machine.getSecurity().setOwnerUUID(scope.owner.player.getUUID());
            scope.owner.player.setGameMode(GameType.SPECTATOR);
        }).thenExecuteFor(10, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            scope.owner.player.setGameMode(GameType.SURVIVAL);
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
        }).thenExecuteFor(10, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            unchanged(helper, machine, energy, 1_000, 3);
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(owned(machine, Items.DIAMOND) == 1, "Restoring real online authority/security/research did not resume safe automation");
        }).thenExecute(() -> {
            helper.assertTrue(souls(machine) == 997, "Denied start retries consumed soul costs");
            // The listener keeps the real profile cache installed until this asynchronous test finishes.
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void anotherPublicUserCannotSilentlyRebindAutomaticAuthorityThroughOrdinaryConfiguration(GameTestHelper helper) {
        try (var owner = new Owner(helper); var visitor = new Owner(helper)) {
            var machine = matrix(helper);
            var recipe = craft(helper, "auto_public_authority", "animation", ",\"duration\":3");
            ready(machine);
            machine.getStructureModuleSlot().setStack(namedModule(DarkRitualStructureModules.Profile.ANIMATION));
            authorize(helper, machine, owner);
            UUID authority = owner.player.getUUID();
            // All clicks are ordinary authenticated public-machine actions. MODE is clicked twice so
            // the later explicit START requests a ritual, rather than paid structure assembly.
            for (int button : new int[]{DarkRitualMatrixContainer.PREVIOUS, DarkRitualMatrixContainer.NEXT,
                    DarkRitualMatrixContainer.MODE, DarkRitualMatrixContainer.MODE,
                    DarkRitualMatrixContainer.LIGHT, DarkRitualMatrixContainer.BIND}) {
                boolean accepted = machine.configure(visitor.player, button);
                if (button != DarkRitualMatrixContainer.LIGHT && button != DarkRitualMatrixContainer.BIND)
                    helper.assertTrue(accepted, "Actual public configuration action was not exercised: " + button);
                var state = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE);
                helper.assertTrue(machine.isAutomaticCraftingEnabled() && state.hasUUID("operator")
                                && state.getUUID("operator").equals(authority),
                        "A public user's ordinary configuration click silently rebound another user's automatic authority: " + button);
            }
            withRecipes(helper, List.of(recipe), () -> helper.assertTrue(whileRunning(machine,
                            () -> machine.configure(visitor.player, DarkRitualMatrixContainer.START)),
                    "The public visitor's explicit, otherwise-valid manual ritual START was refused"));
            var manual = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE);
            helper.assertTrue(machine.isBusy() && !machine.isAutomaticCraftingEnabled()
                            && manual.getUUID("operator").equals(visitor.player.getUUID())
                            && !manual.getBoolean("automatic_job"),
                    "A different user's manual START retained automatic permission or ran under the previous owner's UUID");
            helper.assertTrue(machine.configure(visitor.player, DarkRitualMatrixContainer.CANCEL)
                            && !machine.isBusy() && !machine.isAutomaticCraftingEnabled(),
                    "Canceling the visitor's manual job unexpectedly rearmed automatic crafting");
            helper.assertTrue(machine.configure(owner.player, DarkRitualMatrixContainer.AUTO)
                            && machine.isAutomaticCraftingEnabled()
                            && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE)
                            .getUUID("operator").equals(authority),
                    "The original owner could not explicitly establish new automatic authority after the manual takeover");
            helper.assertTrue(machine.configure(owner.player, DarkRitualMatrixContainer.CANCEL), "Could not disarm the completed authority fixture");
        }
        helper.succeed();
    }

    private static DarkRitualMatrixBlockEntity matrix(GameTestHelper helper) {
        return place(helper, MACHINE, GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(), DarkRitualMatrixBlockEntity.class);
    }
    private static void ready(DarkRitualMatrixBlockEntity machine) {
        machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));
        machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING, 3));
        machine.getSoulSourceSlot().setStack(totem(1_000));
    }
    private static RecipeHolder<RitualRecipe> craft(GameTestHelper helper, String id, String profile, String extra) {
        return ritual(helper, id, "craft", profile, extra);
    }
    private static RecipeHolder<RitualRecipe> rawPolicyFixture(String name, ItemStack output, boolean subclass) {
        // The native STRICT result codec rightly rejects an empty stack before policy is called.
        // Construct these two deliberately invalid extension definitions through the real native constructor.
        var ingredients = NonNullList.<Ingredient>create();
        ingredients.add(Ingredient.of(Items.STRING));
        var id = id(name);
        var factory = ResourceLocation.fromNamespaceAndPath("goety", "craft");
        var activation = Ingredient.of(Items.EMERALD);
        RitualRecipe recipe = subclass
                ? new RitualRecipe(id, "", "animation", factory, output, null, null, activation, ingredients,
                        1, -1, 3, null, "", null, "", null, "", null, 0, "") { }
                : new RitualRecipe(id, "", "animation", factory, output, null, null, activation, ingredients,
                        1, -1, 3, null, "", null, "", null, "", null, 0, "");
        return new RecipeHolder<>(id, recipe);
    }
    private static DarkRitualRecipeBridge.View view(RecipeHolder<RitualRecipe> holder) {
        var kind = switch (holder.value().getRitualType().getPath()) {
            case "enchant" -> DarkRitualRecipeBridge.Kind.ENCHANT;
            case "summon" -> DarkRitualRecipeBridge.Kind.SUMMON;
            case "convert" -> DarkRitualRecipeBridge.Kind.CONVERT;
            case "locate" -> DarkRitualRecipeBridge.Kind.LOCATE;
            case "teleport" -> DarkRitualRecipeBridge.Kind.TELEPORT;
            default -> DarkRitualRecipeBridge.Kind.CRAFT;
        };
        return new DarkRitualRecipeBridge.View(holder.id(), holder.value(), kind);
    }
    private static void authorize(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, Owner owner) {
        helper.assertTrue(machine.configure(owner.player, DarkRitualMatrixContainer.AUTO) && machine.isAutomaticCraftingEnabled(),
                "A real authorized player's opt-in AUTO action was refused");
    }
    private static void advance(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, RecipeHolder<?> recipe) {
        advance(helper, machine, List.of(recipe));
    }
    private static void advance(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, List<? extends RecipeHolder<?>> recipes) {
        withRecipes(helper, recipes, () -> tick(machine));
    }
    private static int souls(DarkRitualMatrixBlockEntity machine) { return ITotem.currentSouls(machine.getSoulSourceSlot().getStack()); }
    private record Budget(long energy, int souls) { }
    private static void unchanged(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, long energy, int souls, int materials) {
        helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy && souls(machine) == souls
                        && machine.getActivationSlot().getCount() == 1 && machine.getMaterialSlot(0).getCount() == materials,
                "A denied or waiting automatic start charged FE/souls/physical inputs");
    }
    private static ItemStack namedModule(DarkRitualStructureModules.Profile profile) {
        var result = DarkRitualStructureModules.create(profile);
        result.set(DataComponents.CUSTOM_NAME, Component.literal("Paid retained " + profile.id()));
        return result;
    }
    private static List<IInventorySlot> slots(DarkRitualMatrixBlockEntity machine) {
        List<IInventorySlot> result = new ArrayList<>();
        result.add(machine.getStructureModuleSlot());
        for (int i = 0; i < machine.getModuleLibrarySize(); i++) result.add(machine.getModuleLibrarySlot(i));
        return result;
    }
    private static Map<String, Integer> moduleInventory(GameTestHelper helper, DarkRitualMatrixBlockEntity machine) {
        Map<String, Integer> result = new HashMap<>();
        for (var slot : slots(machine)) if (!slot.isEmpty()) {
            helper.assertTrue(slot.getCount() == 1 && DarkRitualStructureModules.profile(slot.getStack()).isPresent(), "Invalid retained physical module");
            String payload = slot.getStack().save(helper.getLevel().registryAccess()).toString();
            result.merge(payload, 1, Integer::sum);
        }
        return result;
    }
    private static List<ItemStack> materials(DarkRitualMatrixBlockEntity machine) {
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < 12; i++) result.add(machine.getMaterialSlot(i).getStack().copy());
        return result;
    }
    private static void profile(GameTestHelper helper, DarkRitualMatrixBlockEntity machine, DarkRitualStructureModules.Profile expected) {
        helper.assertTrue(DarkRitualStructureModules.profile(machine.getStructureModuleSlot().getStack()).orElseThrow() == expected,
                "Actual working module does not match the current native recipe profile");
    }
    private static List<IInventorySlot> legacyNativeSlots(DarkRitualMatrixBlockEntity machine) {
        List<IInventorySlot> result = new ArrayList<>();
        result.add(machine.getNativeEnergySlot()); result.add(machine.getActivationSlot());
        for (int i = 0; i < 12; i++) result.add(machine.getMaterialSlot(i));
        for (int role = 16; role <= 19; role++) result.add(machine.getLogicalSlot(role));
        result.add(machine.getSoulSourceSlot()); result.add(machine.getStructureModuleSlot());
        result.add(machine.getBookSlot()); result.add(machine.getIgniterSlot());
        result.add(machine.getLogicalSlot(24)); result.add(machine.getLogicalSlot(25));
        return result;
    }
    private static final class Scope implements AutoCloseable, GameTestListener {
        final Owner owner;
        private ProfileServices profiles;
        private boolean closed;
        Scope(GameTestHelper helper) { owner = new Owner(helper); helper.testInfo.addListener(this); }
        @Override public void close() {
            if (!closed) {
                closed = true;
                try { owner.close(); } finally { if (profiles != null) profiles.close(); }
            }
        }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }

    /** GameTestServer omits the vanilla profile cache required by actual Mekanism security ownership. */
    private static final class ProfileServices implements AutoCloseable {
        private final MinecraftServer server;
        private java.lang.reflect.Field servicesField;
        private Services previous;
        private Services installed;
        private Path directory;
        private GameProfileCache cache;
        private boolean closed;

        ProfileServices(GameTestHelper helper, List<GameProfile> profiles) {
            server = helper.getLevel().getServer();
            try {
                servicesField = MinecraftServer.class.getDeclaredField("services");
                servicesField.setAccessible(true);
                previous = (Services) servicesField.get(server);
                directory = Files.createTempDirectory("goety-auto-gametest-profiles-");
                Path file = directory.resolve("usercache.json");
                cache = new GameProfileCache(previous.profileRepository(), file.toFile());
                // Include both real security identities, avoiding a remote lookup for a random unknown UUID.
                for (var profile : profiles) cache.add(profile);
                var persisted = new GameProfileCache(previous.profileRepository(), file.toFile());
                for (var profile : profiles) helper.assertTrue(persisted.get(profile.getId()).filter(profile::equals).isPresent(),
                        "Actual vanilla profile cache did not persist the security identity " + profile.getName());
                persisted.clearExecutor();
                installed = new Services(previous.sessionService(), previous.servicesKeySet(), previous.profileRepository(), cache);
                servicesField.set(server, installed);
                for (var profile : profiles) helper.assertTrue(server.getProfileCache() == cache
                                && mekanism.common.util.MekanismUtils.getLastKnownUsername(profile.getId()).equals(profile.getName()),
                        "Real Mekanism security cannot resolve its cached profile " + profile.getName());
            } catch (ReflectiveOperationException | java.io.IOException failure) {
                close();
                throw new AssertionError("Cannot initialize the GameTestServer's missing vanilla profile service", failure);
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            try {
                if (servicesField != null && previous != null) {
                    // Other synchronous fixture scopes preserve and restore our installed Services while we wait.
                    // Never overwrite an unrelated scope which is still active at cleanup time.
                    if (installed == null || servicesField.get(server) == installed) servicesField.set(server, previous);
                }
            } catch (IllegalAccessException failure) {
                throw new AssertionError("Cannot restore original GameTestServer services", failure);
            } finally {
                if (cache != null) cache.clearExecutor();
                if (directory != null) {
                    try {
                        Files.deleteIfExists(directory.resolve("usercache.json"));
                        Files.deleteIfExists(directory);
                    } catch (java.io.IOException failure) {
                        MekanismMagic.LOGGER.warn("Could not remove temporary Goety automatic-test profile cache {}", directory, failure);
                    }
                }
            }
        }
    }
}
