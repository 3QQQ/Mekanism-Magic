package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real Goety recipes on a real server, including progression, restart and backpressure. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyCursedInfusionGameTests {
    private static final BlockPos MACHINE = new BlockPos(4, 2, 4);
    private GoetyCursedInfusionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void cursedInfusionRunsWithoutExternalSpawnerAndChargesExactJoules(GameTestHelper helper) {
        var machine = place(helper);
        var nativeRecipe = CursedInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.EMERALD)).orElseThrow();
        helper.assertTrue(!CursedInfusionRecipeBridge.scan(helper.getLevel().getRecipeManager()).isEmpty(), "No live Goety recipes loaded");
        helper.assertTrue(CursedInfusionRecipeBridge.find(helper.getLevel(), new ItemStack(Items.OBSIDIAN)).isEmpty(),
                "Ordinary chamber bypassed the grim-only crypt stone progression");
        input(machine).setStack(new ItemStack(Items.EMERALD, 2));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        for (int tick = 0; tick < nativeRecipe.duration(); tick++) machine.onUpdateServer();
        ItemStack expected = nativeRecipe.source().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(
                new ItemStack(Items.EMERALD)), helper.getLevel().registryAccess());
        helper.assertTrue(input(machine).getCount() == 1 && ItemStack.matches(output(machine).getStack(), expected),
                "Single-block infusion consumed the wrong amount or diverged from native assemble");
        helper.assertTrue(energy - machine.getNativeEnergyContainer().getEnergy() == 50L * nativeRecipe.duration(),
                "Runtime power did not match the registered 50 J/t profile");
        helper.assertTrue(input(machine).extractItem(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty(),
                "External extraction can steal the input slot");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void infusionPreservesProgressAcrossSaveAndStopsWithFullOutputOrRedstone(GameTestHelper helper) {
        var machine = place(helper);
        input(machine).setStack(new ItemStack(Items.EMERALD));
        for (int tick = 0; tick < 10; tick++) machine.onUpdateServer();
        int progress = machine.getProgress();
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        machine.onUpdateServer();
        helper.assertTrue(machine.getProgress() == progress + 1, "Ordinary restart discarded a valid in-progress recipe");
        output(machine).setStack(new ItemStack(Items.STONE, 64));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        progress = machine.getProgress();
        for (int tick = 0; tick < 80; tick++) machine.onUpdateServer();
        helper.assertTrue(input(machine).getCount() == 1 && machine.getProgress() == progress
                        && machine.getNativeEnergyContainer().getEnergy() == energy,
                "Full output consumed power, input or progress");
        output(machine).setStack(ItemStack.EMPTY);
        machine.setControlType(RedstoneControl.HIGH);
        machine.onUpdateServer();
        helper.assertTrue(!machine.canFunction() && machine.getProgress() == progress
                        && machine.getNativeEnergyContainer().getEnergy() == energy,
                "Redstone stop did not gate processing");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void catalogRefreshKeepsValidProgressAndSpeedUpgradeUsesNativeDuration(GameTestHelper helper) {
        var machine = place(helper);
        machine.getComponent().addUpgrades(Upgrade.SPEED, 4);
        machine.getComponent().addUpgrades(Upgrade.ENERGY, 4);
        input(machine).setStack(new ItemStack(Items.EMERALD));
        machine.onUpdateServer();
        int previous = machine.getProgress();
        long revision = CursedInfusionRecipeBridge.revision(helper.getLevel().getRecipeManager());
        CursedInfusionRecipeBridge.refresh(helper.getLevel().getRecipeManager());
        helper.assertTrue(CursedInfusionRecipeBridge.revision(helper.getLevel().getRecipeManager()) != revision,
                "Refresh did not invalidate the live catalog revision");
        machine.onUpdateServer();
        helper.assertTrue(machine.getProgress() == previous + 1 && machine.getProgressRequired() < 60,
                "Unchanged reload reset work or speed upgrades bypassed native duration math");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void changedIngredientOrGrimGateInvalidatesSameIdWork(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        java.util.List<net.minecraft.world.item.crafting.RecipeHolder<?>> original = java.util.List.copyOf(manager.getRecipes());
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "goety_reload_fixture");
        try {
            manager.replaceRecipes(java.util.List.of(fixture(id, false, Items.EMERALD)));
            CursedInfusionRecipeBridge.refresh(manager);
            var machine = place(helper);
            input(machine).setStack(new ItemStack(Items.EMERALD));
            for (int tick = 0; tick < 12; tick++) machine.onUpdateServer();
            helper.assertTrue(machine.getProgress() == 12, "Fixture did not start");
            // Same id, time and output: only the accepted ingredient set changes.
            manager.replaceRecipes(java.util.List.of(fixture(id, false, Items.EMERALD, Items.DIAMOND)));
            CursedInfusionRecipeBridge.refresh(manager);
            machine.onUpdateServer();
            helper.assertTrue(machine.getProgress() == 1, "Same-id ingredient rewrite reused old paid progress");
            manager.replaceRecipes(java.util.List.of(fixture(id, true, Items.EMERALD)));
            CursedInfusionRecipeBridge.refresh(manager);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            for (int tick = 0; tick < 80; tick++) machine.onUpdateServer();
            helper.assertTrue(input(machine).getCount() == 1 && output(machine).getStack().isEmpty()
                            && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Reloaded grim-only recipe survived in an ordinary chamber's active cache");
        } finally {
            manager.replaceRecipes(original);
            CursedInfusionRecipeBridge.refresh(manager);
        }
        helper.succeed();
    }

    private static net.minecraft.world.item.crafting.RecipeHolder<com.Polarice3.Goety.common.crafting.CursedInfuserRecipes>
    fixture(net.minecraft.resources.ResourceLocation id, boolean grim, net.minecraft.world.item.Item... inputs) {
        return new net.minecraft.world.item.crafting.RecipeHolder<>(id,
                new com.Polarice3.Goety.common.crafting.CursedInfuserRecipes(id, "",
                        net.minecraft.world.item.crafting.Ingredient.of(inputs), new ItemStack(Items.DIAMOND), 0, 60, grim));
    }

    private static CursedInfusionChamberBlockEntity place(GameTestHelper helper) {
        helper.setBlock(MACHINE.below(), Blocks.AIR);
        helper.setBlock(MACHINE, GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK.get());
        CursedInfusionChamberBlockEntity machine = helper.getBlockEntity(MACHINE);
        machine.getNativeEnergyContainer().setEnergy(1_000_000L);
        return machine;
    }
    private static mekanism.api.inventory.IInventorySlot input(CursedInfusionChamberBlockEntity machine) {
        return machine.getLogicalSlot(0);
    }
    private static mekanism.api.inventory.IInventorySlot output(CursedInfusionChamberBlockEntity machine) {
        return machine.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
    }
}
