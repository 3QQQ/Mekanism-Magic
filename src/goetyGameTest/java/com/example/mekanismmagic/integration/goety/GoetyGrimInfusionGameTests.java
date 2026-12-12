package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.CursedInfuserRecipes;
import com.example.mekanismmagic.MekanismMagic;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Native recipes, four physical lanes, exact costs, component identity and real conditional loot restoration. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyGrimInfusionGameTests {
    private static final BlockPos MACHINE = new BlockPos(4, 2, 4);
    private GoetyGrimInfusionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void fourPhysicalLanesRunNativeNormalAndGrimRecipesAtOriginalTimes(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        long expectedCost = 0;
        int longest = 0;
        ItemStack[] expected = new ItemStack[4];
        for (int lane = 0; lane < 4; lane++) {
            ItemStack source = new ItemStack(lane % 2 == 0 ? Items.EMERALD : Items.OBSIDIAN);
            var recipe = GrimInfusionRecipeBridge.find(helper.getLevel(), source).orElseThrow();
            helper.assertTrue(recipe.grim() == (lane % 2 != 0), "Fixture did not select native ordinary/grim winners");
            machine.getLaneInput(lane).setStack(source);
            expected[lane] = recipe.source().assemble(new SingleRecipeInput(source.copy()), helper.getLevel().registryAccess());
            expectedCost += 50L * recipe.duration(); longest = Math.max(longest, recipe.duration());
        }
        helper.assertTrue(CursedInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.OBSIDIAN)).isEmpty(),
                "New advanced chamber widened the old ordinary chamber's grim gate");
        long energy = machine.getNativeEnergyContainer().getEnergy(), cost = expectedCost;
        tick(machine);
        int end = longest;
        for (int delay = 1; delay <= end; delay++) {
            int current = delay;
            helper.runAfterDelay(delay, () -> {
                tick(machine);
                if (current == end) {
                    for (int lane = 0; lane < 4; lane++) helper.assertTrue(machine.getLaneInput(lane).isEmpty()
                                    && ItemStack.matches(expected[lane], machine.getLaneOutput(lane).getStack())
                                    && machine.getLanePendingOutput(lane).isEmpty(),
                            "A native lane lost, duplicated, or changed its real single-item result");
                    helper.assertTrue(energy - machine.getNativeEnergyContainer().getEnergy() == cost,
                            "Four active lanes did not pay their own native-duration 50 J/t costs");
                    helper.succeed();
                }
            });
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void ordinaryLogisticsHasFourSingleItemInputsFourOutputsAndNoUnverifiedPatternCrafting(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        helper.assertTrue(machine.mekanismMagicPatternOutputs().size() == 4, "Generic output declaration lost three real outputs");
        for (int lane = 0; lane < 4; lane++) {
            var input = machine.getLaneInput(lane); var output = machine.getLaneOutput(lane);
            ItemStack offered = new ItemStack(lane % 2 == 0 ? Items.EMERALD : Items.OBSIDIAN, 64);
            helper.assertTrue(input.insertItem(offered, Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 63 && input.getCount() == 1,
                    "Native one-item lane discarded or merged a bulk logistics remainder");
            helper.assertTrue(input.extractItem(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty(),
                    "External extraction stole an input committed to its lane");
            output.setStack(new ItemStack(Items.DIAMOND));
            helper.assertTrue(output.insertItem(new ItemStack(Items.DIAMOND), Action.SIMULATE, AutomationType.EXTERNAL).getCount() == 1
                            && output.extractItem(1, Action.EXECUTE, AutomationType.EXTERNAL).is(Items.DIAMOND),
                    "Output permission differs from normal machine logistics");
            helper.assertTrue(machine.getLogicalSlot(lane) == input
                            && machine.getLogicalSlot(GrimInfusionLayout.outputLogicalIndex(lane)) == output
                            && machine.mekanismMagicPatternOutputs().get(lane) == output,
                    "Logical or shared output routing aliases a different lane");
        }
        helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation() && !machine.mekanismMagicCanAdvertisePatterns()
                        && !machine.mekanismMagicMatchesPattern(List.of(), List.of())
                        && machine.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(),
                "Four-lane dynamic scheduling exposed unverified pattern automation");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockedInvalidAndMalformedLanesDoNotBillOrStallTheirNeighbors(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("ordinary", 1, false, Items.EMERALD), fixture("grim", 1, true, Items.OBSIDIAN)), () -> {
            var machine = place(helper, MACHINE);
            machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD));
            machine.getLaneOutput(0).setStack(new ItemStack(Items.STONE, 64));
            machine.getLaneInput(1).setStack(new ItemStack(Items.OBSIDIAN));
            machine.getLaneInput(2).setStack(new ItemStack(Items.EMERALD));
            // setStack is deliberately permissive for old/corrupt saves; processing must not bulk-consume it.
            machine.getLaneInput(3).setStack(new ItemStack(Items.EMERALD, 2));
            long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
            helper.assertTrue(machine.getLaneInput(0).getCount() == 1 && machine.getLaneTicks(0) == 0
                            && machine.getLaneInput(3).getCount() == 2 && machine.hasLaneInvalidInput(3)
                            && machine.getLaneInput(1).isEmpty() && machine.getLaneInput(2).isEmpty()
                            && machine.getLanePendingOutput(1).getCount() == 1 && machine.getLanePendingOutput(2).getCount() == 1
                            && energy - machine.getNativeEnergyContainer().getEnergy() == 100,
                    "Blocked/malformed lanes were billed, consumed, or blocked their valid neighbors");
            machine.onUpdateServer();
            helper.assertTrue(machine.getLaneOutput(1).getCount() == 1 && machine.getLaneOutput(2).getCount() == 1,
                    "Paid output could not flush while redstone disabled new work");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void repeatedTickCallsPowerLossAndRedstoneNeverReplayFeesOrDiscardProgress(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD));
        long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
        for (int repeat = 0; repeat < 10; repeat++) tick(machine);
        helper.assertTrue(machine.getLaneTicks(0) == 1 && energy - machine.getNativeEnergyContainer().getEnergy() == 50,
                "Repeated server calls accelerated a lane or charged the same world tick twice");
        machine.getNativeEnergyContainer().setEnergy(0);
        helper.runAfterDelay(1, () -> {
            tick(machine);
            helper.assertTrue(machine.getLaneTicks(0) == 1 && machine.getLaneInput(0).getCount() == 1,
                    "Power loss decayed native progress or consumed an unpaid input");
            machine.getNativeEnergyContainer().setEnergy(1_000);
        });
        helper.runAfterDelay(2, () -> {
            machine.onUpdateServer();
            helper.assertTrue(machine.getLaneTicks(0) == 1 && machine.getNativeEnergyContainer().getEnergy() == 1_000,
                    "Redstone stop billed work or reset native progress");
            tick(machine);
            helper.assertTrue(machine.getLaneTicks(0) == 2 && machine.getNativeEnergyContainer().getEnergy() == 950,
                    "Power/redstone recovery did not continue the same physical item exactly once");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void deepInputComponentsAndPullReplaceCannotReusePreparedProgress(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        ItemStack input = new ItemStack(Items.EMERALD);
        CompoundTag data = new CompoundTag(); data.putString("owner", "first");
        input.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        machine.getLaneInput(0).setStack(input); tick(machine);
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.getList(GrimInfusionChamberBlockEntity.LANES_TAG, Tag.TAG_COMPOUND).getCompound(0).putInt("ticks", 12);
        machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        // Mutate in place without the inventory listener: deep snapshots must catch this too.
        CustomData.update(DataComponents.CUSTOM_DATA, machine.getLaneInput(0).getStack(), tag -> tag.putString("owner", "second"));
        helper.runAfterDelay(1, () -> {
            tick(machine);
            helper.assertTrue(machine.getLaneTicks(0) == 1 && machine.getLaneInput(0).getCount() == 1,
                    "Dynamic component replacement attached the old prepared job to a different physical input");
            ItemStack same = machine.getLaneInput(0).getStack().copy();
            machine.getLaneInput(0).setStack(ItemStack.EMPTY); machine.getLaneInput(0).setStack(same);
            helper.assertTrue(machine.getLaneTicks(0) == 0 && machine.getLanePreparedOutput(0).isEmpty(),
                    "Pull-and-replace of the same components preserved committed progress");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void unchangedRecipeReloadPreservesProgressButSameIdIngredientRewriteResetsIt(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
        var selected = GrimInfusionRecipeBridge.find(helper.getLevel(), machine.getLaneInput(0).getStack()).orElseThrow();
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.getList(GrimInfusionChamberBlockEntity.LANES_TAG, Tag.TAG_COMPOUND).getCompound(0).putInt("ticks", 12);
        machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.runAfterDelay(1, () -> {
            GrimInfusionRecipeBridge.refresh(helper.getLevel().getRecipeManager()); tick(machine);
            helper.assertTrue(machine.getLaneTicks(0) == 13, "Unchanged live recipe refresh discarded a valid restored lane");
        });
        helper.runAfterDelay(2, () -> {
            var replacement = new RecipeHolder<>(selected.id(), new CursedInfuserRecipes(selected.id(), "",
                    Ingredient.of(Items.EMERALD, Items.DIAMOND), selected.source().getResultItem(helper.getLevel().registryAccess()),
                    0, selected.duration(), selected.grim()));
            withRecipes(helper, List.of(replacement), () -> {
                tick(machine);
                helper.assertTrue(machine.getLaneTicks(0) == 1 && machine.getLaneInput(0).getCount() == 1,
                        "Same-id ingredient rewrite reused already paid progress");
            });
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void nativeResultComponentsSurviveSaveAndRefreshWithoutRebuilding(GameTestHelper helper) {
        var id = id("native_component_result");
        ItemStack result = new ItemStack(Items.DIAMOND);
        result.set(DataComponents.CUSTOM_NAME, Component.literal("Native component result"));
        result.set(DataComponents.REPAIR_COST, 7);
        CompoundTag payload = new CompoundTag(); payload.putString("provenance", "native-data-recipe");
        result.set(DataComponents.CUSTOM_DATA, CustomData.of(payload));
        var recipe = new RecipeHolder<>(id, new CursedInfuserRecipes(id, "", Ingredient.of(Items.EMERALD), result, 0, 3, true));
        AtomicReference<GrimInfusionChamberBlockEntity> tile = new AtomicReference<>();
        AtomicReference<ItemStack> expected = new AtomicReference<>();
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); tile.set(machine);
            machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
            expected.set(machine.getLanePreparedOutput(0));
            machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        });
        for (int delay = 1; delay <= 3; delay++) {
            int last = delay;
            helper.runAfterDelay(delay, () -> withRecipes(helper, List.of(recipe), () -> {
                var machine = tile.get(); tick(machine);
                if (last == 3) {
                    helper.assertTrue(ItemStack.matches(machine.getLaneOutput(0).getStack(), result)
                                    && ItemStack.matches(machine.getLaneOutput(0).getStack(), expected.get())
                                    && machine.getLaneInput(0).isEmpty() && machine.getLanePendingOutput(0).isEmpty(),
                            "Recipe refresh/chunk restore lost a real native recipe's output components");
                    helper.succeed();
                }
            }));
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void canonicalNativeComponentsKeepEquivalentJobsButChangedComponentsResetSameId(GameTestHelper helper) {
        var recipeId = id("canonical_components");
        var first = nativeComponentRecipe(recipeId, false, 7);
        var reordered = nativeComponentRecipe(recipeId, true, 7);
        var changed = nativeComponentRecipe(recipeId, true, 8);
        AtomicReference<GrimInfusionChamberBlockEntity> tile = new AtomicReference<>();
        AtomicReference<String> signature = new AtomicReference<>();
        withRecipes(helper, List.of(first), () -> {
            var machine = place(helper, MACHINE); tile.set(machine);
            machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
            signature.set(GrimInfusionRecipeBridge.signature(GrimInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).orElseThrow(), helper.getLevel()));
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            saved.getList(GrimInfusionChamberBlockEntity.LANES_TAG, Tag.TAG_COMPOUND).getCompound(0).putInt("ticks", 12);
            machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        });
        helper.runAfterDelay(1, () -> withRecipes(helper, List.of(reordered), () -> {
            var view = GrimInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).orElseThrow();
            helper.assertTrue(signature.get().equals(GrimInfusionRecipeBridge.signature(view, helper.getLevel())),
                    "Equivalent native component maps changed the persistent canonical definition signature");
            tick(tile.get());
            helper.assertTrue(tile.get().getLaneTicks(0) == 13, "Equivalent component insertion order discarded valid saved work");
        }));
        helper.runAfterDelay(2, () -> withRecipes(helper, List.of(changed), () -> {
            var view = GrimInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).orElseThrow();
            helper.assertTrue(!signature.get().equals(GrimInfusionRecipeBridge.signature(view, helper.getLevel())),
                    "Changed native result components were omitted from the persistent recipe signature");
            tick(tile.get());
            helper.assertTrue(tile.get().getLaneTicks(0) == 1
                            && ItemStack.matches(tile.get().getLanePreparedOutput(0), changed.value().getResultItem(helper.getLevel().registryAccess())),
                    "Same-id native component rewrite retained stale progress or the old prepared component result");
            helper.succeed();
        }));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 15)
    public static void samePreviewUnknownAssembleR1R2CannotResumeSavedWorkOrAppearInCatalog(GameTestHelper helper) {
        var recipeId = id("unknown_r1_r2");
        ItemStack preview = new ItemStack(Items.DIAMOND);
        var nativeRecipe = new RecipeHolder<>(recipeId, new CursedInfuserRecipes(recipeId, "", Ingredient.of(Items.EMERALD), preview, 0, 20, true));
        AtomicInteger assemblies = new AtomicInteger();
        var r1 = unknownRecipe(recipeId, "R1 hidden assemble", assemblies);
        var r2 = unknownRecipe(recipeId, "R2 hidden assemble", assemblies);
        helper.assertTrue(ItemStack.matches(r1.value().getResultItem(helper.getLevel().registryAccess()), r2.value().getResultItem(helper.getLevel().registryAccess()))
                        && r1.value().getCookingTime() == r2.value().getCookingTime(),
                "R1/R2 negative fixture changed a visible signature field instead of its hidden assemble semantics");
        AtomicReference<GrimInfusionChamberBlockEntity> tile = new AtomicReference<>();
        withRecipes(helper, List.of(nativeRecipe), () -> {
            var machine = place(helper, MACHINE); tile.set(machine);
            machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            saved.getList(GrimInfusionChamberBlockEntity.LANES_TAG, Tag.TAG_COMPOUND).getCompound(0).putInt("ticks", 12);
            machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        });
        for (int delay = 1; delay <= 2; delay++) {
            var unknown = delay == 1 ? r1 : r2;
            int last = delay;
            helper.runAfterDelay(delay, () -> withRecipes(helper, List.of(unknown), () -> {
                var machine = tile.get(); long energy = machine.getNativeEnergyContainer().getEnergy();
                helper.assertTrue(GrimInfusionRecipeBridge.scan(helper.getLevel().getRecipeManager()).isEmpty()
                                && GrimInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).isEmpty(),
                        "Unknown assemble subclass was advertised or admitted by the live native-only catalog");
                tick(machine);
                helper.assertTrue(machine.getLaneTicks(0) == 0 && machine.getLanePreparedOutput(0).isEmpty()
                                && machine.getLaneInput(0).getCount() == 1 && machine.getLanePendingOutput(0).isEmpty()
                                && machine.getLaneOutput(0).isEmpty() && machine.getNativeEnergyContainer().getEnergy() == energy
                                && assemblies.get() == 0,
                        "Same-id unknown R1/R2 reused a saved job, invoked hidden assemble, or consumed resources");
                // Re-run the actual saved-state chain before R2: rejection cannot depend on an object token.
                machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                if (last == 2) helper.succeed();
            }));
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unknownFirstNativeWinnerCannotFallBackToAnAdvertisedDifferentRecipe(GameTestHelper helper) {
        var unknown = unknownRecipe(id("aa_unknown_first"), "hidden result", new AtomicInteger());
        var fallback = fixture("zz_native_fallback", 1, true, Items.EMERALD);
        withRecipes(helper, List.of(unknown, fallback), () -> {
            var input = new ItemStack(Items.EMERALD);
            var winner = helper.getLevel().getRecipeManager().getRecipeFor(com.Polarice3.Goety.common.crafting.ModRecipeSerializer.CURSED_INFUSER.get(),
                    new SingleRecipeInput(input), helper.getLevel()).orElseThrow();
            helper.assertTrue(winner.id().equals(unknown.id()), "Negative fixture did not establish an unknown native first winner");
            var catalog = GrimInfusionRecipeBridge.scan(helper.getLevel().getRecipeManager());
            helper.assertTrue(catalog.size() == 1 && catalog.getFirst().id().equals(fallback.id())
                            && GrimInfusionRecipeBridge.find(helper.getLevel(), input).isEmpty(),
                    "Bridge silently bypassed an unknown native first winner to run a different advertised recipe");
            var machine = place(helper, MACHINE);
            helper.assertTrue(machine.getLaneInput(0).insertItem(input, Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 1
                            && machine.getLaneInput(0).isEmpty(), "Automation admitted unsupported unknown first-match work");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void outputSimulationCallbackClosingRedstoneStopsBeforeAnyLaneIsBilled(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("output_callback", 1, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE); fillInputs(machine);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withWrappedOutputInsertion(machine, () -> machine.setControlType(RedstoneControl.HIGH), () -> tick(machine));
            assertNoPaidWork(helper, machine, energy, "Output simulation callback stopped the machine but processing continued");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void energySimulationCallbackClosingRedstoneStopsBeforeExecuteAndLaterLanes(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("energy_sim_callback", 1, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE); fillInputs(machine);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withWrappedEnergyExtraction(machine, 1, () -> machine.setControlType(RedstoneControl.HIGH), () -> tick(machine));
            assertNoPaidWork(helper, machine, energy, "Energy SIMULATE callback stopped the machine but execute/later lanes continued");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void energyExecuteCallbackClosingRedstoneRefundsTickAndStopsLaterLanes(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("energy_execute_callback", 1, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE); fillInputs(machine);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withWrappedEnergyExtraction(machine, 2, () -> machine.setControlType(RedstoneControl.HIGH), () -> tick(machine));
            assertNoPaidWork(helper, machine, energy, "Energy EXECUTE callback stop retained this tick's fee or advanced another lane");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void energyExecuteCallbackReplacingInputRefundsWithoutConsumingReplacement(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("energy_replacement_callback", 1, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE); machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withWrappedEnergyExtraction(machine, 2, () -> {
                machine.getLaneInput(0).setStack(new ItemStack(Items.DIAMOND)); machine.onUpdateServer();
            }, () -> tick(machine));
            helper.assertTrue(machine.getLaneInput(0).getStack().is(Items.DIAMOND) && machine.getLaneInput(0).getCount() == 1
                            && machine.getLaneTicks(0) == 0 && machine.getLanePendingOutput(0).isEmpty()
                            && machine.getLaneOutput(0).isEmpty() && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Native energy callback attached paid work to, or consumed, a replacement physical input");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void paidOutputSimulationReplacingRealHostNeverRestoresOldBlockOrBillsLaterLanes(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("removed_host_callback", 1, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE);
            machine.getLaneInput(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
            ItemStack paid = machine.getLanePendingOutput(0);
            helper.assertTrue(!paid.isEmpty() && machine.getLaneInput(0).isEmpty(), "Fixture did not create a paid delivery");
            for (int lane = 1; lane < 4; lane++) machine.getLaneInput(lane).setStack(new ItemStack(Items.EMERALD));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withWrappedOutputInsertion(machine, () -> helper.getLevel().setBlockAndUpdate(machine.getBlockPos(), Blocks.GOLD_BLOCK.defaultBlockState()),
                    machine::onUpdateServer);
            helper.assertTrue(helper.getLevel().getBlockState(machine.getBlockPos()).is(Blocks.GOLD_BLOCK)
                            && helper.getLevel().getBlockEntity(machine.getBlockPos()) == null && machine.isRemoved()
                            && machine.getNativeEnergyContainer().getEnergy() == energy
                            && ItemStack.matches(machine.getLanePendingOutput(0), paid) && machine.getLaneOutput(0).isEmpty(),
                    "Old host finished/rewrote the replacement block, billed, or delivered into a removed inventory");
            for (int lane = 1; lane < 4; lane++) helper.assertTrue(machine.getLaneInput(lane).getCount() == 1
                            && machine.getLaneTicks(lane) == 0 && machine.getLanePendingOutput(lane).isEmpty(),
                    "Removed host advanced a later lane after the paid-output callback");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void speedAndEnergyUpgradesUseNativePerLaneCostAndTimeRules(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        machine.getComponent().addUpgrades(Upgrade.SPEED, 4); machine.getComponent().addUpgrades(Upgrade.ENERGY, 4);
        for (int lane = 0; lane < 4; lane++) machine.getLaneInput(lane).setStack(new ItemStack(Items.EMERALD));
        var recipe = GrimInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).orElseThrow();
        int required = Math.max(1, MekanismUtils.getTicks(machine, recipe.duration()));
        long cost = MekanismUtils.getEnergyPerTick(machine, GrimInfusionChamberBlockEntity.BASE_ENERGY_PER_LANE);
        long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
        helper.assertTrue(required < recipe.duration() && energy - machine.getNativeEnergyContainer().getEnergy() == 4 * cost,
                "Speed/energy upgrades invented a free lane or ignored the native usage formula");
        for (int lane = 0; lane < 4; lane++) helper.assertTrue(machine.getLaneRequired(lane) == required && machine.getLaneTicks(lane) == 1,
                "A lane used a custom grim acceleration instead of original time plus native upgrades");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void actualConditionalLootDropAndPlacePreservesAllLanesAndPaidOutputWithoutReplay(GameTestHelper helper) {
        withRecipes(helper, List.of(fixture("paid", 1, true, Items.OBSIDIAN), fixture("in_progress", 20, false, Items.EMERALD)), () -> {
            var machine = place(helper, MACHINE);
            machine.getLaneInput(0).setStack(new ItemStack(Items.OBSIDIAN));
            ItemStack input = new ItemStack(Items.EMERALD);
            input.set(DataComponents.CUSTOM_NAME, Component.literal("Original lane two"));
            input.set(DataComponents.REPAIR_COST, 11);
            machine.getLaneInput(1).setStack(input);
            machine.getLaneInput(2).setStack(new ItemStack(Items.EMERALD));
            machine.getLaneOutput(3).setStack(new ItemStack(Items.GOLD_INGOT, 7));
            long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
            ItemStack paid = machine.getLanePendingOutput(0);
            helper.assertTrue(!paid.isEmpty() && machine.getLaneInput(0).isEmpty(), "Fixture did not create a paid pending result");
            machine.getLaneOutput(0).setStack(new ItemStack(Items.STONE, 64));
            var restored = dropAndPlace(helper, machine, new BlockPos(6, 2, 4));
            helper.assertTrue(ItemStack.matches(restored.getLanePendingOutput(0), paid) && restored.getLaneInput(0).isEmpty()
                            && ItemStack.matches(restored.getLaneInput(1).getStack(), input) && restored.getLaneTicks(1) == 1
                            && restored.getLaneTicks(2) == 1 && restored.getLaneOutput(3).getCount() == 7,
                    "Real loot/portable placement lost a lane, component identity, pending result, or visible output");
            restored.onUpdateServer();
            helper.assertTrue(ItemStack.matches(restored.getLanePendingOutput(0), paid), "Blocked paid result disappeared during placement");
            restored.getLaneOutput(0).setStack(ItemStack.EMPTY);
            for (int repeat = 0; repeat < 10; repeat++) restored.onUpdateServer();
            helper.assertTrue(ItemStack.matches(restored.getLaneOutput(0).getStack(), paid) && restored.getLanePendingOutput(0).isEmpty()
                            && restored.getLaneInput(0).isEmpty() && restored.getLaneTicks(1) == 1
                            && restored.getNativeEnergyContainer().getEnergy() == energy - 150,
                    "Restored paid delivery repeated material/FE costs or produced the same consumed lane twice");
        });
        helper.succeed();
    }

    private static RecipeHolder<CursedInfuserRecipes> fixture(String name, int ticks, boolean grim, Item... inputs) {
        var id = id(name);
        ItemStack result = new ItemStack(Items.DIAMOND);
        result.set(DataComponents.CUSTOM_NAME, Component.literal("Native result " + name));
        return new RecipeHolder<>(id, new CursedInfuserRecipes(id, "", Ingredient.of(inputs), result, 0, ticks, grim));
    }
    private static RecipeHolder<CursedInfuserRecipes> unknownRecipe(ResourceLocation id, String hiddenName, AtomicInteger assemblies) {
        return new RecipeHolder<>(id, new CursedInfuserRecipes(id, "", Ingredient.of(Items.EMERALD), new ItemStack(Items.DIAMOND), 0, 20, true) {
            @Override public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
                assemblies.incrementAndGet();
                var output = new ItemStack(Items.DIAMOND);
                output.set(DataComponents.CUSTOM_NAME, Component.literal(hiddenName));
                return output;
            }
        });
    }
    private static RecipeHolder<CursedInfuserRecipes> nativeComponentRecipe(ResourceLocation id, boolean reverse, int repairCost) {
        ItemStack result = new ItemStack(Items.DIAMOND);
        CompoundTag data = new CompoundTag();
        if (reverse) { data.putString("z_last", "same"); data.putInt("a_first", 1); }
        else { data.putInt("a_first", 1); data.putString("z_last", "same"); }
        if (reverse) {
            result.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            result.set(DataComponents.REPAIR_COST, repairCost);
            result.set(DataComponents.CUSTOM_NAME, Component.literal("Same native result"));
        } else {
            result.set(DataComponents.CUSTOM_NAME, Component.literal("Same native result"));
            result.set(DataComponents.REPAIR_COST, repairCost);
            result.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        }
        return new RecipeHolder<>(id, new CursedInfuserRecipes(id, "", Ingredient.of(Items.EMERALD), result, 0, 20, true));
    }
    private static void fillInputs(GrimInfusionChamberBlockEntity machine) {
        for (int lane = 0; lane < 4; lane++) machine.getLaneInput(lane).setStack(new ItemStack(Items.EMERALD));
    }
    private static void assertNoPaidWork(GameTestHelper helper, GrimInfusionChamberBlockEntity machine, long energy, String reason) {
        helper.assertTrue(!machine.canFunction() && machine.getNativeEnergyContainer().getEnergy() == energy, reason);
        for (int lane = 0; lane < 4; lane++) helper.assertTrue(machine.getLaneInput(lane).getCount() == 1
                        && machine.getLaneTicks(lane) == 0 && machine.getLanePendingOutput(lane).isEmpty() && machine.getLaneOutput(lane).isEmpty(), reason);
    }
    /** Instrument actual native storage admission, rather than admitting an unverifiable recipe subclass. */
    @SuppressWarnings("unchecked")
    private static void withWrappedEnergyExtraction(GrimInfusionChamberBlockEntity machine, int call, Runnable callback, Runnable action) {
        try {
            var container = machine.getNativeEnergyContainer();
            var field = BasicEnergyContainer.class.getDeclaredField("canExtract"); field.setAccessible(true);
            var original = (Predicate<AutomationType>) field.get(container);
            AtomicInteger calls = new AtomicInteger();
            field.set(container, (Predicate<AutomationType>) automation -> {
                boolean allowed = original.test(automation);
                if (automation == AutomationType.INTERNAL && calls.incrementAndGet() == call) callback.run();
                return allowed;
            });
            try { action.run(); } finally { field.set(container, original); }
            if (calls.get() < call) throw new AssertionError("Actual native energy callback fixture was never exercised");
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Could not instrument native energy callback", failure); }
    }
    @SuppressWarnings("unchecked")
    private static void withWrappedOutputInsertion(GrimInfusionChamberBlockEntity machine, Runnable callback, Runnable action) {
        try {
            var slot = machine.getLaneOutput(0);
            var field = BasicInventorySlot.class.getDeclaredField("canInsert"); field.setAccessible(true);
            var original = (BiPredicate<ItemStack, AutomationType>) field.get(slot);
            AtomicInteger calls = new AtomicInteger();
            field.set(slot, (BiPredicate<ItemStack, AutomationType>) (stack, automation) -> {
                boolean allowed = original.test(stack, automation);
                if (automation == AutomationType.INTERNAL && calls.incrementAndGet() == 1) callback.run();
                return allowed;
            });
            try { action.run(); } finally { field.set(slot, original); }
            if (calls.get() < 1) throw new AssertionError("Actual native output simulation fixture was never exercised");
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Could not instrument native output callback", failure); }
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "grim_test/" + path); }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable action) {
        var manager = helper.getLevel().getRecipeManager();
        var original = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.copyOf(recipes)); GrimInfusionRecipeBridge.refresh(manager); action.run(); }
        finally { manager.replaceRecipes(original); GrimInfusionRecipeBridge.refresh(manager); }
    }
    private static GrimInfusionChamberBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos.below(), Blocks.AIR); helper.setBlock(pos, Blocks.AIR);
        helper.setBlock(pos, GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK.get());
        GrimInfusionChamberBlockEntity machine = helper.getBlockEntity(pos);
        machine.getNativeEnergyContainer().setEnergy(1_000_000); machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static void tick(GrimInfusionChamberBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED);
        try { machine.onUpdateServer(); } finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static GrimInfusionChamberBlockEntity dropAndPlace(GameTestHelper helper, GrimInfusionChamberBlockEntity original, BlockPos target) {
        var level = helper.getLevel(); var pos = original.getBlockPos(); var state = original.getBlockState();
        // Exercise this new block's actual conditional loot table before the global portable-state event.
        var loot = Block.getDrops(state, level, pos, original);
        helper.assertTrue(loot.stream().filter(stack -> stack.is(GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK.asItem()))
                .mapToInt(ItemStack::getCount).sum() == 1, "Actual integration-gated loot did not drop exactly one machine");
        var drops = new ArrayList<ItemEntity>();
        for (var stack : loot) drops.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), stack));
        original.setRemoved();
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, pos, state, original, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1,
                "Conditional loot/event duplicated or omitted the machine's portable lane data");
        ItemStack item = ItemStack.parse(level.registryAccess(), stateful.getFirst().save(level.registryAccess())).orElseThrow();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var restored = place(helper, target);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, restored.getBlockPos(), item),
                "Real machine item placement omitted custom lane state");
        restored.applyComponentsFromItemStack(item); restored.setControlType(RedstoneControl.HIGH); return restored;
    }
}
