package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.arsnouveau.ArsApparatusRecipeViews;
import com.example.mekanismmagic.integration.malum.MalumRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MohistCoreGameTests {
    private static final BlockPos CONTROLLER = new BlockPos(9, 2, 3);
    private static final Direction FRONT = Direction.NORTH;

    private MohistCoreGameTests() { }

    private static MohistCoreBlockEntity buildNetwork(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(CONTROLLER);
        helper.setBlock(CONTROLLER, MohistContent.CORE_BLOCK.get().defaultBlockState());
        var core = (MohistCoreBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(core != null && MohistStructure.missing(level, pos, FRONT) > 0, "Empty structure formed");
        for (var cell : MohistStructure.cells()) {
            level.setBlockAndUpdate(MohistStructure.worldPos(pos, FRONT, cell), Blocks.AIR.defaultBlockState());
        }
        var builder = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CreativeBuilder"));
        builder.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        builder.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        var menu = new MohistMenu(15, builder.getInventory(), core, MohistMenu.STRUCTURE);
        helper.assertTrue(menu.clickMenuButton(builder, MohistMenu.BUILD)
                && menu.buildStatus == MohistStructureBuilder.Status.BUILT
                && menu.buildAmount == MohistStructure.cells().size()
                && MohistStructure.missing(level, pos, FRONT) == 0, "Creative assembly did not build the whole structure without inventory");
        var cablePos = CONTROLLER.north();
        var drivePos = CONTROLLER.north(2);
        var fakePlayer = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        helper.assertTrue(appeng.api.parts.PartHelper.setPart(level, helper.absolutePos(cablePos), null, fakePlayer,
                appeng.core.definitions.AEParts.GLASS_CABLE.item(appeng.api.util.AEColor.TRANSPARENT)) != null, "ME cable could not be laid");
        helper.setBlock(drivePos, AEBlocks.DRIVE.block());
        helper.setBlock(drivePos.above(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(drivePos.east(), AEBlocks.CRAFTING_STORAGE_4K.block());
        var drive = (DriveBlockEntity) level.getBlockEntity(helper.absolutePos(drivePos));
        helper.assertTrue(drive.getInternalInventory().insertItem(0, AEItems.ITEM_CELL_16K.stack(), false).isEmpty(), "Drive rejected item disk");
        helper.assertTrue(drive.getInternalInventory().insertItem(1, AEItems.FLUID_CELL_1K.stack(), false).isEmpty(), "Drive rejected fluid disk");
        var magicDisk = new net.minecraft.world.item.ItemStack(
                com.example.mekanismmagic.integration.ae2.storage.MagicStorageCells.CELLS.get(1).get());
        helper.assertTrue(drive.getInternalInventory().insertItem(2, magicDisk, false).isEmpty(), "Drive rejected its actual magic disk");
        return core;
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_core", timeoutTicks = 800)
    public static void mohistsNetworkRejectsWrongPatternsAndReturnsRealGoetyOrder(GameTestHelper helper) {
        var core = buildNetwork(helper);
        var level = helper.getLevel();
        var pos = core.getBlockPos();
        var altarFixture = UniversalProcessRecipe.find(level, ResourceLocation.parse("mekanism_magic:stage23_medium_a")).orElseThrow();
        var paidMaterial = new net.minecraft.world.item.ItemStack(Items.STRUCTURE_VOID);
        var withoutAltar = altarFixture.simulateCraft(level, List.of(paidMaterial), List.of()).orElseThrow();
        helper.assertTrue(withoutAltar.items().size() == 1 && withoutAltar.items().getFirst().is(Items.GOLD_INGOT)
                        && altarFixture.simulateCraft(level, List.of(paidMaterial.copyWithCount(2)), List.of()).isEmpty(),
                "Simulation did not ignore retained media or accepted a wrong material count");
        var id = ResourceLocation.parse("goety:cauldron/mushroom_stew");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var water = recipe.fluids().getFirst().stock();
        var red = AEItemKey.of(Items.RED_MUSHROOM);
        var brown = AEItemKey.of(Items.BROWN_MUSHROOM);
        var bowl = AEItemKey.of(Items.BOWL);
        var stew = AEItemKey.of(Items.MUSHROOM_STEW);
        var fluid = AEFluidKey.of(water);
        var inputs = List.of(new GenericStack(red, 1), new GenericStack(brown, 1), new GenericStack(bowl, 3),
                new GenericStack(fluid, water.getAmount()));
        var optionalVault = MohistStructure.worldPos(pos, FRONT, MohistStructure.vaultSockets().get(2));
        level.setBlockAndUpdate(optionalVault, MohistContent.VAULT_BLOCK.get().defaultBlockState());
        core.vault(2).setItem(89, PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(new GenericStack(stew, 3))));
        core.patterns.setItem(1, PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(new GenericStack(stew, 4))));
        var encoded = PatternDetailsHelper.decodePattern(core.vault(2).getItem(89), level);
        helper.assertTrue(encoded != null && !MohistCrafting.resolve(level, encoded).isEmpty(), "Native Goety recipe did not project");
        requestFromCpu(helper, core, inputs, stew, 3).thenExecuteAfter(8, () -> {
                    helper.assertTrue(core.storage().getAvailableStacks().get(stew) == 3 && !core.hasPending(),
                            "Core duplicated or failed to settle the order");
                    core.resources.enabled = true;
                    core.resources.interval = 3;
                    core.resources.rate = 3;
                    core.resources.limit = 0;
                }).thenWaitUntil(() -> {
                    var common = MagicResourceKeys.key(UniversalMagicResources.COMMON);
                    helper.assertTrue(core.storage().getAvailableStacks().get(common) == MohistResources.LIMITS[0],
                            "The ME-powered generator has not filled the physical magic disk to its stock limit");
                }).thenExecuteAfter(12, () -> {
                    var common = MagicResourceKeys.key(UniversalMagicResources.COMMON);
                    helper.assertTrue(core.storage().getAvailableStacks().get(common) == MohistResources.LIMITS[0],
                            "The generator exceeded its ME stock limit");
                    var component = MohistStructure.cells().stream().filter(cell -> cell.part() == MohistStructure.Part.ARC).findFirst().orElseThrow();
                    level.setBlockAndUpdate(MohistStructure.worldPos(pos, FRONT, component), Blocks.AIR.defaultBlockState());
                }).thenWaitUntil(() -> helper.assertTrue(core.missing() == 1 && core.publishedCount() == 0,
                        "Damaged structure still published orders")).thenSucceed();
    }

    private static GameTestSequence requestFromCpu(GameTestHelper helper, MohistCoreBlockEntity core,
            List<GenericStack> inputs, AEItemKey product, long count) {
        var level = helper.getLevel();
        var pending = new AtomicReference<Future<ICraftingPlan>>();
        return helper.startSequence().thenWaitUntil(() -> {
            var storage = core.storage();
            helper.assertTrue(storage != null && core.getMainNode().getGrid().getCraftingService().isCraftable(product), "Waiting for online node and pattern: ready=" + core.getMainNode().isReady()
                    + ", connected=" + (storage != null) + ", missing=" + core.missing() + ", patterns=" + core.publishedCount());
            helper.assertTrue(core.publishedCount() == 1, "A pattern with an incorrect product was advertised");
        }).thenExecute(() -> {
            var source = IActionSource.ofMachine(core);
            for (var input : inputs) {
                helper.assertTrue(core.storage().insert(input.what(), input.amount(), Actionable.MODULATE, source)
                        == input.amount(), "Cannot fund real AE order");
            }
        }).thenExecuteAfter(6, () -> {
            var source = IActionSource.ofMachine(core);
            pending.set(core.getMainNode().getGrid().getCraftingService().beginCraftingCalculation(level, () -> source,
                    product, count, CalculationStrategy.REPORT_MISSING_ITEMS));
        }).thenWaitUntil(() -> helper.assertTrue(pending.get().isDone(), "Waiting for AE plan"))
                .thenExecute(() -> {
                    try {
                        var plan = pending.get().get();
                        var service = core.getMainNode().getGrid().getCraftingService();
                        helper.assertTrue(!plan.simulation() && plan.missingItems().isEmpty(), "Invalid order plan");
                        var cpu = service.getCpus().stream().filter(c -> !c.isBusy()).findFirst().orElseThrow();
                        var submitted = service.submitJob(plan, null, cpu, false, IActionSource.ofMachine(core));
                        helper.assertTrue(submitted.successful(), "Real CPU refused job " + submitted.errorCode());
                    } catch (Exception failure) {
                        throw new IllegalStateException("Failed to submit actual AE job", failure);
                    }
                }).thenWaitUntil(() -> {
                    var stock = core.storage().getAvailableStacks();
                    helper.assertTrue(stock.get(product) == count, "Waiting for the exact requested product");
                    helper.assertTrue(inputs.stream().allMatch(input -> stock.get(input.what()) == 0),
                            "AE CPU did not debit the exact item/fluid amounts");
                });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_repair", timeoutTicks = 500)
    public static void mohistCpuRepairsOnlyTheExactNamedMalumTool(GameTestHelper helper) {
        if (!ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var recipe = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess()).repairRecipes()
                .stream().filter(row -> row.id().equals(ResourceLocation.parse("malum:spirit_repair/iron_restoration")))
                .findFirst().orElseThrow();
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Repair order"));
        tool.setDamageValue(80);
        var result = recipe.result(tool).orElseThrow();
        var inputs = new ArrayList<GenericStack>();
        inputs.add(GenericStack.fromItemStack(recipe.material().examples().getFirst()));
        inputs.add(GenericStack.fromItemStack(tool));
        for (var spirit : recipe.spirits()) inputs.add(GenericStack.fromItemStack(spirit.examples().getFirst()));
        verifyDynamicOrder(helper, inputs, result);
        var core = buildNetwork(helper);
        var wrong = result.copy();
        wrong.remove(DataComponents.CUSTOM_NAME);
        core.patterns.setItem(0, PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(GenericStack.fromItemStack(result))));
        core.patterns.setItem(1, PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(GenericStack.fromItemStack(wrong))));
        var key = AEItemKey.of(result);
        requestFromCpu(helper, core, inputs, key, 1).thenExecuteAfter(10, () -> {
            var stock = core.storage().getAvailableStacks();
            helper.assertTrue(stock.get(key) == 1 && stock.get(AEItemKey.of(wrong)) == 0 && !core.hasPending(),
                    "An exact repair was lost, stripped of components or delivered twice");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mohistResolvesExactGoetyAndArsComponents(GameTestHelper helper) {
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Soul repair"));
        tool.setDamageValue(2);
        var repaired = tool.copy();
        repaired.setDamageValue(0);
        verifyDynamicOrder(helper, List.of(GenericStack.fromItemStack(tool)), repaired);

        var level = helper.getLevel();
        var recipe = ArsApparatusRecipeViews.recipes(level).stream()
                .filter(row -> row.id().equals(ResourceLocation.parse("ars_nouveau:enchanters_sword")))
                .findFirst().orElseThrow().recipe();
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Apparatus order"));
        var parts = new ArrayList<ItemStack>();
        parts.add(sword);
        ArsApparatusRecipeViews.pedestalIngredients(recipe).forEach(part -> parts.add(part.getItems()[0].copyWithCount(1)));
        var result = ArsApparatusRecipeViews.assembleExact(level, recipe, parts).orElseThrow();
        verifyDynamicOrder(helper, parts.stream().map(GenericStack::fromItemStack).toList(), result);
        helper.succeed();
    }

    private static void verifyDynamicOrder(GameTestHelper helper, List<GenericStack> inputs, ItemStack result) {
        var level = helper.getLevel();
        var expected = List.of(GenericStack.fromItemStack(result));
        var correct = PatternDetailsHelper.encodeProcessingPattern(inputs, expected);
        var wrong = result.copy();
        wrong.remove(DataComponents.CUSTOM_NAME);
        var incorrect = PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(GenericStack.fromItemStack(wrong)));
        var surplus = new ArrayList<>(inputs);
        surplus.add(new GenericStack(AEItemKey.of(Items.BARRIER), 1));
        var extra = PatternDetailsHelper.encodeProcessingPattern(surplus, expected);
        helper.assertTrue(!MohistCrafting.resolve(level, PatternDetailsHelper.decodePattern(correct, level)).isEmpty(),
                "The core rejected the exact component-bearing output " + result);
        helper.assertTrue(MohistCrafting.resolve(level, PatternDetailsHelper.decodePattern(incorrect, level)).isEmpty()
                        && MohistCrafting.resolve(level, PatternDetailsHelper.decodePattern(extra, level)).isEmpty(),
                "A changed result or an unused input passed dynamic pattern validation");
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 240)
    public static void mohistResolvesOrdinaryAePatternForWideNativeRecipes(GameTestHelper helper) {
        verifyWidePattern(helper, "ars_nouveau:thread_spellpower", 9);
        if (com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            verifyWidePattern(helper, "malum:spirit_infusion/waveform_runewood_totem_base", 11);
        }
        helper.succeed();
    }

    private static void verifyWidePattern(GameTestHelper helper, String id, int minimumInputs) {
        var level = helper.getLevel();
        var recipe = UniversalProcessRecipe.find(level, ResourceLocation.parse(id)).orElseThrow();
        var supplied = recipe.items().stream().map(need -> new GenericStack(AEItemKey.of(need.ingredient().getItems()[0]),
                need.count())).toList();
        var result = recipe.result();
        helper.assertTrue(supplied.size() >= minimumInputs, "The recipe did not exercise the expected AE pattern width: " + id);
        var encoded = PatternDetailsHelper.encodeProcessingPattern(supplied, List.of(new GenericStack(AEItemKey.of(result), result.getCount())));
        var details = PatternDetailsHelper.decodePattern(encoded, level);
        helper.assertTrue(details != null && !MohistCrafting.resolve(level, details).isEmpty(),
                "Mohist refused a valid wide native AE processing pattern: " + id);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_build", timeoutTicks = 240)
    public static void mohistAssemblyOnlyPaysForSuccessfulMissingBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(CONTROLLER);
        var front = Direction.EAST;
        helper.setBlock(CONTROLLER, MohistContent.CORE_BLOCK.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, front));
        var core = (MohistCoreBlockEntity) level.getBlockEntity(origin);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "MohistBuilder"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(origin.getX() + .5, origin.getY(), origin.getZ() + .5);
        var plan = MohistStructure.cells();
        var arc = plan.stream().filter(cell -> cell.part() == MohistStructure.Part.ARC).findFirst().orElseThrow();
        var base = plan.stream().filter(cell -> cell.part() == MohistStructure.Part.BASE).findFirst().orElseThrow();
        var arcPos = MohistStructure.worldPos(origin, front, arc);
        var basePos = MohistStructure.worldPos(origin, front, base);
        for (var cell : plan) {
            var block = cell == arc || cell == base ? Blocks.AIR : MohistStructure.blockFor(cell.part());
            level.setBlockAndUpdate(MohistStructure.worldPos(origin, front, cell), block.defaultBlockState());
        }
        var arcItem = MohistStructure.blockFor(arc.part()).asItem();
        var baseItem = MohistStructure.blockFor(base.part()).asItem();
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(arcItem, 2));
        var menu = new MohistMenu(16, inventory, core, MohistMenu.OVERVIEW);
        helper.assertTrue(!menu.clickMenuButton(player, MohistMenu.BUILD), "Building through another page was accepted");
        menu.clickMenuButton(player, MohistMenu.STRUCTURE);
        helper.assertTrue(menu.clickMenuButton(player, MohistMenu.BUILD)
                && menu.buildStatus == MohistStructureBuilder.Status.MISSING && menu.buildAmount == 1
                && level.isEmptyBlock(basePos) && level.isEmptyBlock(arcPos) && inventory.getItem(0).getCount() == 2,
                "An underfunded plan changed the world or charged the player");

        inventory.setItem(1, new ItemStack(baseItem, 3));
        level.setBlockAndUpdate(arcPos, Blocks.STONE.defaultBlockState());
        menu.clickMenuButton(player, MohistMenu.BUILD);
        helper.assertTrue(menu.buildStatus == MohistStructureBuilder.Status.OBSTRUCTED
                && level.getBlockState(arcPos).is(Blocks.STONE) && level.isEmptyBlock(basePos),
                "A blocked plan replaced a world block or partly assembled");
        level.setBlockAndUpdate(arcPos, Blocks.AIR.defaultBlockState());

        java.util.function.Consumer<BlockEvent.EntityMultiPlaceEvent> deny = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityMultiPlaceEvent.class, deny);
        try {
            menu.clickMenuButton(player, MohistMenu.BUILD);
            helper.assertTrue(menu.buildStatus == MohistStructureBuilder.Status.PROTECTED
                    && level.isEmptyBlock(basePos) && level.isEmptyBlock(arcPos)
                    && inventory.getItem(0).getCount() == 2 && inventory.getItem(1).getCount() == 3,
                    "A denied plan left blocks behind or charged the player");
        } finally {
            NeoForge.EVENT_BUS.unregister(deny);
        }

        menu.clickMenuButton(player, MohistMenu.BUILD);
        helper.assertTrue(menu.buildStatus == MohistStructureBuilder.Status.BUILT && menu.buildAmount == 2
                && MohistStructure.missing(level, origin, front) == 0
                && inventory.getItem(0).getCount() == 1 && inventory.getItem(1).getCount() == 2,
                "Survival assembly did not place and charge exactly the missing blocks");
        menu.clickMenuButton(player, MohistMenu.BUILD);
        helper.assertTrue(menu.buildStatus == MohistStructureBuilder.Status.COMPLETE
                && inventory.getItem(0).getCount() == 1 && inventory.getItem(1).getCount() == 2,
                "Repeating assembly charged for existing structure");
        helper.startSequence().thenWaitUntil(() -> {
            var state = level.getBlockState(origin);
            helper.assertTrue(state.getValue(MohistCoreBlock.FORMED) && !state.getValue(MohistCoreBlock.ACTIVE),
                    "A complete, disconnected structure did not show its finished appearance");
            helper.assertTrue(level.getBlockState(arcPos).getValue(MohistBearingBlock.FITTED),
                    "The old frame blocks remained visible through the baked assembly");
        }).thenExecute(() -> level.setBlockAndUpdate(basePos, Blocks.AIR.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(!level.getBlockState(origin).getValue(MohistCoreBlock.FORMED)
                                && !level.getBlockState(arcPos).getValue(MohistBearingBlock.FITTED),
                        "Breaking the structure did not restore the exposed construction blocks")).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_saturation", timeoutTicks = 700)
    public static void fullVaultsKeepAcceptedOrdersAcrossAnOfflineRestart(GameTestHelper helper) {
        var level = helper.getLevel();
        var core = buildNetwork(helper);
        var origin = core.getBlockPos();
        var sockets = MohistStructure.vaultSockets();
        var cable = helper.absolutePos(CONTROLLER.north());
        var gold = AEItemKey.of(Items.GOLD_INGOT);
        var filler = AEItemKey.of(Items.COBBLESTONE);
        for (int bank = 0; bank < sockets.size(); bank++) {
            var pos = MohistStructure.worldPos(origin, FRONT, sockets.get(bank));
            level.setBlockAndUpdate(pos, MohistContent.VAULT_BLOCK.get().defaultBlockState());
            for (int slot = 0; slot < MohistCoreBlockEntity.PATTERN_SLOTS; slot++) {
                var stock = new ItemStack(Items.STRUCTURE_VOID);
                stock.set(DataComponents.CUSTOM_NAME, Component.literal("Batch " + bank + "/" + slot));
                var encoded = PatternDetailsHelper.encodeProcessingPattern(List.of(GenericStack.fromItemStack(stock)),
                        List.of(new GenericStack(gold, 1)));
                core.vault(bank).setItem(slot, encoded);
            }
        }
        core.vault(3).setItem(88, core.vault(0).getItem(0).copy());
        core.vault(3).setItem(89, PatternDetailsHelper.encodeProcessingPattern(
                List.of(new GenericStack(AEItemKey.of(Items.STRUCTURE_VOID), 1)), List.of(new GenericStack(gold, 2))));
        var restored = new AtomicReference<MohistCoreBlockEntity>();
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(core.online() && core.patternCapacity() == 360 && core.occupiedPatterns(-1) == 360
                            && core.publishedCount() == 358 && core.validPatterns(3) == 89,
                    "The full core did not distinguish 358 unique patterns, one duplicate and one invalid pattern");
        }).thenExecute(() -> {
            var storage = core.storage();
            var source = IActionSource.ofMachine(core);
            long inserted = storage.insert(filler, 1_000_000, Actionable.MODULATE, source);
            helper.assertTrue(inserted > 0 && storage.insert(gold, 1, Actionable.SIMULATE, source) == 0,
                    "The real item cell did not reach capacity");
            var installed = core.vault(2).getItem(1).copy();
            var original = PatternDetailsHelper.decodePattern(installed, level);
            var offered = new KeyCounter();
            offered.add(original.getInputs()[0].getPossibleInputs()[0].what(), 1);
            var cell = MohistStructure.cells().stream().filter(c -> c.part() == MohistStructure.Part.BASE).findFirst().orElseThrow();
            var support = MohistStructure.worldPos(origin, FRONT, cell);
            var intact = level.getBlockState(support);
            level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
            helper.assertFalse(core.pushPattern(original, new KeyCounter[]{offered}) || core.hasPending(),
                    "The geometry cache admitted a job after a same-tick structure break");
            level.setBlockAndUpdate(support, intact);
            core.vault(2).setItem(1, ItemStack.EMPTY);
            helper.assertFalse(core.pushPattern(original, new KeyCounter[]{offered}) || core.hasPending(),
                    "A removed pattern retained its cached route");
            core.vault(2).setItem(1, installed);
            UniversalProcessRecipe.invalidate(level.getRecipeManager());
            var wrong = new KeyCounter();
            wrong.add(AEItemKey.of(Items.STRUCTURE_VOID), 1);
            helper.assertFalse(core.pushPattern(original, new KeyCounter[]{wrong}) || core.hasPending(),
                    "Cached pattern ignored a different component after catalog invalidation");
            helper.assertTrue(core.publishedCount() == 358, "Reload did not rebuild the accepted patterns");
            var patterns = core.getAvailablePatterns();
            int accepted = 0;
            long begin = System.nanoTime();
            for (int order = 0; order < 65; order++) {
                var pattern = patterns.get(order);
                var input = pattern.getInputs()[0].getPossibleInputs()[0];
                var supplied = new KeyCounter();
                supplied.add(input.what(), 1);
                if (core.pushPattern(pattern, new KeyCounter[]{supplied})) accepted++;
            }
            long elapsed = System.nanoTime() - begin;
            MekanismMagic.LOGGER.info("Full Mohist provider: {} accepted of 65 calls, {} ns elapsed", accepted, elapsed);
            helper.assertTrue(accepted == 64 && core.isBusy() && core.hasPending(), "Wrong one-tick admission limit");
        }).thenExecuteAfter(4, () -> {
            helper.assertTrue(core.hasPending() && core.storage().getAvailableStacks().get(gold) == 0,
                    "A blocked delivery was lost or credited prematurely");
            level.setBlockAndUpdate(cable, Blocks.AIR.defaultBlockState());
        }).thenWaitUntil(() -> helper.assertTrue(!core.online() && core.isBusy(), "The disconnected provider still accepts orders"))
                .thenExecute(() -> {
                    var saved = core.saveWithoutMetadata(level.registryAccess());
                    level.setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(origin, MohistContent.CORE_BLOCK.get().defaultBlockState());
                    var replacement = (MohistCoreBlockEntity) level.getBlockEntity(origin);
                    replacement.loadWithComponents(saved, level.registryAccess());
                    restored.set(replacement);
                }).thenWaitUntil(() -> {
                    var replacement = restored.get();
                    helper.assertTrue(replacement.occupiedPatterns(-1) == 360 && replacement.publishedCount() == 358
                                    && replacement.hasPending() && !replacement.online(), "Reload lost the queue or a vault");
                }).thenExecute(() -> {
                    var fourth = MohistStructure.worldPos(origin, FRONT, sockets.getLast());
                    level.setBlockAndUpdate(fourth, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(fourth, MohistContent.VAULT_BLOCK.get().defaultBlockState());
                    var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
                    helper.assertTrue(appeng.api.parts.PartHelper.setPart(level, cable, null, player,
                            appeng.core.definitions.AEParts.GLASS_CABLE.item(appeng.api.util.AEColor.TRANSPARENT)) != null,
                            "Failed to reconnect after replacing the fourth vault");
                }).thenWaitUntil(() -> {
                    var replacement = restored.get();
                    helper.assertTrue(replacement.online() && replacement.publishedCount() == 270
                                    && replacement.occupiedPatterns(-1) == 270 && replacement.hasPending(),
                            "Changing vaults lost paid orders or republished removed patterns");
                }).thenExecute(() -> {
                    var replacement = restored.get();
                    helper.assertTrue(replacement.storage().extract(filler, 1_000_000, Actionable.MODULATE,
                            IActionSource.ofMachine(replacement)) > 0, "Could not clear the full cell");
                }).thenWaitUntil(() -> {
                    var replacement = restored.get();
                    helper.assertTrue(!replacement.hasPending() && replacement.storage().getAvailableStacks().get(gold) == 64,
                            "Paid products did not reach storage exactly once");
                }).thenExecuteAfter(10, () -> helper.assertTrue(restored.get().storage().getAvailableStacks().get(gold) == 64,
                        "The queue replayed after reconnection")).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "mohist_vaults")
    public static void mohistFourVaultsKeepSeparateSaveSlots(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(CONTROLLER);
        var facing = Direction.WEST;
        helper.setBlock(CONTROLLER, MohistContent.CORE_BLOCK.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, facing));
        var core = (MohistCoreBlockEntity) level.getBlockEntity(origin);
        var sockets = MohistStructure.vaultSockets();
        helper.assertTrue(sockets.size() == 4 && MohistCoreBlockEntity.PATTERN_SLOTS == 90, "Unexpected pattern vault capacity");
        for (int bank = 0; bank < sockets.size(); bank++) {
            var position = MohistStructure.worldPos(origin, facing, sockets.get(bank));
            level.setBlockAndUpdate(position, MohistContent.VAULT_BLOCK.get().defaultBlockState());
            var link = MohistStructure.vaultLink(level, position);
            helper.assertTrue(link != null && link.core() == core && link.bank() == bank,
                    "The rotated vault linked to the wrong bank");
        }
        core.refreshVaults();
        helper.assertTrue(core.patternCapacity() == 360, "Combined storage did not include the four vaults");
        var oldPattern = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.GOLD_INGOT), 1)));
        var newPattern = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.EMERALD), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.DIAMOND), 1)));
        core.patterns.setItem(26, oldPattern);
        core.vault(3).setItem(89, newPattern);
        var tag = core.saveWithoutMetadata(level.registryAccess());
        core.loadWithComponents(tag, level.registryAccess());
        helper.assertTrue(ItemStack.matches(core.patterns.getItem(26), oldPattern)
                        && ItemStack.matches(core.vault(3).getItem(89), newPattern) && core.vault(0).getItem(89).isEmpty(),
                "Primary or expansion patterns were lost, renumbered or mixed on reload");
        var removed = MohistStructure.worldPos(origin, facing, sockets.getLast());
        level.setBlockAndUpdate(removed, Blocks.AIR.defaultBlockState());
        helper.assertTrue(core.patternCapacity() == 270 && core.vault(3).isEmpty() && ItemStack.matches(core.patterns.getItem(26), oldPattern)
                        && level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(removed).inflate(1))
                                .stream().anyMatch(entity -> ItemStack.matches(entity.getItem(), newPattern)),
                "Removing one vault did not eject only its own pattern contents");
        helper.succeed();
    }

}
