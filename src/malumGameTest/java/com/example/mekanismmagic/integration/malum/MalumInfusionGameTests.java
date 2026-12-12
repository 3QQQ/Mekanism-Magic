package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.sammy.malum.common.recipe.SpiritInfusionRecipe;
import mekanism.api.Upgrade;
import mekanism.api.Action;
import net.minecraft.core.Direction;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** Real Malum 1.8.2 recipes and real single-block machine transactions; no fake third-party recipes in production. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumInfusionGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 2, 1);
    private static final ResourceLocation FIXTURE_ID = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_infusion_fixture");

    private MalumInfusionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void everyEnabledNativeInfusionHasConservedInputsAndNativeResult(GameTestHelper helper) {
        var level = helper.getLevel();
        var catalog = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
        helper.assertTrue(catalog.recipes().size() >= 120 && catalog.skipped().isEmpty(),
                "Normal Malum baseline omitted a significant recipe family or failed ABI decoding");
        int carried = 0;
        for (var recipe : catalog.recipes()) {
            ItemStackHandler inventory = inputs(recipe);
            var planned = recipe.prepare(level, inventory).orElseThrow();
            var holder = level.getRecipeManager().byKey(recipe.id()).orElseThrow();
            var nativeRecipe = (SpiritInfusionRecipe) holder.value();
            ItemStack expected = nativeRecipe.getOutput(level, inventory.getStackInSlot(0).copy());
            helper.assertTrue(ItemStack.matches(planned.output(), expected), "Infusion did not use native dynamic output: " + recipe.id());
            int expectedInputCount = recipe.primary().count()
                    + recipe.extras().stream().mapToInt(MalumInfusionRecipe.Demand::count).sum()
                    + recipe.spirits().stream().mapToInt(MalumInfusionRecipe.Demand::count).sum();
            helper.assertTrue(planned.inputs().stream().mapToInt(use -> use.count()).sum() == expectedInputCount,
                    "Infusion allocation double spent or omitted materials: " + recipe.id());
            if (!recipe.extras().isEmpty()) {
                inventory.setStackInSlot(1, ItemStack.EMPTY);
                helper.assertTrue(recipe.prepare(level, inventory).isEmpty(), "Native matches' missing-extra hole escaped the chamber: " + recipe.id());
            }
            if (recipe.carriesComponents()) carried++;
        }
        helper.assertTrue(carried == 23, "Expected all 23 component-carrying native upgrade definitions");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockedUnpoweredStoppedAndReloadedChamberPreservesComponentsAndInputs(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            installFixture(helper, 1);
            var recipe = MalumRecipeCatalog.snapshot(manager, helper.getLevel().registryAccess()).recipes().getFirst();
            var tile = place(helper);
            ItemStack primary = new ItemStack(Items.DIAMOND_PICKAXE);
            primary.setDamageValue(137);
            primary.set(DataComponents.CUSTOM_NAME, Component.literal("Malum component retention"));
            CompoundTag custom = new CompoundTag();
            custom.putString("owner_fixture", "actual primary");
            primary.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
            var efficiency = helper.getLevel().registryAccess().holderOrThrow(Enchantments.EFFICIENCY);
            var protection = helper.getLevel().registryAccess().holderOrThrow(Enchantments.PROTECTION);
            primary.enchant(efficiency, 3);
            primary.enchant(protection, 2);
            var nativeRecipe = (SpiritInfusionRecipe) manager.byKey(FIXTURE_ID).orElseThrow().value();
            ItemStack expected = nativeRecipe.getOutput(helper.getLevel(), primary.copy());
            helper.assertTrue(EnchantmentHelper.getEnchantmentsForCrafting(expected).getLevel(efficiency) == 3
                            && EnchantmentHelper.getEnchantmentsForCrafting(expected).getLevel(protection) == 0,
                    "Native fixture no longer retains compatible and filters incompatible enchantments");
            tile.getInputSlot(0).setStack(primary);
            tile.getInputSlot(1).setStack(new ItemStack(Items.DIAMOND));
            tile.getInputSlot(2).setStack(arcane(2));
            tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            long energy = tile.getNativeEnergyContainer().getEnergy();
            tick(tile, 7);
            helper.assertTrue(tile.getProgress() == 0 && tile.getInputSlot(1).getCount() == 1
                    && tile.getNativeEnergyContainer().getEnergy() == energy, "Blocked output spent input or energy");
            tile.getNativeOutputSlot().setEmpty();
            tile.getNativeEnergyContainer().setEnergy(0);
            tick(tile, 7);
            helper.assertTrue(tile.getProgress() == 0 && tile.getInputSlot(1).getCount() == 1, "No-energy work spent material or progressed");
            tile.getNativeEnergyContainer().setEnergy(energy);
            tile.setControlType(RedstoneControl.HIGH);
            tick(tile, 7);
            helper.assertTrue(tile.getProgress() == 0, "Stopped chamber progressed");
            tile.setControlType(RedstoneControl.DISABLED);
            tick(tile, recipe.duration() / 2);
            helper.assertTrue(tile.getNativeOutputSlot().isEmpty() && tile.getInputSlot(1).getCount() == 1,
                    "Chamber committed before its complete handoff-inclusive duration");
            CompoundTag halfSaved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            ItemStack beforeReloadPrimary = tile.getInputSlot(0).getStack().copy();
            tile.loadWithComponents(halfSaved, helper.getLevel().registryAccess());
            helper.assertTrue(ItemStack.matches(beforeReloadPrimary, tile.getInputSlot(0).getStack()),
                    "Reload changed the real primary before assembly: before=" + stackText(helper, beforeReloadPrimary)
                            + ", after=" + stackText(helper, tile.getInputSlot(0).getStack()));
            int beforeProgress = halfSaved.getInt("magic_progress");
            helper.assertTrue(beforeProgress > 0 && beforeProgress < recipe.duration(),
                    "Fixture did not save an active partial operation");
            tick(tile, 1);
            CompoundTag resumed = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            helper.assertTrue(resumed.getInt("magic_progress") == beforeProgress + 1,
                    "Reload did not resume work: before=" + beforeProgress + ", after=" + resumed.getInt("magic_progress")
                            + ", beforeKey=" + halfSaved.getString("magic_active_recipe") + ", afterKey=" + resumed.getString("magic_active_recipe"));
            // Failed lookups have a five-tick retry backoff, so wall-clock
            // calls surrounding pauses are not necessarily paid work ticks.
            // Keep a finite completion bound; the exact output, once-only
            // material debit and total 360 paid ticks are asserted below.
            int resumedCalls = 0;
            while (tile.getNativeOutputSlot().isEmpty() && resumedCalls < recipe.duration() + 10) {
                tick(tile, 1);
                resumedCalls++;
            }
            helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()),
                    "Restart lost native primary components or duplicated assembly: expected=" + stackText(helper, expected)
                            + ", actual=" + stackText(helper, tile.getNativeOutputSlot().getStack())
                            + ", progress=" + tile.saveWithoutMetadata(helper.getLevel().registryAccess()).getInt("magic_progress"));
            for (int slot = 0; slot < 3; slot++) helper.assertTrue(tile.getInputSlot(slot).isEmpty(), "Input was not consumed once: slot " + slot);
            long paid = energy - tile.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(paid == (long) recipe.duration() * SpiritInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK,
                    "Duration/energy accounting disagreed with standalone chamber policy");
            tile.loadWithComponents(tile.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            tick(tile, recipe.duration() + 10);
            helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()), "Completed output duplicated after restart");
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, helper.getLevel().registryAccess());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void sameIdReloadCannotSpendOldCostsOrRetainOldProgress(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            installFixture(helper, 1);
            var tile = place(helper);
            helper.assertTrue(!tile.mekanismMagicSupportsPatternAutomation()
                            && tile.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(),
                    "Unsigned static pattern providers were advertised before role-aware support exists");
            tile.getInputSlot(0).setStack(new ItemStack(Items.DIAMOND_PICKAXE));
            tile.getInputSlot(1).setStack(new ItemStack(Items.DIAMOND));
            tile.getInputSlot(2).setStack(arcane(2));
            tick(tile, 100);
            helper.assertTrue(tile.getProgress() > 0, "Fixture did not start");
            installFixture(helper, 2);
            long energy = tile.getNativeEnergyContainer().getEnergy();
            tick(tile, 1);
            helper.assertTrue(tile.getProgress() == 0 && tile.getInputSlot(1).getCount() == 1
                            && tile.getNativeOutputSlot().isEmpty() && tile.getNativeEnergyContainer().getEnergy() == energy,
                    "Same-id replacement used the old cache, cost or progress");
            tile.getInputSlot(1).setStack(new ItemStack(Items.DIAMOND, 2));
            var recipe = MalumRecipeCatalog.snapshot(manager, helper.getLevel().registryAccess()).recipes().getFirst();
            tick(tile, recipe.duration() - 1);
            helper.assertTrue(tile.getNativeOutputSlot().isEmpty(), "Changed recipe reused old operation progress");
            tick(tile, 1);
            helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.NETHERITE_PICKAXE)
                            && tile.getInputSlot(1).isEmpty(), "Changed recipe did not charge both replacement diamonds");
            tile.getComponent().addUpgrades(Upgrade.SPEED, 4);
            tile.getComponent().addUpgrades(Upgrade.ENERGY, 4);
            tile.getNativeOutputSlot().setEmpty();
            tile.getInputSlot(0).setStack(new ItemStack(Items.DIAMOND_PICKAXE));
            tile.getInputSlot(1).setStack(new ItemStack(Items.DIAMOND, 2));
            tile.getInputSlot(2).setStack(arcane(2));
            long beforeUpgradeTick = tile.getNativeEnergyContainer().getEnergy();
            tick(tile, 1);
            helper.assertTrue(beforeUpgradeTick - tile.getNativeEnergyContainer().getEnergy()
                            == MekanismUtils.getEnergyPerTick(tile, SpiritInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK),
                    "Chamber bypassed the native energy-upgrade formula");
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, helper.getLevel().registryAccess());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void individualAutomatedSpiritInsertionAndSplitStacksPayExactlyEight(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            installFixture(helper, 1, 8);
            var tile = place(helper);
            tile.getInputSlot(0).setStack(new ItemStack(Items.DIAMOND_PICKAXE));
            tile.getInputSlot(1).setStack(new ItemStack(Items.DIAMOND));
            for (int targetSlot : new int[]{2, 3}) {
                int exposed = tile.getInventorySlots(Direction.UP).indexOf(tile.getInputSlot(targetSlot));
                helper.assertTrue(exposed >= 0, "Top machine port omitted an auxiliary slot");
                helper.assertTrue(tile.insertItem(exposed, arcane(1), Direction.UP, Action.SIMULATE).isEmpty()
                                && tile.getInputSlot(targetSlot).isEmpty(),
                        "Single spirit simulation rejected the real type or changed inventory");
                for (int count = 0; count < 4; count++) {
                    helper.assertTrue(tile.insertItem(exposed, arcane(1), Direction.UP, Action.EXECUTE).isEmpty(),
                            "Automated one-at-a-time spirit insertion required the recipe's entire eight-unit stack");
                }
                helper.assertTrue(tile.getInputSlot(targetSlot).getCount() == 4, "Inserted spirit count was not conserved");
                if (targetSlot == 2) {
                    long energy = tile.getNativeEnergyContainer().getEnergy();
                    tick(tile, 4);
                    helper.assertTrue(tile.getProgress() == 0 && tile.getNativeEnergyContainer().getEnergy() == energy,
                            "Half the required spirit count started work");
                }
            }
            var recipe = MalumRecipeCatalog.snapshot(manager, helper.getLevel().registryAccess()).recipes().getFirst();
            tick(tile, recipe.duration());
            helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.NETHERITE_PICKAXE)
                            && tile.getInputSlot(2).isEmpty() && tile.getInputSlot(3).isEmpty(),
                    "Four plus four real spirit shards did not satisfy and pay the eight-unit demand");
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, helper.getLevel().registryAccess());
        }
        helper.succeed();
    }

    private static ItemStackHandler inputs(MalumInfusionRecipe recipe) {
        var result = new ItemStackHandler(59);
        result.setStackInSlot(0, recipe.primary().examples().getFirst());
        List<MalumInfusionRecipe.Demand> demands = new ArrayList<>(recipe.extras());
        demands.addAll(recipe.spirits());
        for (int index = 0; index < demands.size(); index++) result.setStackInSlot(index + 1, demands.get(index).examples().getFirst());
        return result;
    }

    private static SpiritInfusionChamberBlockEntity place(GameTestHelper helper) {
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE, MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK.get());
        SpiritInfusionChamberBlockEntity tile = helper.getBlockEntity(MACHINE);
        tile.getNativeEnergyContainer().setEnergy(SpiritInfusionChamberBlockEntity.ENERGY_CAPACITY);
        tile.setControlType(RedstoneControl.DISABLED);
        return tile;
    }

    private static ItemStack arcane(int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("malum", "arcane_spirit")), count);
    }

    private static void tick(SpiritInfusionChamberBlockEntity tile, int ticks) {
        for (int index = 0; index < ticks; index++) tile.onUpdateServer();
    }

    private static void installFixture(GameTestHelper helper, int diamonds) {
        installFixture(helper, diamonds, 2);
    }

    private static void installFixture(GameTestHelper helper, int diamonds, int spiritCount) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "malum:spirit_infusion");
        json.addProperty("carryOverComponentData", true);
        json.add("input", ingredient("minecraft:diamond_pickaxe", 1));
        JsonArray extras = new JsonArray();
        extras.add(ingredient("minecraft:diamond", diamonds));
        json.add("extraInputs", extras);
        JsonArray spirits = new JsonArray();
        JsonObject arcane = new JsonObject();
        arcane.addProperty("type", "malum:arcane");
        arcane.addProperty("count", spiritCount);
        spirits.add(arcane);
        json.add("spirits", spirits);
        JsonObject output = new JsonObject();
        output.addProperty("id", "minecraft:netherite_pickaxe");
        output.addProperty("count", 1);
        json.add("result", output);
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        helper.getLevel().getRecipeManager().replaceRecipes(List.of(new RecipeHolder<>(FIXTURE_ID, Recipe.CODEC.parse(ops, json).getOrThrow())));
        MalumRecipeCatalog.refresh(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
    }

    private static JsonObject ingredient(String id, int count) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", id);
        ingredient.addProperty("count", count);
        return ingredient;
    }

    private static String stackText(GameTestHelper helper, ItemStack stack) {
        return stack.isEmpty() ? "EMPTY" : ItemStack.CODEC.encodeStart(
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), stack).getOrThrow().toString();
    }
}
