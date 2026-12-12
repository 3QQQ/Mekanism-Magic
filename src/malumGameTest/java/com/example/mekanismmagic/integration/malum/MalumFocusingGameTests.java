package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.sammy.malum.common.item.augment.MendingDiffuserItem;
import com.sammy.malum.common.item.augment.core.SympathyDrive;
import com.sammy.malum.core.systems.artifice.*;
import com.sammy.malum.core.systems.recipe.SpiritBasedRecipeInput;
import com.sammy.malum.registry.common.MalumDataMaps;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** World-ticked tests: never call the protected work loop to bypass Mek/AE lifecycle hooks. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumFocusingGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 2, 1);
    private MalumFocusingGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fourteenBundledDefinitionsAndEffectiveNativeRecipesKeepClassifiedMatchingAndCosts(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess());
        var definitions = level.getServer().getResourceManager().listResources("recipe/spirit_crucible", id -> id.getNamespace().equals("malum") && id.getPath().endsWith(".json"));
        int bundled = 0, conditional = 0;
        for (var resource : definitions.values()) {
            try (var reader = resource.openAsReader()) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                if (!json.has("type") || !json.get("type").getAsString().equals("malum:spirit_focusing")) continue;
                bundled++;
                if (json.has("neoforge:conditions")) conditional++;
            } catch (java.io.IOException failure) { throw new AssertionError("Cannot inspect actual native focusing resource", failure); }
        }
        helper.assertTrue(bundled == 14 && conditional == 9, "Fixed native resources must contain fourteen definitions, nine tag-conditional (not fourteen guaranteed live recipes)");
        var nativeRecipes = level.getRecipeManager().getAllRecipesFor(com.sammy.malum.registry.common.recipe.MalumRecipeTypes.SPIRIT_FOCUSING.get()).stream()
                .filter(holder -> holder.value().getClass() == com.sammy.malum.common.recipe.SpiritFocusingRecipe.class).toList();
        helper.assertTrue(!recipes.isEmpty() && recipes.size() == nativeRecipes.size()
                        && recipes.stream().allMatch(view -> nativeRecipes.stream().anyMatch(holder -> holder.id().equals(view.id()) && holder.value() == view.source())),
                "Bridge must cover actual effective native RecipeManager definitions, not manufacture conditionally absent recipes; live=" + nativeRecipes.size() + " bridge=" + recipes.size());
        for (var view : recipes) {
            var source = view.source();
            ItemStack impetus = source.input.getItems()[0].copyWithCount(1);
            var spirits = source.spirits.stream().map(spirit -> spirit.asItemStack().copyWithCount(spirit.count())).toList();
            var nativeInput = new SpiritBasedRecipeInput(impetus, spirits);
            helper.assertTrue(source.matches(nativeInput, level), "Native example fails " + view.id());
            helper.assertTrue(SpiritFocusingRecipeBridge.find(level, impetus, spirits).isPresent(), "Bridge dropped " + view.id());
            if (!spirits.isEmpty()) {
                List<ItemStack> missing = new ArrayList<>(spirits.stream().map(ItemStack::copy).toList());
                missing.getFirst().shrink(1);
                helper.assertTrue(!source.matches(new SpiritBasedRecipeInput(impetus, missing), level), "Count-sensitive spirit cost was weakened " + view.id());
            }
            helper.assertTrue(source.time > 0 && source.durabilityCost >= 0 && !source.output.isEmpty(), "Invalid native fee/output " + view.id());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void nativeInstabilityZeroOneAndAboveOneHaveDistinctRealImpetusDamage(GameTestHelper helper) {
        var recipe = recipe(helper);
        List<SpiritFocusingCrucibleBlockEntity> tiles = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            var tile = place(helper, MACHINE.offset(i * 2, 0, 0));
            seed(tile, recipe);
            var attributes = attributes(1, i, 0);
            restorePlan(helper, tile, recipe, attributes, recipe.source().time - .5F);
            tiles.add(tile);
        }
        helper.runAtTickTime(8, () -> {
            for (int i = 0; i < 3; i++) {
                int expected = recipe.source().durabilityCost * (i == 0 ? 1 : i == 1 ? 2 : 4);
                var tile = tiles.get(i);
                helper.assertTrue(tile.getLogicalSlot(0).getStack().getDamageValue() == expected, "Native instability branch " + i + " did not charge " + expected);
                helper.assertTrue(outputCount(tile) == recipe.source().output.getCount(), "Base result missing/duplicated at instability " + i);
                for (int spirit = 1; spirit <= 4; spirit++) helper.assertTrue(tile.getLogicalSlot(spirit).isEmpty(), "Classified spirit was not consumed exactly once");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void fortunePaysCompleteNativeResultStacksAndDoesNotConsumeImpetus(GameTestHelper helper) {
        var recipe = recipe(helper);
        var tile = place(helper, MACHINE); seed(tile, recipe);
        ItemStack original = tile.getLogicalSlot(0).getStack().copy();
        original.set(DataComponents.CUSTOM_NAME, Component.literal("Actual retained impetus"));
        tile.getLogicalSlot(0).setStack(original);
        restorePlan(helper, tile, recipe, attributes(1, 0, 2), recipe.source().time - .5F);
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(outputCount(tile) == recipe.source().output.getCount() * 3, "Integer fortune must produce base plus two COMPLETE native batches");
            helper.assertTrue(tile.getLogicalSlot(0).getCount() == 1 && tile.getLogicalSlot(0).getStack().getHoverName().equals(original.getHoverName()), "Impetus was consumed or stripped of components");
            helper.assertTrue(tile.getPendingOutputs().isEmpty(), "Small fortune batch failed ordinary output delivery");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 70)
    public static void fractionalProgressAndAllCoreAttributeStateSurvivePhysicalNbtRestart(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        var attributes = attributes(.25F, 0, 0);
        attributes.tunedAttribute = ArtificeAttributeType.FOCUSING_SPEED;
        attributes.causticSynergy.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.CAUSTIC_SYNERGY, .75F));
        attributes.resonanceTuning.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.RESONANCE_TUNING, .4F));
        attributes.misfortuneReversal.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.MISFORTUNE_REVERSAL, 1));
        attributes.chainProcessingBonus = .2F; attributes.sympathyDamageStacks = 7; attributes.sympathyBuffStrength = .35F; attributes.sympathyBuffedCycles = 2;
        restorePlan(helper, tile, recipe, attributes, 1.125F);
        final float[] savedProgress = {0};
        helper.runAtTickTime(5, () -> {
            savedProgress[0] = tile.getFocusingProgress();
            helper.assertTrue(savedProgress[0] > 1.125F && savedProgress[0] % 1 != 0, "Focusing progress was truncated to integer ticks");
            tile.setControlType(RedstoneControl.HIGH);
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(tile.getFocusingProgress() == savedProgress[0], "Restart lost float work");
            var restored = tile.getAttributes();
            for (var type : ArtificeAttributeType.CRUCIBLE_ATTRIBUTES) helper.assertTrue(type.getAttributeValue(restored).getValue(restored)
                    == type.getAttributeValue(attributes).getValue(attributes), "Attribute CODEC lost " + type.getId());
            helper.assertTrue(restored.sympathyDamageStacks == 7 && restored.sympathyBuffedCycles == 2 && restored.tunedAttribute == attributes.tunedAttribute,
                    "Tuning/chain/sympathy state did not survive");
        });
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(tile.getFocusingProgress() == savedProgress[0], "Redstone-off restart continued new work");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void queuedFortuneSurvivesFullOutputAndRestartWithoutAnotherDebitOrReroll(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        // One ordinary result can fit initially; a guaranteed fortune batch exceeds the deck.
        for (int i = 16; i < 20; i++) tile.getLogicalSlot(i).setStack(recipe.source().output.copyWithCount(recipe.source().output.getMaxStackSize()));
        tile.getLogicalSlot(16).setStack(recipe.source().output.copyWithCount(recipe.source().output.getMaxStackSize() - recipe.source().output.getCount()));
        restorePlan(helper, tile, recipe, attributes(1, 0, 2), recipe.source().time - .5F);
        final int[] expectedPending = {0}; final int[] damage = {0};
        helper.runAtTickTime(5, () -> {
            expectedPending[0] = tile.getPendingOutputs().stream().mapToInt(ItemStack::getCount).sum();
            damage[0] = tile.getLogicalSlot(0).getStack().getDamageValue();
            helper.assertTrue(expectedPending[0] == recipe.source().output.getCount() * 2, "Fortune overflow was discarded or refused before its one-time outcome");
            tile.setControlType(RedstoneControl.HIGH);
            tile.loadWithComponents(tile.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            for (int i = 16; i < 20; i++) tile.getLogicalSlot(i).setEmpty();
        });
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(outputCount(tile) == expectedPending[0] && tile.getPendingOutputs().isEmpty(), "Paid fortune did not flush while redstone-paused after restart");
            helper.assertTrue(tile.getLogicalSlot(0).getStack().getDamageValue() == damage[0], "Delivery reran random craft/durability fee");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void blockedOutputAndRedstoneDoNotBurnFuelOrChargeFe(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        tile.getLogicalSlot(15).setStack(item("spirit_catalyzer").copyWithCount(8));
        tile.getLogicalSlot(28).setStack(new ItemStack(Items.COAL, 16));
        for (int i = 16; i < 20; i++) tile.getLogicalSlot(i).setStack(new ItemStack(Items.COBBLESTONE, 64));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(tile.getNativeEnergyContainer().getEnergy() == energy && tile.getLogicalSlot(28).getCount() == 16 && tile.getFocusingProgress() == 0,
                    "Blocked output charged FE/fuel/work");
            for (int i = 16; i < 20; i++) tile.getLogicalSlot(i).setEmpty();
            tile.setControlType(RedstoneControl.HIGH);
        });
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(tile.getNativeEnergyContainer().getEnergy() == energy && tile.getLogicalSlot(28).getCount() == 16 && tile.getActiveCatalyzerMask() == 0,
                    "Paused machine initialized fuel-consuming native modifiers");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void eightCatalyzersBurnEightRealFuelsRetainEightContainerItemsAndFloatBurnTime(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        tile.getLogicalSlot(15).setStack(item("spirit_catalyzer").copyWithCount(8));
        int[] supplied = {0};
        helper.onEachTick(() -> {
            if (supplied[0] >= 8 || !tile.getLogicalSlot(28).isEmpty()) return;
            var top = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), net.minecraft.core.Direction.UP);
            int fuelIndex = tile.getInventorySlots(net.minecraft.core.Direction.UP).indexOf(tile.getLogicalSlot(28));
            helper.assertTrue(top != null && fuelIndex >= 0 && fuelIndex < top.getSlots(), "Real top logistics omitted the shared actual-fuel input");
            var bucket = new ItemStack(Items.LAVA_BUCKET);
            helper.assertTrue(top.insertItem(fuelIndex, bucket, false).isEmpty() && tile.getLogicalSlot(28).getCount() == 1,
                    "Real ordinary top logistics must feed exactly one legal native lava bucket at a time");
            supplied[0]++;
        });
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(supplied[0] == 8 && tile.getActiveCatalyzerMask() == 255 && tile.getLogicalSlot(28).isEmpty(),
                "Waiting for eight independent sources to each pay one of eight legitimately supplied native fuels"))
                .thenExecute(() -> {
            int buckets = 0;
            for (int i = 16; i < 20; i++) if (tile.getLogicalSlot(i).getStack().is(Items.BUCKET)) buckets += tile.getLogicalSlot(i).getCount();
            buckets += tile.getPendingOutputs().stream().filter(stack -> stack.is(Items.BUCKET)).mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(buckets == 8, "Catalyzers voided or multiplied actual fuel containers");
            float[] burns = new float[8];
            float nativeHalfDuration = new ItemStack(Items.LAVA_BUCKET).getBurnTime(net.minecraft.world.item.crafting.RecipeType.SMELTING) / 2F;
            for (int i = 0; i < 8; i++) {
                burns[i] = tile.getCatalyzerBurnTicks(i);
                helper.assertTrue(burns[i] > 0 && burns[i] < nativeHalfDuration, "A catalyzer omitted the native half-duration/rate debit: " + i);
            }
            helper.assertTrue(burns[0] < burns[7], "Sequentially fueled sources did not retain independently aged float fuel state");
            tile.setControlType(RedstoneControl.HIGH);
            tile.loadWithComponents(tile.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            for (int i = 0; i < 8; i++) helper.assertTrue(tile.getCatalyzerBurnTicks(i) == burns[i], "Independent float fuel state changed on save/load: " + i);
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void illegalOverstackedNativeFuelPausesWithoutClampingAwaySavedObjects(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        tile.getLogicalSlot(15).setStack(item("spirit_catalyzer").copyWithCount(8));
        ((mekanism.common.inventory.slot.BasicInventorySlot) tile.getLogicalSlot(28)).setStackUnchecked(new ItemStack(Items.LAVA_BUCKET, 8));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(tile.getFocusingStatus() == SpiritFocusingCrucibleBlockEntity.Status.INVALID && tile.getLogicalSlot(28).getCount() == 8
                            && tile.getNativeEnergyContainer().getEnergy() == energy && tile.getFocusingProgress() == 0
                            && tile.getActiveCatalyzerMask() == 0 && tile.getPendingOutputs().isEmpty() && outputCount(tile) == 0,
                    "Malformed saved fuel overstack was processed/clamped, lost objects or acquired free burn credit");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void nativeZeroFuelRateStillEnablesCatalyzersWithoutInventingAFuelFee(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        for (int i = 10; i <= 13; i++) tile.getLogicalSlot(i).setStack(item("blazing_diode"));
        tile.getLogicalSlot(15).setStack(item("spirit_catalyzer").copyWithCount(8));
        helper.runAtTickTime(6, () -> {
            helper.assertTrue(tile.getActiveCatalyzerMask() == 255 && tile.getFocusingProgress() > 0 && tile.getLogicalSlot(28).isEmpty(),
                    "Native four-diodes zero fuel-rate branch was rejected or charged imaginary fuel");
            helper.assertTrue(tile.getAttributes().fuelUsageRate.getValue(tile.getAttributes()) == 0, "Real native diode modifiers were not applied");
            for (int i = 0; i < 8; i++) helper.assertTrue(tile.getCatalyzerBurnTicks(i) == 0, "Zero-rate catalyzer accrued fake burn credit/debt");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unknownNativeWinnerDoesNotFallThroughAndSameIdRecipeReloadChangesSignature(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var original = List.copyOf(manager.getRecipes());
        var source = recipe(helper).source();
        var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "focusing_winner_fixture");
        ItemStack impetus = source.input.getItems()[0].copyWithCount(1);
        var spirits = source.spirits.stream().map(spirit -> spirit.asItemStack()).toList();
        try {
            var first = new com.sammy.malum.common.recipe.SpiritFocusingRecipe(source.input, source.output, source.spirits, source.time, source.durabilityCost);
            manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(id, first)));
            var before = SpiritFocusingRecipeBridge.find(helper.getLevel(), impetus, spirits).orElseThrow();
            var second = new com.sammy.malum.common.recipe.SpiritFocusingRecipe(source.input, source.output, source.spirits, source.time + 1, source.durabilityCost + 1);
            manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(id, second)));
            var after = SpiritFocusingRecipeBridge.find(helper.getLevel(), impetus, spirits).orElseThrow();
            helper.assertTrue(!before.signature().equals(after.signature()), "RecipeManager same-id replacement reused cached duration/durability signature");
            var unknown = new com.sammy.malum.common.recipe.SpiritFocusingRecipe(source.input, source.output, source.spirits, 1, 0) { };
            boolean checkedUnknownWinner = false;
            // Native map order is not the input list order: select an actual native unknown
            // winner while retaining a fully matching ordinary fallback in the same manager.
            for (int attempt = 0; attempt < 64; attempt++) {
                var unknownId = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "focusing_unknown_winner_" + attempt);
                manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(unknownId, unknown),
                        new net.minecraft.world.item.crafting.RecipeHolder<>(id, second)));
                var winner = manager.getRecipeFor(com.sammy.malum.registry.common.recipe.MalumRecipeTypes.SPIRIT_FOCUSING.get(),
                        new SpiritBasedRecipeInput(impetus, spirits), helper.getLevel()).orElseThrow();
                if (winner.value().getClass() == com.sammy.malum.common.recipe.SpiritFocusingRecipe.class) continue;
                checkedUnknownWinner = true;
                helper.assertTrue(SpiritFocusingRecipeBridge.scan(manager, helper.getLevel().registryAccess()).size() == 1
                        && SpiritFocusingRecipeBridge.find(helper.getLevel(), impetus, spirits).isEmpty(), "Unknown native winner was bypassed for an ordinary matching fallback");
                break;
            }
            helper.assertTrue(checkedUnknownWinner, "Could not create native unknown-winner ordering fixture");
        } finally { manager.replaceRecipes(original); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void impetusFractureUsesActualNativeDataMapInsteadOfInventedItemId(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        ItemStack target = tile.getLogicalSlot(0).getStack().copy();
        var map = target.getItem().builtInRegistryHolder().getData(MalumDataMaps.FRACTURED_IMPETUS_VARIANT);
        helper.assertTrue(map != null, "Native impetus fixture lacks its real fracture mapping");
        target.setDamageValue(target.getMaxDamage() - 1); tile.getLogicalSlot(0).setStack(target);
        restorePlan(helper, tile, recipe, attributes(1, 0, 0), recipe.source().time - .5F);
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(tile.getLogicalSlot(0).getStack().is(map.otherImpetus().value()), "Break did not use actual native fracture map");
            helper.assertTrue(outputCount(tile) == recipe.source().output.getCount(), "Last impetus use lost its paid product");
            var restored = map.otherImpetus().value().builtInRegistryHolder().getData(MalumDataMaps.REPAIRED_IMPETUS_VARIANT);
            helper.assertTrue(restored != null && restored.otherImpetus().value() == target.getItem(), "Test did not consult true paired repaired map");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void nativeRestorationAndSympathyCycleUseActualDynamicMaximumDamage(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        ItemStack target = tile.getLogicalSlot(0).getStack().copy();
        target.set(DataComponents.MAX_DAMAGE, 10000); target.setDamageValue(1000); tile.getLogicalSlot(0).setStack(target);
        var attributes = attributes(1, 0, 0);
        attributes.restorationChance.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.RESTORATION_CHANCE, 1));
        attributes.misfortuneReversal.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.MISFORTUNE_REVERSAL, 1));
        attributes.sympathyDamageStacks = 5;
        var expectedAttributes = FocusingAttributeState.load(FocusingAttributeState.save(attributes));
        ItemStack expected = target.copy(); expected.setDamageValue(expected.getDamageValue() + recipe.source().durabilityCost);
        SympathyDrive.completeCycle(expectedAttributes, recipe.source().durabilityCost);
        helper.assertTrue(MendingDiffuserItem.repairImpetus(helper.getLevel(), expectedAttributes, expected), "Guaranteed native restoration did not apply");
        SympathyDrive.repairImpetus(helper.getLevel(), expectedAttributes, expected);
        restorePlan(helper, tile, recipe, attributes, recipe.source().time - .5F);
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(ItemStack.matches(expected, tile.getLogicalSlot(0).getStack()), "Restoration/sympathy differs from native API using actual components");
            helper.assertTrue(tile.getAttributes().sympathyBuffedCycles == 3 && tile.getAttributes().sympathyDamageStacks == 0
                    && tile.getAttributes().sympathyBuffStrength == expectedAttributes.sympathyBuffStrength, "Native sympathy aftermath was flattened");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void guaranteedNativeShieldAndChainKeepRealFollowUpProgressAndBonus(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        for (int i = 1; i <= recipe.source().spirits.size(); i++) tile.getLogicalSlot(i).growStack(tile.getLogicalSlot(i).getCount(), Action.EXECUTE);
        var attributes = attributes(1, 2, 0);
        attributes.damageAbsorptionChance.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.DAMAGE_ABSORPTION_CHANCE, 1));
        attributes.chainFocusingChance.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.CHAIN_FOCUSING_CHANCE, 1));
        restorePlan(helper, tile, recipe, attributes, recipe.source().time - .5F);
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(tile.getLogicalSlot(0).getStack().getDamageValue() == 0, "Native guaranteed shield still charged instability durability");
            helper.assertTrue(tile.getAttributes().chainProcessingBonus >= .2F && tile.getFocusingProgress() > recipe.source().time - 10,
                    "Warping chain lost its real carried float progress/attribute bonus");
            helper.assertTrue(outputCount(tile) == recipe.source().output.getCount(), "Chain duplicated an unpaid second craft");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void genuineOrdinaryAndCoreAugmentsAreNotLogisticOutputsOrFreePatterns(GameTestHelper helper) {
        var tile = place(helper, MACHINE);
        tile.getLogicalSlot(10).setStack(item("shielding_apparatus")); tile.getLogicalSlot(14).setStack(item("sympathy_drive"));
        helper.assertTrue(tile.getLogicalSlot(10).extractItem(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty()
                && tile.getLogicalSlot(14).extractItem(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty(), "An ordinary pipe can steal retained augments");
        helper.assertTrue(!tile.getLogicalSlot(10).isItemValid(item("sympathy_drive")) && !tile.getLogicalSlot(14).isItemValid(item("shielding_apparatus")), "Ordinary/core distinction was lost");
        helper.assertTrue(!tile.mekanismMagicSupportsPatternAutomation() && !tile.mekanismMagicMatchesPattern(List.of(), List.of())
                && tile.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(), "Random focusing falsely advertised static AE recipes");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void suspiciousDeviceRoundTripsTheRealRegisteredDelayedNativeWorldEvent(GameTestHelper helper) {
        var event = new FocusingSuspiciousDeviceEvent();
        event.setPosition(helper.absolutePos(MACHINE)).setData(List.of(1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8), 1, 20);
        var saved = event.serializeNBT();
        var restored = event.type.createInstance(saved);
        helper.assertTrue(restored instanceof FocusingSuspiciousDeviceEvent && restored instanceof com.sammy.malum.common.worldevent.SuspiciousDeviceTriggerWorldEvent,
                "Reload fell back to a native event which cannot recognize the actual machine");
        helper.assertTrue(restored.type == MalumRegistries.FOCUSING_SUSPICIOUS_DEVICE.get() && restored.serializeNBT().equals(saved), "Dangerous event lost delay/position/intensities/type across NBT");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60, batch = "malum_focusing_hazard")
    public static void nativeDangerousEventActuallyDestroysThisMachineAfterItsDelay(GameTestHelper helper) {
        var tile = place(helper, MACHINE);
        var event = new FocusingSuspiciousDeviceEvent();
        event.setPosition(tile.getBlockPos()).setData(List.of(1), 1, 4);
        team.lodestar.lodestone.handlers.WorldEventHandler.addWorldEvent(helper.getLevel(), event);
        helper.runAtTickTime(1, () -> helper.assertTrue(helper.getLevel().getBlockEntity(tile.getBlockPos()) == tile, "Suspicious device bypassed native delay"));
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(helper.getLevel().getBlockEntity(tile.getBlockPos()) != tile && tile.isRemoved(),
                    "Real registered native explosion/blight event failed to recognize/destroy this machine");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80, batch = "malum_focusing_hazard")
    public static void realSuspiciousCoreArmsItsNativeDangerAfterOnePaidFocusingCraft(GameTestHelper helper) {
        var recipe = recipe(helper); var tile = place(helper, MACHINE); seed(tile, recipe);
        tile.getLogicalSlot(14).setStack(item("suspicious_device"));
        var attributes = new ArtificeAttributeData(tile).applyModifierInfluence(new ArtificeInfluenceData(new java.util.LinkedHashSet<>()));
        restorePlan(helper, tile, recipe, attributes, recipe.source().time - .5F);
        helper.runAtTickTime(6, () -> {
            helper.assertTrue(helper.getLevel().getBlockEntity(tile.getBlockPos()) == tile && outputCount(tile) == recipe.source().output.getCount(),
                    "Suspicious core failed paid craft or bypassed its delayed native consequence");
        });
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(helper.getLevel().getBlockEntity(tile.getBlockPos()) != tile, "Suspicious core was accepted as a harmless stat-only augment");
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void tuningForkStateUsesNativeSelectionAndDoesNotConsumeToolOrInitializeFuel(GameTestHelper helper) {
        var tile = place(helper, MACHINE);
        tile.getLogicalSlot(15).setStack(item("spirit_catalyzer")); tile.getLogicalSlot(28).setStack(new ItemStack(Items.COAL, 4));
        tile.setControlType(RedstoneControl.HIGH);
        ItemStack tool = item("tuning_fork");
        helper.assertTrue(tool.is(com.sammy.malum.registry.common.MalumTags.ItemTags.IS_ARTIFICE_TOOL), "Native tuning tool tag missing");
        tile.tune(helper.getLevel());
        helper.assertTrue(tile.getAttributes().tunedAttribute == ArtificeAttributeType.FOCUSING_SPEED && tile.getLogicalSlot(28).getCount() == 4,
                "Native tuning selection or paused fuel protection changed");
        var expected = FocusingAttributeState.load(FocusingAttributeState.save(tile.getAttributes()));
        expected.selectNextAttributeForTuning(); expected.applyTuning();
        tile.tune(helper.getLevel());
        helper.assertTrue(tile.getAttributes().tunedAttribute == expected.tunedAttribute && tool.getCount() == 1,
                "Native tuning cycle was replaced or consumed its real tool");
        helper.succeed();
    }

    private static SpiritFocusingRecipeBridge.View recipe(GameTestHelper helper) {
        return SpiritFocusingRecipeBridge.scan(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess()).stream()
                .filter(view -> view.source().durabilityCost > 0 && view.source().input.getItems().length > 0
                        && view.source().input.getItems()[0].isDamageableItem()
                        && view.source().input.getItems()[0].getMaxDamage() > view.source().durabilityCost * 8
                        && view.source().input.getItems()[0].getItem().builtInRegistryHolder().getData(MalumDataMaps.FRACTURED_IMPETUS_VARIANT) != null)
                .findFirst().orElseThrow();
    }
    private static SpiritFocusingCrucibleBlockEntity place(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, Blocks.AIR); helper.setBlock(position, MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK.get());
        SpiritFocusingCrucibleBlockEntity tile = helper.getBlockEntity(position);
        tile.getNativeEnergyContainer().setEnergy(SpiritFocusingCrucibleBlockEntity.ENERGY_CAPACITY); tile.setControlType(RedstoneControl.DISABLED);
        return tile;
    }
    private static void seed(SpiritFocusingCrucibleBlockEntity tile, SpiritFocusingRecipeBridge.View recipe) {
        tile.getLogicalSlot(0).setStack(recipe.source().input.getItems()[0].copyWithCount(1));
        for (int i = 0; i < recipe.source().spirits.size(); i++) tile.getLogicalSlot(i + 1).setStack(recipe.source().spirits.get(i).asItemStack());
    }
    private static ArtificeAttributeData attributes(float speed, float instability, float fortune) {
        var attributes = new ArtificeAttributeData();
        attributes.focusingSpeed.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.FOCUSING_SPEED, speed));
        attributes.instability.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.INSTABILITY, instability));
        attributes.fortuneChance.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.FORTUNE_CHANCE, fortune));
        return attributes;
    }
    private static void restorePlan(GameTestHelper helper, SpiritFocusingCrucibleBlockEntity tile,
                                    SpiritFocusingRecipeBridge.View recipe, ArtificeAttributeData attributes, float progress) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = tile.saveWithoutMetadata(registries); CompoundTag state = saved.getCompound(SpiritFocusingCrucibleBlockEntity.SAVE_KEY);
        state.put("attributes", FocusingAttributeState.save(attributes)); state.putFloat("progress", progress);
        var actual = SpiritFocusingRecipeBridge.find(helper.getLevel(), tile.getLogicalSlot(0).getStack(), java.util.stream.IntStream.rangeClosed(1, 4)
                .mapToObj(index -> tile.getLogicalSlot(index).getStack()).filter(stack -> !stack.isEmpty()).toList()).orElseThrow();
        state.putString("recipe", actual.id() + ":" + actual.signature()); state.put("impetus", tile.getLogicalSlot(0).getStack().save(registries));
        ListTag modules = new ListTag();
        for (int slot : new int[]{10, 11, 12, 13, 14, 15, 20, 21, 22, 23, 24, 25, 26, 27}) modules.add(tile.getLogicalSlot(slot).getStack().saveOptional(registries));
        state.put("modules", modules); saved.put(SpiritFocusingCrucibleBlockEntity.SAVE_KEY, state);
        tile.loadWithComponents(saved, registries);
    }
    private static int outputCount(SpiritFocusingCrucibleBlockEntity tile) {
        int count = tile.getPendingOutputs().stream().mapToInt(ItemStack::getCount).sum();
        for (int i = 16; i < 20; i++) count += tile.getLogicalSlot(i).getCount();
        return count;
    }
    private static ItemStack item(String path) { return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("malum", path)).getDefaultInstance(); }
}
