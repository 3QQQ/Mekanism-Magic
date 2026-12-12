package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.sammy.malum.common.recipe.spirit_repair.SpiritRepairRecipe;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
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
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumRepairGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 2, 1);
    private static final ResourceLocation FIXTURE = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_repair_fixture");
    private MalumRepairGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void everyLoadedRepairUsesNativeTargetsDynamicResultsAndExactResourceCounts(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess()).repairRecipes();
        helper.assertTrue(recipes.size() >= 20, "Expected the effective native repair family, not an invented static whitelist");
        int checked = 0;
        for (var recipe : recipes) {
            var fallback = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                    Malum182Bridge.REPAIR_FALLBACK_PREFIX + recipe.id().getPath());
            var nativeRecipe = (SpiritRepairRecipe) level.getRecipeManager().byKey(recipe.id())
                    .or(() -> level.getRecipeManager().byKey(fallback)).orElseThrow().value();
            for (var example : recipe.examples()) {
                var inventory = inputs(recipe, example.input());
                var planned = recipe.prepare(inventory).orElseThrow();
                ItemStack expected = nativeRecipe.getResultItem(example.input().copyWithCount(1));
                helper.assertTrue(ItemStack.matches(expected, planned.output()), "Repair differs from native target-dependent result: " + recipe.id());
                int expectedCount = 1 + recipe.material().count() + recipe.spirits().stream().mapToInt(MalumInfusionRecipe.Demand::count).sum();
                helper.assertTrue(planned.inputs().stream().mapToInt(use -> use.count()).sum() == expectedCount,
                        "Repair omitted material/spirits or counted the target twice: " + recipe.id());
                inventory.setStackInSlot(1, ItemStack.EMPTY);
                helper.assertTrue(recipe.prepare(inventory).isEmpty(), "Repair did not require its repair material: " + recipe.id());
                // Exercise a stack count that a future/custom inventory may permit: one operation must still output one object.
                inventory = inputs(recipe, example.input().copyWithCount(5));
                var batch = recipe.prepare(inventory).orElseThrow();
                helper.assertTrue(batch.output().getCount() == 1 && batch.inputs().getFirst().slot() == 0 && batch.inputs().getFirst().count() == 1,
                        "A stacked target multiplied a one-item repair result: " + recipe.id());
                checked++;
            }
        }
        helper.assertTrue(checked >= 30, "Effective repair catalog omitted ordinary equipment or catalyst targets");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void namedEnchantedComponentTargetSurvivesBlockedRestartAndPaysOneRepair(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipe = repair(helper, "soul_stained_steel_restoration");
        var tile = place(helper);
        ItemStack target = item("soul_stained_steel_pickaxe");
        target.set(DataComponents.MAX_DAMAGE, 4096);
        target.setDamageValue(4000);
        target.set(DataComponents.CUSTOM_NAME, Component.literal("Repair the actual tool"));
        target.enchant(level.registryAccess().holderOrThrow(Enchantments.EFFICIENCY), 3);
        CompoundTag custom = new CompoundTag();
        custom.putString("repair_owner", "keep");
        target.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        var nativeRecipe = (SpiritRepairRecipe) level.getRecipeManager().byKey(recipe.id()).orElseThrow().value();
        ItemStack expected = nativeRecipe.getResultItem(target.copyWithCount(1));
        helper.assertTrue(expected.getDamageValue() == 928, "Native repair must use the target's actual max_damage component");
        seed(tile, recipe, target);
        tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 12);
        helper.assertTrue(tile.getProgress() == 0 && tile.getNativeEnergyContainer().getEnergy() == energy
                        && ItemStack.matches(target, tile.getLogicalSlot(0).getStack()), "Blocked repair mutated its target or charged energy");
        tile.getNativeOutputSlot().setEmpty();
        tick(tile, 300);
        CompoundTag saved = tile.saveWithoutMetadata(level.registryAccess());
        int progress = saved.getInt("magic_progress");
        helper.assertTrue(progress > 0 && progress < MalumRepairRecipe.DURATION, "Repair fixture was not saved during work");
        tile.loadWithComponents(saved, level.registryAccess());
        tick(tile, 1);
        helper.assertTrue(tile.saveWithoutMetadata(level.registryAccess()).getInt("magic_progress") == progress + 1,
                "Repair restart lost paid progress");
        finish(helper, tile);
        helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()), "Repair lost native equipment components");
        for (int slot = 0; slot < 16; slot++) helper.assertTrue(tile.getLogicalSlot(slot).isEmpty(), "Repair did not debit each input once");
        helper.assertTrue(energy - tile.getNativeEnergyContainer().getEnergy() == 640L * SpiritRepairChamberBlockEntity.BASE_ENERGY_PER_TICK,
                "Repair charged idle calls or skipped its 640 working ticks");
        tile.loadWithComponents(tile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        tick(tile, 30);
        helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()), "Completed repair duplicated after reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fracturedBatchRepairsExactlyOneAndNoChangeOrMissingResourcesPauseWithReason(GameTestHelper helper) {
        var tile = place(helper);
        var recipe = repair(helper, "alchemical_impetus_restoration");
        ItemStack fractured = item("fractured_alchemical_impetus").copyWithCount(3);
        fractured.set(DataComponents.CUSTOM_NAME, Component.literal("Do not clone this batch"));
        seed(tile, recipe, fractured);
        finish(helper, tile);
        ItemStack expected = item("alchemical_impetus");
        helper.assertTrue(ItemStack.matches(expected, tile.getNativeOutputSlot().getStack()) && tile.getLogicalSlot(0).getCount() == 2,
                "Fractured repair did not return exactly one native default item from one batch target");
        var zephyr = repair(helper, "zephyr_impetus_restoration");
        ItemStack brokenZephyr = item("fractured_zephyr_impetus");
        var zephyrSource = (SpiritRepairRecipe) helper.getLevel().getRecipeManager().byKey(zephyr.id()).orElseThrow().value();
        ItemStack nativeZephyrResult = zephyrSource.getResultItem(brokenZephyr.copyWithCount(1));
        if (nativeZephyrResult.is(brokenZephyr.getItem()) && nativeZephyrResult.getDamageValue() >= brokenZephyr.getDamageValue()) {
            helper.assertTrue(zephyr.result(brokenZephyr).isEmpty(),
                    "An absent native restoration mapping was treated as progress merely by adding zero DAMAGE");
        }
        tile = place(helper);
        recipe = repair(helper, "soul_stained_steel_restoration");
        ItemStack undamaged = item("soul_stained_steel_pickaxe");
        seed(tile, recipe, undamaged);
        long energy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 20);
        helper.assertTrue(tile.getRepairStatus() == SpiritRepairChamberBlockEntity.RepairStatus.NO_CHANGE
                        && tile.getNativeEnergyContainer().getEnergy() == energy && tile.getNativeOutputSlot().isEmpty(),
                "No-change target consumed resources instead of showing its pause reason");
        ItemStack damaged = undamaged.copy();
        damaged.setDamageValue(100);
        tile.getLogicalSlot(0).setStack(damaged);
        tile.getLogicalSlot(1).setEmpty();
        tick(tile, 1);
        helper.assertTrue(tile.getRepairStatus() == SpiritRepairChamberBlockEntity.RepairStatus.MISSING_RESOURCES
                        && tile.getNativeEnergyContainer().getEnergy() == energy, "Missing repair material did not show resource backpressure");
        helper.assertTrue(!tile.mekanismMagicSupportsPatternAutomation() && !tile.mekanismMagicMatchesPattern(List.of(), List.of())
                        && tile.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(), "Dynamic repair advertised unsigned static patterns");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void repairSameIdCostAndGainReloadInvalidatesCachedWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            fixture(helper, 1, 0.25F);
            var recipe = MalumRecipeCatalog.snapshot(manager, level.registryAccess()).repairRecipes().getFirst();
            var tile = place(helper);
            ItemStack target = new ItemStack(Items.DIAMOND_PICKAXE);
            target.setDamageValue(1000);
            seed(tile, recipe, target);
            tick(tile, 100);
            helper.assertTrue(tile.getProgress() > 0, "Repair fixture never started");
            fixture(helper, 2, 0.5F);
            long energy = tile.getNativeEnergyContainer().getEnergy();
            tick(tile, 1);
            helper.assertTrue(tile.getProgress() == 0 && tile.getRepairStatus() == SpiritRepairChamberBlockEntity.RepairStatus.MISSING_RESOURCES
                            && tile.getNativeEnergyContainer().getEnergy() == energy, "Same-id repair reused old costs or progress");
            tile.getLogicalSlot(1).setStack(new ItemStack(Items.DIAMOND, 2));
            finish(helper, tile);
            var source = (SpiritRepairRecipe) manager.byKey(FIXTURE).orElseThrow().value();
            helper.assertTrue(ItemStack.matches(source.getResultItem(target.copyWithCount(1)), tile.getNativeOutputSlot().getStack())
                            && tile.getLogicalSlot(1).isEmpty(), "Reloaded repair did not use its replacement gain and material cost");
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, level.registryAccess());
        }
        helper.succeed();
    }

    private static MalumRepairRecipe repair(GameTestHelper helper, String name) {
        var id = ResourceLocation.fromNamespaceAndPath("malum", "spirit_repair/" + name);
        return MalumRecipeCatalog.snapshot(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess()).repairRecipes().stream()
                .filter(recipe -> recipe.id().equals(id)).findFirst().orElseThrow();
    }
    private static ItemStackHandler inputs(MalumRepairRecipe recipe, ItemStack target) {
        ItemStackHandler inventory = new ItemStackHandler(NativeMagicMachineBlockEntity.MACHINE_INVENTORY_SIZE);
        inventory.setStackInSlot(0, target.copy());
        List<MalumInfusionRecipe.Demand> demands = new ArrayList<>();
        demands.add(recipe.material());
        demands.addAll(recipe.spirits());
        int slot = 1;
        for (var demand : demands) {
            ItemStack ingredient = demand.examples().getFirst();
            if (ingredient.getCount() > 1) {
                int half = ingredient.getCount() / 2;
                inventory.setStackInSlot(slot++, ingredient.copyWithCount(half));
                inventory.setStackInSlot(slot++, ingredient.copyWithCount(ingredient.getCount() - half));
            } else inventory.setStackInSlot(slot++, ingredient);
        }
        return inventory;
    }
    private static void seed(SpiritRepairChamberBlockEntity tile, MalumRepairRecipe recipe, ItemStack target) {
        var inventory = inputs(recipe, target);
        for (int slot = 0; slot < 16; slot++) tile.getLogicalSlot(slot).setStack(inventory.getStackInSlot(slot));
    }
    private static SpiritRepairChamberBlockEntity place(GameTestHelper helper) {
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE, MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK.get());
        SpiritRepairChamberBlockEntity tile = helper.getBlockEntity(MACHINE);
        tile.getNativeEnergyContainer().setEnergy(SpiritRepairChamberBlockEntity.ENERGY_CAPACITY);
        tile.setControlType(RedstoneControl.DISABLED);
        return tile;
    }
    private static ItemStack item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("malum", id)).getDefaultInstance(); }
    private static void tick(SpiritRepairChamberBlockEntity tile, int ticks) { for (int tick = 0; tick < ticks; tick++) tile.onUpdateServer(); }
    private static void finish(GameTestHelper helper, SpiritRepairChamberBlockEntity tile) {
        for (int tick = 0; tick < MalumRepairRecipe.DURATION + 15 && tile.getNativeOutputSlot().isEmpty(); tick++) tile.onUpdateServer();
        helper.assertTrue(!tile.getNativeOutputSlot().isEmpty(), "Repair did not finish within its bounded work/retry window");
    }
    private static void fixture(GameTestHelper helper, int materialCount, float ratio) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "malum:spirit_repair");
        json.addProperty("durabilityPercentage", ratio);
        JsonArray targets = new JsonArray();
        targets.add("minecraft:diamond_pickaxe");
        json.add("validItems", targets);
        JsonObject material = new JsonObject();
        material.addProperty("item", "minecraft:diamond");
        material.addProperty("count", materialCount);
        json.add("repairMaterial", material);
        JsonObject arcane = new JsonObject();
        arcane.addProperty("type", "malum:arcane");
        arcane.addProperty("count", 8);
        JsonArray spirits = new JsonArray();
        spirits.add(arcane);
        json.add("spirits", spirits);
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        helper.getLevel().getRecipeManager().replaceRecipes(List.of(new RecipeHolder<>(FIXTURE, Recipe.CODEC.parse(ops, json).getOrThrow())));
        MalumRecipeCatalog.refresh(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
    }
}
