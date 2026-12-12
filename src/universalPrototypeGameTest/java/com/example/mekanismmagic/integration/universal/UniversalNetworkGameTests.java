package com.example.mekanismmagic.integration.universal;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.block.crafting.PatternProviderBlock;
import appeng.block.crafting.PushDirection;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
import com.sammy.malum.common.item.augment.AcceleratingInlayItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UniversalNetworkGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final BlockPos PROVIDER = new BlockPos(1, 2, 1);
    private static final BlockPos ENERGY = new BlockPos(2, 2, 1);
    private static final BlockPos MACHINE_CABLE = new BlockPos(2, 1, 1);
    private static final BlockPos DRIVE = new BlockPos(2, 2, 2);
    private static final BlockPos CPU = new BlockPos(1, 2, 2);

    private UniversalNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 2400)
    public static void goetyStewReturnsAllThreeComponentBearingServingsToRealCpu(GameTestHelper helper) {
        var recipe = recipe(helper, "goety:cauldron/suspicious_stew");
        var network = Network.place(helper, UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get(), true);
        var machine = (UniversalMagicMachineBlockEntity) network.machine();
        charge(machine, recipe.magic());
        var serving = new ItemStack(Items.SUSPICIOUS_STEW);
        serving.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, ((FlowerBlock) Blocks.DANDELION).getSuspiciousEffects());
        var inputs = List.of(items(Items.RED_MUSHROOM, 1), items(Items.BROWN_MUSHROOM, 1), items(Items.DANDELION, 1),
                items(Items.BOWL, 3), fluid(recipe.fluids().getFirst().stock()));
        network.craft(inputs, List.of(new GenericStack(AEItemKey.of(serving), 3)), 1, () -> {
            helper.assertTrue(!machine.fluids().hasInput() && machine.getResource(UniversalMagicResources.COMMON) == 0,
                    "The real Goety order did not pay its water and Common Magic");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 2400)
    public static void repeatedAstralWoodOrdersUseTheSameWorkingFluidInARealNetwork(GameTestHelper helper) {
        var recipe = recipe(helper, "astralsorcery:liquid_starlight/infused_wood");
        var network = Network.place(helper, UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get(), true);
        var machine = (UniversalMagicMachineBlockEntity) network.machine();
        charge(machine, 2 * recipe.magic());
        var working = recipe.fluids().getFirst().stock();
        helper.assertTrue(machine.fluids().port(true, false).fill(working, IFluidHandler.FluidAction.EXECUTE) == working.getAmount(),
                "Could not fill the native working fluid");
        network.craft(List.of(items(Items.OAK_LOG, 1)), List.of(new GenericStack(AEItemKey.of(recipe.result()), recipe.result().getCount())),
                2, () -> helper.assertTrue(FluidStack.matches(machine.fluids().stack(0), working)
                        && machine.getResource(UniversalMagicResources.COMMON) == 0,
                "Repeated AE orders consumed or exported the retained working fluid"));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 3600)
    public static void speedAugmentFocusingReturnsARealExactCpuOrder(GameTestHelper helper) {
        var level = helper.getLevel();
        var nativeRecipe = SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess()).stream()
                .filter(view -> view.source().time >= 10 && view.source().time < 1500 && !view.source().spirits.isEmpty())
                .filter(view -> Arrays.stream(view.source().input.getItems()).findFirst()
                        .flatMap(impetus -> SpiritFocusingRecipeBridge.find(level, impetus,
                                view.source().spirits.stream().map(spirit -> spirit.asItemStack()).toList()))
                        .filter(winner -> winner.id().equals(view.id())).isPresent())
                .findFirst().orElseThrow();
        var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                "malum_focusing/augmented/" + nativeRecipe.id().getNamespace() + "/" + nativeRecipe.id().getPath());
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var network = Network.place(helper, UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get(), false);
        var machine = (UniversalMagicMachineBlockEntity) network.machine();
        helper.assertTrue(machine.lockFromCatalog(id, recipe.branch()), "The native augmented focus was not lockable");
        var impetus = nativeRecipe.source().input.getItems()[0].copyWithCount(1);
        var speed = Arrays.stream(recipe.media().get(1).ingredient().getItems())
                .filter(item -> item.getItem() instanceof AcceleratingInlayItem).findFirst().orElseThrow();
        machine.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(impetus.copy());
        machine.getLogicalSlot(UniversalMediaRef.DEDICATED[1]).setStack(speed.copy());
        charge(machine, recipe.magic());
        var materials = nativeRecipe.source().spirits.stream()
                .map(spirit -> spirit.asItemStack())
                .map(item -> new GenericStack(AEItemKey.of(item), item.getCount())).toList();
        network.craft(materials, List.of(new GenericStack(AEItemKey.of(recipe.result()), recipe.result().getCount())),
                1, () -> helper.assertTrue(ItemStack.matches(machine.getLogicalSlot(UniversalMediaRef.DEDICATED[1]).getStack(), speed)
                        && !machine.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).isEmpty(),
                        "The real augmented job consumed a retained component"));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 2400)
    public static void declaredFluidCoProductReturnsToTheNetworkWithoutExportingWorkingStock(GameTestHelper helper) {
        var recipe = recipe(helper, "mekanism_magic:stage23_fluid");
        var network = Network.place(helper, UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get(), true);
        var machine = (UniversalMagicMachineBlockEntity) network.machine();
        var inputs = List.of(items(Items.BARRIER, 1), fluid(recipe.fluids().getFirst().stock()), fluid(recipe.fluids().getLast().stock()));
        charge(machine, recipe.magic());
        network.craft(inputs, List.of(items(Items.BEACON, 1), fluid(recipe.fluidResult())), 1,
                () -> helper.assertTrue(machine.fluids().stack(UniversalFluidInventory.OUTPUT).isEmpty()
                                && network.stored(AEFluidKey.of(Fluids.WATER)) == 0,
                        "A declared co-product stayed local or unspent working fluid left the input bank"));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1600)
    public static void resourceFluidsWaitForMeCapacityAndDrainExactlyOnce(GameTestHelper helper) {
        var network = Network.place(helper, UniversalProductionRegistries.RESOURCE_BLOCK.get(), false);
        var tile = (UniversalMagicResourceBlockEntity) network.machine();
        var water = UniversalMagicResources.WATER;
        var lava = UniversalMagicResources.LAVA;
        var starlight = UniversalMagicResources.STARLIGHT;
        var common = UniversalMagicResources.COMMON;
        var waterKey = AEFluidKey.of(Fluids.WATER);
        var lavaKey = AEFluidKey.of(Fluids.LAVA);
        var starKey = AEFluidKey.of(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(starlight));
        var modes = UniversalMagicResourceBlockEntity.availableProduction();
        var route = modes.stream().filter(row -> row.exchange() != null && row.exchange().input().equals(common)
                && row.exchange().output().equals(starlight)).findFirst().orElseThrow();
        int outputSwitch = MachineAeResourceHooks.buttonIdForOutput(MachineAeResourceHooks.OUTPUT_FLUIDS);
        helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile, outputSwitch), "Could not disable fluid export");
        helper.assertTrue(tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_SELECT_BUTTON + modes.indexOf(route)),
                "Common Magic to starlight exchange is missing");
        tile.restoreGeneratedLightwellFluid(water, 2);
        tile.restoreGeneratedLightwellFluid(lava, 35);
        charge(tile, route.exchange().inputAmount());
        int expected = route.exchange().outputAmount();
        helper.startSequence().thenWaitUntil(() -> {
            network.ready();
            helper.assertTrue(tile.getLegacyStarlightStored() == expected, "Waiting for converted starlight");
        }).thenExecute(() -> {
            helper.assertTrue(network.stored(waterKey) == 0 && network.stored(lavaKey) == 0 && network.stored(starKey) == 0,
                    "An output-disabled resource machine exported fluid");
            helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile, outputSwitch), "Could not restore fluid export");
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(tile.getResource(water) == 2 && tile.getResource(lava) == 35
                            && tile.getLegacyStarlightStored() == expected,
                    "A blocked ME drive lost a fluid balance");
            network.addFluidCell();
        }).thenWaitUntil(() -> helper.assertTrue(network.stored(waterKey) == 2 && network.stored(lavaKey) == 35
                        && network.stored(starKey) == expected && tile.getLegacyStarlightStored() == 0
                        && tile.getResource(water) == 0 && tile.getResource(lava) == 0,
                "Waiting for both legacy fluids and converted starlight to reach ME"))
                .thenIdle(20).thenExecute(() -> helper.assertTrue(network.stored(waterKey) == 2
                                && network.stored(lavaKey) == 35 && network.stored(starKey) == expected,
                        "A previously accounted output was exported again")).thenSucceed();
    }

    private static UniversalProcessRecipe recipe(GameTestHelper helper, String id) {
        return UniversalProcessRecipe.find(helper.getLevel(), ResourceLocation.parse(id)).orElseThrow();
    }

    private static GenericStack items(net.minecraft.world.item.Item item, int count) {
        return new GenericStack(AEItemKey.of(item), count);
    }

    private static GenericStack fluid(FluidStack stack) {
        return new GenericStack(AEFluidKey.of(stack), stack.getAmount());
    }

    private static void charge(NativeMagicMachineBlockEntity machine, int magic) {
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        if (magic > 0) ((UniversalMagicResourceHost) machine).insertResource(UniversalMagicResources.COMMON, magic, false);
    }

    private record Network(GameTestHelper helper, NativeMagicMachineBlockEntity machine,
                           PatternProviderBlockEntity provider, DriveBlockEntity drive) {
        static Network place(GameTestHelper helper, Block block, boolean fluidCell) {
            helper.setBlock(MACHINE, block);
            helper.setBlock(PROVIDER, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState()
                    .setValue(PatternProviderBlock.PUSH_DIRECTION, PushDirection.DOWN));
            helper.setBlock(ENERGY, AEBlocks.CREATIVE_ENERGY_CELL.block());
            helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
            helper.setBlock(CPU, AEBlocks.CRAFTING_STORAGE_4K.block());
            var level = helper.getLevel();
            var player = FakePlayerFactory.getMinecraft(level);
            helper.assertTrue(PartHelper.setPart(level, helper.absolutePos(MACHINE_CABLE), null, player,
                    AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT)) != null, "Could not install the machine's own ME cable");
            var network = new Network(helper, helper.getBlockEntity(MACHINE), helper.getBlockEntity(PROVIDER), helper.getBlockEntity(DRIVE));
            helper.assertTrue(network.drive.getInternalInventory().insertItem(0, AEItems.ITEM_CELL_16K.stack(), false).isEmpty(),
                    "The actual ME drive rejected its item cell");
            if (fluidCell) network.addFluidCell();
            return network;
        }

        void addFluidCell() {
            helper.assertTrue(drive.getInternalInventory().insertItem(1, AEItems.FLUID_CELL_1K.stack(), false).isEmpty(),
                    "The actual ME drive rejected its fluid cell");
        }

        void ready() {
            var grid = provider.getLogic().getGrid();
            var host = helper.getLevel().getCapability(AECapabilities.IN_WORLD_GRID_NODE_HOST, machine.getBlockPos(), (Void) null);
            var node = host == null ? null : host.getGridNode(Direction.EAST);
            helper.assertTrue(provider.getMainNode().isActive() && drive.isPowered() && grid != null
                            && node != null && node.isActive() && node.getGrid() == grid,
                    "Waiting for the provider, drive and the machine's own node to join one powered grid");
        }

        long stored(AEKey key) {
            return provider.getLogic().getGrid().getStorageService().getInventory().getAvailableStacks().get(key);
        }

        void craft(List<GenericStack> inputs, List<GenericStack> outputs, int batches, Runnable verify) {
            var details = provider.getLogic();
            details.getPatternInv().setItemDirect(0, PatternDetailsHelper.encodeProcessingPattern(inputs, outputs));
            details.updatePatterns();
            var wanted = outputs.getFirst();
            var source = IActionSource.ofMachine(() -> provider.getMainNode().getNode());
            var calculation = new AtomicReference<Future<ICraftingPlan>>();
            var cpu = new AtomicReference<CraftingCPUCluster>();
            helper.startSequence().thenWaitUntil(() -> {
                ready();
                var service = details.getGrid().getCraftingService();
                helper.assertTrue(service.isCraftable(wanted.what()) && !service.getCpus().isEmpty(),
                        "Waiting for the published sample and real crafting CPU");
            }).thenExecute(() -> inputs.forEach(input -> {
                long count = input.amount() * batches;
                helper.assertTrue(details.getGrid().getStorageService().getInventory().insert(input.what(), count,
                        Actionable.MODULATE, source) == count, "Physical storage refused " + input.what());
            })).thenWaitUntil(() -> {
                var inventory = details.getGrid().getStorageService().getCachedInventory();
                for (var input : inputs) {
                    helper.assertTrue(inventory.get(input.what()) >= input.amount() * batches, "Waiting for input cache " + input.what());
                }
            }).thenExecute(() -> calculation.set(details.getGrid().getCraftingService().beginCraftingCalculation(
                    helper.getLevel(), () -> source, wanted.what(), wanted.amount() * batches, CalculationStrategy.REPORT_MISSING_ITEMS)))
                    .thenWaitUntil(() -> helper.assertTrue(calculation.get().isDone(), "Waiting for the real AE crafting plan"))
                    .thenExecute(() -> {
                        ICraftingPlan plan;
                        try {
                            plan = calculation.get().get();
                        } catch (Exception failure) {
                            helper.fail("AE crafting calculation failed: " + failure);
                            return;
                        }
                        helper.assertTrue(!plan.simulation() && plan.missingItems().isEmpty(), "AE could not fund an actual order");
                        var service = details.getGrid().getCraftingService();
                        var target = service.getCpus().stream().filter(CraftingCPUCluster.class::isInstance)
                                .map(CraftingCPUCluster.class::cast).filter(candidate -> !candidate.isBusy()
                                        && candidate.getAvailableStorage() >= plan.bytes()).findFirst().orElseThrow();
                        cpu.set(target);
                        var submitted = service.submitJob(plan, null, target, false, source);
                        helper.assertTrue(submitted.successful(), "Real AE CPU rejected the plan: " + submitted.errorCode());
                    }).thenWaitUntil(() -> {
                        helper.assertTrue(!cpu.get().isBusy() && cpu.get().getJobStatus() == null,
                                "Waiting for the CPU to receive the universal machine's order");
                        for (var output : outputs) {
                            long expected = output.amount() * batches;
                            helper.assertTrue(stored(output.what()) == expected,
                                    "Expected " + expected + " in ME for " + output.what() + ", got " + stored(output.what()));
                        }
                        helper.assertTrue(machine.mekanismMagicPatternInputs().stream().allMatch(slot -> slot.isEmpty())
                                        && machine.mekanismMagicPatternOutputs().stream().allMatch(slot -> slot.isEmpty()),
                                "Completed AE order left a paid item in the machine");
                        verify.run();
                    }).thenSucceed();
        }
    }
}
