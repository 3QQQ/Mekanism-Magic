package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.sammy.malum.common.recipe.RuneworkingRecipe;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumRunicGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 2, 1);
    private MalumRunicGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allTwentyFourNativeRunesConsumeBothRolesIncludingSplitSpiritStacks(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess()).runicRecipes();
        helper.assertTrue(recipes.size() == 24, "Expected all 24 bundled runeworking recipes");
        for (var recipe : recipes) {
            var tile = place(helper);
            tile.getLogicalSlot(0).setStack(recipe.primary().examples().getFirst());
            ItemStack secondary = recipe.secondary().examples().getFirst();
            int half = secondary.getCount() / 2;
            helper.assertTrue(tile.getLogicalSlot(1).insertItem(secondary.copyWithCount(1), Action.SIMULATE, AutomationType.EXTERNAL).isEmpty()
                            && tile.getLogicalSlot(1).isEmpty(), "Single-item auxiliary insertion rejected or mutated its simulation");
            for (int count = 0; count < half; count++) {
                helper.assertTrue(tile.getLogicalSlot(1).insertItem(secondary.copyWithCount(1), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(),
                        "A single valid secondary item was rejected: " + recipe.id());
            }
            long energy = tile.getNativeEnergyContainer().getEnergy();
            tick(tile, 4);
            helper.assertTrue(tile.getProgress() == 0 && tile.getNativeEnergyContainer().getEnergy() == energy,
                    "Half of a rune's secondary requirement began work");
            tile.getLogicalSlot(2).setStack(secondary.copyWithCount(secondary.getCount() - half));
            finish(helper, tile);
            var source = (RuneworkingRecipe) level.getRecipeManager().byKey(recipe.id()).orElseThrow().value();
            ItemStack expected = source.getResultItem(level.registryAccess()).copy();
            helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()), "Rune differs from native output: " + recipe.id());
            for (int slot = 0; slot < 3; slot++) helper.assertTrue(tile.getLogicalSlot(slot).isEmpty(), "Rune left a paid input unconsumed: " + recipe.id());
            helper.assertTrue(energy - tile.getNativeEnergyContainer().getEnergy() == 20L * RunicInscriberBlockEntity.BASE_ENERGY_PER_TICK,
                    "Rune did not charge exactly twenty working ticks: " + recipe.id());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void runeOutputPowerRedstoneRestartAndPatternGatesConserveWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipe = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess()).runicRecipes().getFirst();
        var tile = place(helper);
        tile.getLogicalSlot(0).setStack(recipe.primary().examples().getFirst());
        tile.getLogicalSlot(1).setStack(recipe.secondary().examples().getFirst());
        tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 30);
        helper.assertTrue(tile.getProgress() == 0 && tile.getNativeEnergyContainer().getEnergy() == energy,
                "Blocked rune output spent energy or work");
        tile.getNativeOutputSlot().setEmpty();
        tile.getNativeEnergyContainer().setEnergy(0);
        tick(tile, 10);
        tile.setControlType(RedstoneControl.HIGH);
        tile.getNativeEnergyContainer().setEnergy(energy);
        tick(tile, 10);
        helper.assertTrue(tile.getProgress() == 0, "Paused rune progressed");
        tile.setControlType(RedstoneControl.DISABLED);
        tick(tile, 12);
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        int progress = saved.getInt("magic_progress");
        helper.assertTrue(progress > 0 && progress < 20, "Rune fixture was not saved partway through work");
        tile.loadWithComponents(saved, level.registryAccess());
        tick(tile, 1);
        helper.assertTrue(tile.saveWithoutMetadata(level.registryAccess()).getInt("magic_progress") == progress + 1,
                "Rune restarted its paid progress during ordinary loading");
        finish(helper, tile);
        helper.assertTrue(ItemStack.matches(recipe.output(), tile.getNativeOutputSlot().getStack())
                        && energy - tile.getNativeEnergyContainer().getEnergy() == 20L * RunicInscriberBlockEntity.BASE_ENERGY_PER_TICK,
                "Rune restart changed output or charged idle calls");
        helper.assertTrue(!tile.mekanismMagicSupportsPatternAutomation() && !tile.mekanismMagicMatchesPattern(List.of(), List.of())
                        && tile.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(), "Unsigned rune patterns were enabled");
        tile.getNativeOutputSlot().setEmpty();
        tile.getLogicalSlot(0).setStack(recipe.primary().examples().getFirst());
        tile.getLogicalSlot(1).setStack(recipe.secondary().examples().getFirst());
        tile.getComponent().addUpgrades(Upgrade.SPEED, 4);
        tile.getComponent().addUpgrades(Upgrade.ENERGY, 4);
        long before = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 1);
        helper.assertTrue(before - tile.getNativeEnergyContainer().getEnergy()
                        == MekanismUtils.getEnergyPerTick(tile, RunicInscriberBlockEntity.BASE_ENERGY_PER_TICK), "Rune bypassed native upgrade power");
        helper.succeed();
    }

    private static RunicInscriberBlockEntity place(GameTestHelper helper) {
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE, MalumRegistries.RUNIC_INSCRIBER_BLOCK.get());
        RunicInscriberBlockEntity tile = helper.getBlockEntity(MACHINE);
        tile.getNativeEnergyContainer().setEnergy(RunicInscriberBlockEntity.ENERGY_CAPACITY);
        tile.setControlType(RedstoneControl.DISABLED);
        return tile;
    }
    private static void tick(RunicInscriberBlockEntity tile, int ticks) { for (int tick = 0; tick < ticks; tick++) tile.onUpdateServer(); }
    private static void finish(GameTestHelper helper, RunicInscriberBlockEntity tile) {
        for (int tick = 0; tick < 35 && tile.getNativeOutputSlot().isEmpty(); tick++) tile.onUpdateServer();
        helper.assertTrue(!tile.getNativeOutputSlot().isEmpty(), "Rune did not finish within its bounded active/lookup window");
    }
}
