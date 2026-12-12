package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.jade.MachineJadeData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UniversalJadeGameTests {
    private static final BlockPos TILE = new BlockPos(1, 2, 1);
    private static final ResourceLocation MAGIC = UniversalMagicResources.COMMON;

    private UniversalJadeGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void jadeShowsCommonMagicOnAllFiveUniversalMachines(GameTestHelper helper) {
        for (var block : List.of(UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get(),
                UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get(),
                UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_BLOCK.get(),
                UniversalProductionRegistries.RESOURCE_BLOCK.get(), UniversalProductionRegistries.COLLECTOR_BLOCK.get())) {
            helper.setBlock(TILE, block);
            var tile = helper.getBlockEntity(TILE);
            var host = (UniversalMagicResourceHost) tile;
            if (tile instanceof UniversalMagicResourceBlockEntity resource) {
                var modes = UniversalMagicResourceBlockEntity.availableProduction();
                var exchange = modes.stream().filter(mode -> mode.exchange() != null && MAGIC.equals(mode.exchange().input()))
                        .findFirst().orElseThrow();
                helper.assertTrue(resource.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_SELECT_BUTTON + modes.indexOf(exchange)),
                        "Cannot select a route taking Common Magic");
            }
            helper.assertTrue(host.insertResource(MAGIC, 345, false) == 345, "Cannot seed Common Magic for " + block);
            var snapshot = MachineJadeData.capture(tile);
            helper.assertTrue(snapshot.getInt("magic") == 345 && snapshot.getInt("magicCapacity") == host.getResourceCapacity(MAGIC),
                    "Missing readout for " + block);
            helper.assertTrue(snapshot.equals(MachineJadeData.capture(tile)) && host.getResource(MAGIC) == 345,
                    "Reading the tooltip changed the machine");
            if (tile instanceof UniversalMagicResourceBlockEntity resource) {
                resource.restoreGeneratedLightwellFluid(UniversalMagicResources.WATER, 111);
                resource.restoreGeneratedLightwellFluid(UniversalMagicResources.LAVA, 222);
                var tanks = MachineJadeData.capture(tile).getList("tanks", Tag.TAG_COMPOUND);
                helper.assertTrue(tanks.size() == 2 && tanks.getCompound(0).getString("fluid").equals("minecraft:water")
                                && tanks.getCompound(1).getString("fluid").equals("minecraft:lava")
                                && tanks.getCompound(1).getInt("amount") == 222,
                        "Resource machine omitted the typed Lightwell output tanks");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void jadeSeparatesFactoryLanesAndSharedFluidTanks(GameTestHelper helper) {
        helper.setBlock(TILE, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism_magic:infinite_universal_conversion_factory")));
        UniversalFactoryBlockEntity factory = helper.getBlockEntity(TILE);
        helper.assertTrue(factory.lockFromCatalog(ResourceLocation.parse("mekanism_magic:stage23_lock_a"),
                UniversalProcessRecipe.DEFAULT_BRANCH), "Couldn't lock the real factory fixture");
        factory.fluids().sync(0, new FluidStack(Fluids.WATER, 345));
        factory.fluids().sync(1, new FluidStack(Fluids.LAVA, 678));
        factory.fluids().restoreOutputFluid(new FluidStack(Fluids.WATER, 19));
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.sharedInputs().getFirst().setStack(new ItemStack(Items.CHAIN_COMMAND_BLOCK, 2));
        helper.startSequence().thenExecuteAfter(5, () -> {
            var snapshot = MachineJadeData.capture(factory);
            var lanes = snapshot.getList("laneStatus", Tag.TAG_COMPOUND);
            long progressed = java.util.stream.IntStream.range(0, lanes.size()).filter(index -> {
                var lane = lanes.getCompound(index);
                return lane.getString("status").equals("running") && lane.getInt("progress") > 0;
            }).count();
            helper.assertTrue(lanes.size() == 17 && snapshot.getInt("workingLanes") == 1 && progressed == 1,
                    "Jade omitted per-lane work state: " + lanes);
            var tanks = snapshot.getList("tanks", Tag.TAG_COMPOUND);
            helper.assertTrue(tanks.size() == 3 && tanks.getCompound(0).getInt("inputIndex") == 1
                            && tanks.getCompound(1).getString("fluid").equals("minecraft:lava")
                            && tanks.getCompound(2).getString("role").equals("output") && tanks.getCompound(2).getInt("amount") == 19,
                    "Jade confused the two parallel input tanks and the shared output tank");
        }).thenSucceed();
    }
}
