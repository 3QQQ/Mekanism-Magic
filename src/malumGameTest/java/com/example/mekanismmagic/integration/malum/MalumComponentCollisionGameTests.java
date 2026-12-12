package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.sammy.malum.common.recipe.SpiritInfusionRecipe;
import com.sammy.malum.common.recipe.spirit_repair.SpiritRepairRecipe;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Actual Aa/BB component-hash collisions must never make a saved or active dynamic output belong to the wrong object. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumComponentCollisionGameTests {
    private static final BlockPos ORIGINAL = new BlockPos(1, 2, 1);
    private static final BlockPos RESTORED = new BlockPos(4, 2, 1);
    private static final ResourceLocation INFUSION = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "collision_infusion");
    private static final ResourceLocation REPAIR = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "collision_repair");

    private MalumComponentCollisionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void collidingRealComponentsInvalidateActiveRepairAndInfusionOutputCaches(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            install(helper);
            for (boolean repair : List.of(false, true)) {
                var tile = place(helper, repair, ORIGINAL);
                ItemStack first = target("Aa");
                ItemStack second = target("BB");
                ItemStack firstResult = nativeResult(helper, repair, first);
                ItemStack secondResult = nativeResult(helper, repair, second);
                assertCollision(helper, first, second, "input");
                assertCollision(helper, firstResult, secondResult, "native dynamic output");
                seed(tile, first);
                tick(tile, 12);
                helper.assertTrue(tile.getProgress() > 0 && tile.getNativeOutputSlot().isEmpty(), "Fixture did not cache an unfinished first target");
                tile.getLogicalSlot(0).setStack(second);
                finish(helper, tile, repair);
                verify(helper, tile, firstResult, secondResult, repair ? "active repair" : "active infusion");
            }
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, helper.getLevel().registryAccess());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void collidingTargetSwapBeforeColdSaveAndRealDropCannotReusePriorOutputComponents(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            install(helper);
            for (boolean repair : List.of(false, true)) {
                for (boolean drop : List.of(false, true)) {
                    var tile = place(helper, repair, ORIGINAL);
                    ItemStack first = target("Aa");
                    ItemStack second = target("BB");
                    ItemStack firstResult = nativeResult(helper, repair, first);
                    ItemStack secondResult = nativeResult(helper, repair, second);
                    assertCollision(helper, first, second, "cold input");
                    assertCollision(helper, firstResult, secondResult, "cold dynamic output");
                    seed(tile, first);
                    tick(tile, duration(repair) / 2);
                    helper.assertTrue(tile.getProgress() > 0 && tile.getNativeOutputSlot().isEmpty(), "Cold fixture was not saved during work");
                    // Do not let a processing tick rebuild the Aa plan before saving the same-hash BB inventory.
                    tile.getLogicalSlot(0).setStack(second);
                    NativeMagicMachineBlockEntity restored;
                    if (drop) restored = dropAndPlace(helper, tile, repair);
                    else {
                        CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
                        tile.setRemoved();
                        helper.setBlock(ORIGINAL, Blocks.AIR);
                        restored = place(helper, repair, RESTORED);
                        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
                    }
                    helper.assertTrue(ItemStack.matches(second, restored.getLogicalSlot(0).getStack()),
                            "Cold restore lost the real BB target before processing");
                    finish(helper, restored, repair);
                    verify(helper, restored, firstResult, secondResult,
                            (repair ? "repair" : "infusion") + (drop ? " drop/place" : " cold save/load"));
                }
            }
        } finally {
            manager.replaceRecipes(original);
            MalumRecipeCatalog.refresh(manager, helper.getLevel().registryAccess());
        }
        helper.succeed();
    }

    private static void assertCollision(GameTestHelper helper, ItemStack first, ItemStack second, String role) {
        helper.assertTrue(first.getItem() == second.getItem() && first.getCount() == second.getCount()
                        && first.getComponents().hashCode() == second.getComponents().hashCode()
                        && !ItemStack.isSameItemSameComponents(first, second),
                "Fixture does not create a real same-item/count Aa/BB hash collision for " + role);
    }

    private static void verify(GameTestHelper helper, NativeMagicMachineBlockEntity tile,
                               ItemStack firstResult, ItemStack secondResult, String context) {
        ItemStack actual = tile.getNativeOutputSlot().getStack();
        helper.assertTrue(ItemStack.matches(secondResult, actual) && !ItemStack.matches(firstResult, actual),
                "Same-hash " + context + " reused the Aa output instead of actual BB components: expected="
                        + text(helper, secondResult) + ", actual=" + text(helper, actual));
        for (int slot = 0; slot < 16; slot++) helper.assertTrue(tile.getLogicalSlot(slot) == null || tile.getLogicalSlot(slot).isEmpty(),
                "Same-hash " + context + " did not consume exactly its one target/material/spirit set");
        tick(tile, 15);
        helper.assertTrue(ItemStack.matches(secondResult, tile.getNativeOutputSlot().getStack()),
                "Same-hash " + context + " generated a second completed item");
    }

    private static NativeMagicMachineBlockEntity place(GameTestHelper helper, boolean repair, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR);
        helper.setBlock(pos, repair ? MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK.get() : MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK.get());
        NativeMagicMachineBlockEntity tile = helper.getBlockEntity(pos);
        tile.getNativeEnergyContainer().setEnergy(2_000_000L);
        tile.setControlType(RedstoneControl.DISABLED);
        return tile;
    }

    private static NativeMagicMachineBlockEntity dropAndPlace(GameTestHelper helper, NativeMagicMachineBlockEntity tile, boolean repair) {
        var level = helper.getLevel();
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(level, tile.getBlockPos().getX(), tile.getBlockPos().getY(), tile.getBlockPos().getZ(),
                new ItemStack(tile.getBlockState().getBlock(), 2)));
        tile.setRemoved();
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, tile.getBlockPos(), tile.getBlockState(), tile, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1, "Drop duplicated a cold dynamic-output context");
        ItemStack savedItem = ItemStack.parse(level.registryAccess(), stateful.getFirst().save(level.registryAccess())).orElseThrow();
        helper.setBlock(ORIGINAL, Blocks.AIR);
        var restored = place(helper, repair, RESTORED);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, restored.getBlockPos(), savedItem), "Drop placement lost cold block state");
        restored.applyComponentsFromItemStack(savedItem);
        restored.setControlType(RedstoneControl.DISABLED);
        return restored;
    }

    private static void seed(NativeMagicMachineBlockEntity tile, ItemStack target) {
        tile.getLogicalSlot(0).setStack(target);
        tile.getLogicalSlot(1).setStack(new ItemStack(Items.DIAMOND));
        tile.getLogicalSlot(2).setStack(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("malum", "arcane_spirit")), 8));
    }

    private static ItemStack target(String value) {
        ItemStack target = new ItemStack(Items.DIAMOND_PICKAXE);
        target.setDamageValue(1000);
        CompoundTag collision = new CompoundTag();
        collision.putString("collision", value);
        target.set(DataComponents.CUSTOM_DATA, CustomData.of(collision));
        return target;
    }

    private static ItemStack nativeResult(GameTestHelper helper, boolean repair, ItemStack target) {
        var source = helper.getLevel().getRecipeManager().byKey(repair ? REPAIR : INFUSION).orElseThrow().value();
        return repair ? ((SpiritRepairRecipe) source).getResultItem(target.copyWithCount(1))
                : ((SpiritInfusionRecipe) source).getOutput(helper.getLevel(), target.copyWithCount(1));
    }

    private static void tick(NativeMagicMachineBlockEntity tile, int count) {
        for (int tick = 0; tick < count; tick++) {
            if (tile instanceof SpiritInfusionChamberBlockEntity infusion) infusion.onUpdateServer();
            else ((SpiritRepairChamberBlockEntity) tile).onUpdateServer();
        }
    }
    private static int duration(boolean repair) { return repair ? MalumRepairRecipe.DURATION : MalumInfusionTiming.cycleTicks(1); }
    private static void finish(GameTestHelper helper, NativeMagicMachineBlockEntity tile, boolean repair) {
        for (int tick = 0; tick < duration(repair) + 40 && tile.getNativeOutputSlot().isEmpty(); tick++) tick(tile, 1);
        helper.assertTrue(!tile.getNativeOutputSlot().isEmpty(), "Same-hash target did not finish within its bounded cycle");
    }
    private static String text(GameTestHelper helper, ItemStack stack) {
        return stack.isEmpty() ? "EMPTY" : ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), stack).getOrThrow().toString();
    }

    private static void install(GameTestHelper helper) {
        JsonObject infusion = base(false);
        infusion.addProperty("carryOverComponentData", true);
        infusion.add("input", ingredient("minecraft:diamond_pickaxe", 1));
        JsonArray extras = new JsonArray();
        extras.add(ingredient("minecraft:diamond", 1));
        infusion.add("extraInputs", extras);
        JsonObject output = new JsonObject();
        output.addProperty("id", "minecraft:netherite_pickaxe");
        output.addProperty("count", 1);
        infusion.add("result", output);
        JsonObject repair = base(true);
        repair.addProperty("durabilityPercentage", 0.5F);
        repair.add("repairMaterial", ingredient("minecraft:diamond", 1));
        JsonArray targets = new JsonArray();
        targets.add("minecraft:diamond_pickaxe");
        repair.add("validItems", targets);
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        helper.getLevel().getRecipeManager().replaceRecipes(List.of(
                new RecipeHolder<>(INFUSION, Recipe.CODEC.parse(ops, infusion).getOrThrow()),
                new RecipeHolder<>(REPAIR, Recipe.CODEC.parse(ops, repair).getOrThrow())));
        MalumRecipeCatalog.refresh(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
    }
    private static JsonObject base(boolean repair) {
        JsonObject json = new JsonObject();
        json.addProperty("type", repair ? "malum:spirit_repair" : "malum:spirit_infusion");
        JsonObject spirit = new JsonObject();
        spirit.addProperty("type", "malum:arcane");
        spirit.addProperty("count", 8);
        JsonArray spirits = new JsonArray();
        spirits.add(spirit);
        json.add("spirits", spirits);
        return json;
    }
    private static JsonObject ingredient(String id, int count) {
        JsonObject json = new JsonObject();
        json.addProperty("item", id);
        json.addProperty("count", count);
        return json;
    }
}
