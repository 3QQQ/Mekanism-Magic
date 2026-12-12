package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import hellfirepvp.astralsorcery.common.recipe.infusion.InfusionRecipe;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StarlightInfusionChamberGameTests {
    private static final BlockPos FIRST = new BlockPos(2, 2, 2);
    private static final BlockPos SECOND = new BlockPos(4, 2, 2);
    private static final ResourceLocation FIXTURE = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_infusion");
    private StarlightInfusionChamberGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allThreeNativeRecipesUseExactChaliceCostWithoutStructure(GameTestHelper helper) {
        var entries = AstralInfusionRecipeCatalog.scan(helper.getLevel().getRecipeManager());
        helper.assertTrue(entries.size() == 3, "Pinned Astral .51 must expose three infusion recipes");
        for (var entry : entries) {
            var tile = place(helper, FIRST);
            helper.setBlock(FIRST.above(), Blocks.STONE);
            tile.getNativeInputSlot().setStack(entry.recipe().getItemInput().getItems()[0].copyWithCount(1));
            tile.getInputTank().setStack(new FluidStack(entry.recipe().getFluidInput(), 2000));
            int nativeCost = entry.recipe().getChaliceInputFluidStack().getAmount();
            for (int i = 0; i < entry.recipe().getDuration(); i++) tile.onUpdateServer();
            helper.assertTrue(ItemStack.isSameItemSameComponents(tile.getNativeOutputSlot().getStack(), entry.recipe().getOutput())
                            && tile.getNativeOutputSlot().getCount() == entry.recipe().getOutput().getCount()
                            && tile.getNativeInputSlot().isEmpty() && tile.getWorkingMaterial().isEmpty()
                            && tile.getInputTank().getFluidAmount() == 2000 - nativeCost,
                    "Compact infusion differs from native duration/output/chalice cost: " + entry.id());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void cancellableCompactEventPrecedesEveryReservationAndDebit(GameTestHelper helper) {
        var tile = nativeGem(helper, FIRST);
        long energy = tile.getNativeEnergyContainer().getEnergy();
        AtomicInteger starts = new AtomicInteger();
        AtomicInteger completed = new AtomicInteger();
        Consumer<StarlightInfusionEvent.Start> cancel = event -> {
            if (event.machine() == tile) { starts.incrementAndGet(); event.setCanceled(true); }
        };
        Consumer<StarlightInfusionEvent.Complete> finish = event -> {
            if (event.machine() == tile) completed.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(cancel);
        try {
            tile.onUpdateServer();
            helper.assertTrue(starts.get() == 1 && tile.getNativeInputSlot().getCount() == 1
                            && tile.getWorkingMaterial().isEmpty() && tile.getInputTank().getFluidAmount() == 2000
                            && tile.getNativeEnergyContainer().getEnergy() == energy && tile.getProgress() == 0,
                    "Cancellation consumed, locked or advanced an unapproved operation");
        } finally { NeoForge.EVENT_BUS.unregister(cancel); }
        NeoForge.EVENT_BUS.addListener(finish);
        try {
            for (int i = 0; i < 250; i++) tile.onUpdateServer();
            helper.assertTrue(completed.get() == 1 && tile.getNativeOutputSlot().getCount() == 1
                            && tile.getInputTank().getFluidAmount() == 1310,
                    "Completion event, material or fluid commitment happened more than once");
        } finally { NeoForge.EVENT_BUS.unregister(finish); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void internalPoolRespectsPermissionAndMultipleSourceConsumption(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            for (boolean multiple : new boolean[]{false, true}) {
                manager.replaceRecipes(List.of(fixture(false, multiple, 1F, 1, Items.EMERALD)));
                AstralInfusionRecipeCatalog.refresh(manager);
                var tile = place(helper, FIRST);
                tile.getNativeInputSlot().setStack(new ItemStack(Items.DIAMOND));
                tile.getInputTank().setStack(new FluidStack(Fluids.WATER, 11999));
                tile.onUpdateServer();
                helper.assertTrue(tile.getWorkingMaterial().isEmpty() && tile.getNativeOutputSlot().isEmpty(),
                        "A non-chalice recipe bypassed the twelve-source internal working volume");
                tile.getInputTank().setStack(new FluidStack(Fluids.WATER, 16000));
                tile.onUpdateServer();
                helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.EMERALD)
                                && tile.getInputTank().getFluidAmount() == (multiple ? 4000 : 15000),
                        "Single-source and multiple-source completion charged the same number of liquid sources");
            }
        } finally {
            manager.replaceRecipes(original);
            AstralInfusionRecipeCatalog.refresh(manager);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void sameIdRecipeEditInvalidatesOnlyTheUncommittedPlan(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            manager.replaceRecipes(List.of(fixture(true, false, 0.03F, 200, Items.EMERALD)));
            AstralInfusionRecipeCatalog.refresh(manager);
            var tile = place(helper, FIRST);
            tile.getNativeInputSlot().setStack(new ItemStack(Items.DIAMOND));
            tile.getInputTank().setStack(new FluidStack(Fluids.WATER, 2000));
            for (int i = 0; i < 40; i++) tile.onUpdateServer();
            manager.replaceRecipes(List.of(fixture(true, false, 0.01F, 200, Items.GOLD_INGOT)));
            AstralInfusionRecipeCatalog.refresh(manager);
            tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 0 && tile.getWorkingMaterial().getCount() == 1
                            && tile.getNativeOutputSlot().isEmpty() && tile.getInputTank().getFluidAmount() == 2000,
                    "Same-ID recipe replacement mixed old progress/cost/output or destroyed the real reserved item");
            for (int i = 0; i < 200; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.GOLD_INGOT)
                            && tile.getNativeOutputSlot().getCount() == 1 && tile.getInputTank().getFluidAmount() == 1920,
                    "Replacement recipe did not use the new cost and output exactly once");
        } finally {
            manager.replaceRecipes(original);
            AstralInfusionRecipeCatalog.refresh(manager);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void outputBlockingAndRedstoneNeverStartAnUnpaidPlan(GameTestHelper helper) {
        var tile = nativeGem(helper, FIRST);
        var patternInputs = List.of(new com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack(
                tile.getNativeInputSlot().getStack(), 1));
        helper.assertTrue(!tile.mekanismMagicMatchesPattern(patternInputs, List.of())
                        && tile.mekanismMagicPlanExternalItemInputs(patternInputs, List.of()).isEmpty(),
                "Unverified external pattern methods must fail closed even when invoked directly");
        tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getNativeInputSlot().getCount() == 1 && tile.getWorkingMaterial().isEmpty()
                        && tile.getInputTank().getFluidAmount() == 2000 && tile.getNativeEnergyContainer().getEnergy() == energy,
                "A blocked result committed input or resources");
        tile.getNativeOutputSlot().setStack(ItemStack.EMPTY);
        tile.setControlType(RedstoneControl.HIGH);
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getNativeInputSlot().getCount() == 1 && tile.getWorkingMaterial().isEmpty()
                        && tile.getNativeEnergyContainer().getEnergy() == energy,
                "Redstone pause prepared or charged a fresh plan");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void startObserverCannotReenterAndCommitTwoOperations(GameTestHelper helper) {
        var tile = nativeGem(helper, FIRST);
        long energy = tile.getNativeEnergyContainer().getEnergy();
        AtomicInteger starts = new AtomicInteger();
        AtomicInteger completions = new AtomicInteger();
        Consumer<StarlightInfusionEvent.Start> reenter = event -> {
            if (event.machine() == tile) {
                starts.incrementAndGet();
                TileEntityMekanism.tickServer(helper.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
            }
        };
        Consumer<StarlightInfusionEvent.Complete> complete = event -> {
            if (event.machine() == tile) completions.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(reenter);
        NeoForge.EVENT_BUS.addListener(complete);
        try {
            tile.onUpdateServer();
            helper.assertTrue(starts.get() == 1 && tile.getProgress() == 1
                            && tile.getNativeEnergyContainer().getEnergy() == energy - StarlightInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK
                            && tile.getWorkingMaterial().getCount() == 1 && tile.getNativeInputSlot().isEmpty(),
                    "A Start observer recursively prepared, reserved, or charged the same operation");
            for (int i = 0; i < 199; i++) tile.onUpdateServer();
            helper.assertTrue(starts.get() == 1 && completions.get() == 1 && tile.getNativeOutputSlot().getCount() == 1
                            && tile.getInputTank().getFluidAmount() == 1310,
                    "Reentry protection limited legitimate later updates or permitted duplicate completion");
        } finally {
            NeoForge.EVENT_BUS.unregister(reenter);
            NeoForge.EVENT_BUS.unregister(complete);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void startObserverRemovingOrReplacingHostCannotReserveOrDebit(GameTestHelper helper) {
        for (boolean replace : new boolean[]{false, true}) {
            var tile = nativeGem(helper, FIRST);
            long energy = tile.getNativeEnergyContainer().getEnergy();
            Consumer<StarlightInfusionEvent.Start> remove = event -> {
                if (event.machine() == tile) {
                    helper.getLevel().setBlockAndUpdate(tile.getBlockPos(), Blocks.AIR.defaultBlockState());
                    if (replace) helper.getLevel().setBlockAndUpdate(tile.getBlockPos(),
                            AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK.get().defaultBlockState());
                }
            };
            NeoForge.EVENT_BUS.addListener(remove);
            try { tile.onUpdateServer(); } finally { NeoForge.EVENT_BUS.unregister(remove); }
            helper.assertTrue(tile.isRemoved() && helper.getLevel().getBlockEntity(tile.getBlockPos()) != tile
                            && tile.getNativeEnergyContainer().getEnergy() == energy
                            && tile.getNativeInputSlot().getCount() == 1 && tile.getWorkingMaterial().isEmpty()
                            && tile.getInputTank().getFluidAmount() == 2000 && tile.getProgress() == 0,
                    "A detached host continued reserving or consuming after the Start callback");
            if (replace) {
                var fresh = (StarlightInfusionChamberBlockEntity) helper.getLevel().getBlockEntity(tile.getBlockPos());
                helper.assertTrue(fresh != null && fresh.getWorkingMaterial().isEmpty()
                                && fresh.getNativeInputSlot().isEmpty() && fresh.getInputTank().isEmpty(),
                        "An old invocation wrote operation state into its replacement host");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fractionalPoolFailureSurvivesBlockingAndTwoRealDropCycles(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            manager.replaceRecipes(List.of(fixture(false, true, 0.2F, 1, Items.EMERALD)));
            AstralInfusionRecipeCatalog.refresh(manager);
            var tile = place(helper, FIRST);
            tile.getNativeInputSlot().setStack(new ItemStack(Items.DIAMOND));
            tile.getInputTank().setStack(new FluidStack(Fluids.WATER, 16000));
            CompoundTag seedData = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            CompoundTag machineData = seedData.getCompound(StarlightInfusionChamberBlockEntity.STATE_TAG);
            machineData.putBoolean("random_initialized", true);
            machineData.putLong("random_state", 1L);
            seedData.put(StarlightInfusionChamberBlockEntity.STATE_TAG, machineData);
            tile.loadWithComponents(seedData, helper.getLevel().registryAccess());
            tile.onUpdateServer();
            // Fixed independent stream reference: seed 1 / p=.2 / 12 sources
            // produces zero hits first, then four hits on the next attempt.
            long firstRandom = 7681369315911520509L;
            long secondRandom = -3084005441886510599L;
            helper.assertTrue(state(helper, tile).getLong("random_state") == firstRandom
                            && !state(helper, tile).getBoolean("cost_selected")
                            && tile.getProgress() == 1 && tile.getWorkingMaterial().getCount() == 1
                            && tile.getInputTank().getFluidAmount() == 16000 && tile.getNativeOutputSlot().isEmpty(),
                    "The first failed probability attempt charged fluid or lost its continuation state");
            tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            long firstEnergy = tile.getNativeEnergyContainer().getEnergy();
            for (int i = 0; i < 20; i++) tile.onUpdateServer();
            helper.assertTrue(state(helper, tile).getLong("random_state") == firstRandom
                            && tile.getNativeEnergyContainer().getEnergy() == firstEnergy,
                    "Blocked output retried a failed pool decision or charged another attempt");
            var resumed = dropAndPlace(helper, tile, SECOND);
            helper.assertTrue(state(helper, resumed).getLong("random_state") == firstRandom
                            && resumed.getProgress() == 1 && resumed.getWorkingMaterial().getCount() == 1,
                    "Drop/place restarted the unfinished pool attempt");
            AtomicInteger completed = new AtomicInteger();
            AtomicInteger charged = new AtomicInteger();
            Consumer<StarlightInfusionEvent.Complete> block = event -> {
                if (event.machine() == resumed) {
                    completed.incrementAndGet();
                    charged.set(event.fluidConsumed());
                    resumed.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
                }
            };
            resumed.getNativeOutputSlot().setStack(ItemStack.EMPTY);
            NeoForge.EVENT_BUS.addListener(block);
            try { resumed.onUpdateServer(); } finally { NeoForge.EVENT_BUS.unregister(block); }
            helper.assertTrue(completed.get() == 1 && charged.get() == 4000
                            && state(helper, resumed).getLong("random_state") == secondRandom
                            && resumed.getInputTank().getFluidAmount() == 12000
                            && state(helper, resumed).contains("pending_output"),
                    "The resumed decision did not charge the four preselected liquid sources exactly once");
            var paid = dropAndPlace(helper, resumed, FIRST);
            long paidEnergy = paid.getNativeEnergyContainer().getEnergy();
            for (int i = 0; i < 20; i++) paid.onUpdateServer();
            helper.assertTrue(state(helper, paid).getLong("random_state") == secondRandom
                            && paid.getInputTank().getFluidAmount() == 12000
                            && paid.getNativeEnergyContainer().getEnergy() == paidEnergy,
                    "Restored blocked paid output rerolled or charged the pool again");
            paid.setControlType(RedstoneControl.HIGH);
            paid.getNativeOutputSlot().setStack(ItemStack.EMPTY);
            paid.onUpdateServer();
            paid.onUpdateServer();
            helper.assertTrue(paid.getNativeOutputSlot().getStack().is(Items.EMERALD)
                            && paid.getNativeOutputSlot().getCount() == 1
                            && !state(helper, paid).contains("pending_output")
                            && state(helper, paid).getLong("random_state") == secondRandom
                            && paid.getInputTank().getFluidAmount() == 12000
                            && paid.getNativeEnergyContainer().getEnergy() == paidEnergy,
                    "Paid probability result did not deliver once during redstone pause");
        } finally {
            manager.replaceRecipes(original);
            AstralInfusionRecipeCatalog.refresh(manager);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void dropPlacementResumesPlanAndDeliversCommittedOutputOnce(GameTestHelper helper) {
        var tile = nativeGem(helper, FIRST);
        for (int i = 0; i < 100; i++) tile.onUpdateServer();
        var restored = dropAndPlace(helper, tile, SECOND);
        helper.assertTrue(restored.getProgress() == 100 && restored.getWorkingMaterial().getCount() == 1
                        && restored.getInputTank().getFluidAmount() == 2000,
                "Drop/place lost reserved input, native duration or unspent fluid");
        Consumer<StarlightInfusionEvent.Complete> blockOutput = event -> {
            if (event.machine() == restored) restored.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
        };
        NeoForge.EVENT_BUS.addListener(blockOutput);
        try {
            for (int i = 0; i < 100; i++) restored.onUpdateServer();
        } finally { NeoForge.EVENT_BUS.unregister(blockOutput); }
        helper.assertTrue(restored.getWorkingMaterial().isEmpty() && restored.getInputTank().getFluidAmount() == 1310,
                "Resource commit did not finish before the completion observer blocked delivery");
        var pending = dropAndPlace(helper, restored, FIRST);
        long energy = pending.getNativeEnergyContainer().getEnergy();
        pending.setControlType(RedstoneControl.HIGH);
        pending.getNativeOutputSlot().setStack(ItemStack.EMPTY);
        for (int i = 0; i < 20; i++) pending.onUpdateServer();
        helper.assertTrue(pending.getNativeOutputSlot().getCount() == 1 && pending.getWorkingMaterial().isEmpty()
                        && pending.getNativeInputSlot().isEmpty() && pending.getInputTank().getFluidAmount() == 1310
                        && pending.getNativeEnergyContainer().getEnergy() == energy,
                "A blocked paid result was lost, rerolled or charged again after drop/place");
        helper.succeed();
    }

    private static RecipeHolder<InfusionRecipe> fixture(boolean chalice, boolean multiple, float chance,
                                                       int duration, Item output) {
        return new RecipeHolder<>(FIXTURE, new InfusionRecipe(Ingredient.of(Items.DIAMOND), Fluids.WATER,
                duration, new ItemStack(output), chance, multiple, chalice));
    }
    private static CompoundTag state(GameTestHelper helper, StarlightInfusionChamberBlockEntity tile) {
        return tile.saveWithoutMetadata(helper.getLevel().registryAccess())
                .getCompound(StarlightInfusionChamberBlockEntity.STATE_TAG);
    }
    private static StarlightInfusionChamberBlockEntity nativeGem(GameTestHelper helper, BlockPos position) {
        var entry = AstralInfusionRecipeCatalog.scan(helper.getLevel().getRecipeManager()).stream()
                .filter(value -> value.id().getPath().endsWith("resonating_gem")).findFirst().orElseThrow();
        var tile = place(helper, position);
        tile.getNativeInputSlot().setStack(entry.recipe().getItemInput().getItems()[0].copyWithCount(1));
        tile.getInputTank().setStack(new FluidStack(entry.recipe().getFluidInput(), 2000));
        return tile;
    }
    private static StarlightInfusionChamberBlockEntity place(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, Blocks.AIR);
        for (Direction side : Direction.values()) helper.setBlock(position.relative(side), Blocks.AIR);
        helper.setBlock(position, AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK.get());
        var tile = (StarlightInfusionChamberBlockEntity) helper.getBlockEntity(position);
        tile.getEjector().setOutputData(tile.getConfig());
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        return tile;
    }
    private static StarlightInfusionChamberBlockEntity dropAndPlace(GameTestHelper helper,
            StarlightInfusionChamberBlockEntity original, BlockPos target) {
        var absolute = original.getBlockPos();
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(helper.getLevel(), absolute.getX(), absolute.getY(), absolute.getZ(),
                new ItemStack(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK, 2)));
        original.setRemoved();
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(helper.getLevel(), absolute, original.getBlockState(), original,
                drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem)
                .filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1,
                "Exactly one physical infusion chamber may carry operation state");
        ItemStack item = ItemStack.parse(helper.getLevel().registryAccess(),
                stateful.getFirst().save(helper.getLevel().registryAccess())).orElseThrow();
        helper.getLevel().setBlockAndUpdate(absolute, Blocks.AIR.defaultBlockState());
        var restored = place(helper, target);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(helper.getLevel(), null, restored.getBlockPos(), item),
                "Placement lost infusion BLOCK_ENTITY_DATA");
        restored.applyComponentsFromItemStack(item);
        return restored;
    }
}
