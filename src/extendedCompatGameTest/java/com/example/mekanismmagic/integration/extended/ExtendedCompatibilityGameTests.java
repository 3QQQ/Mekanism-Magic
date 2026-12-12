package com.example.mekanismmagic.integration.extended;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExtendedCompatibilityGameTests {
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void targetsCoexistAsIndependentNativeSingleBlocks(GameTestHelper helper) {
        for (String mod : new String[]{"malum", "goety", "astralsorcery"}) {
            helper.assertTrue(ModCompatibility.verifiedIntegrationEnabled(mod), "Inactive integration module " + mod);
        }
        int index = 0;
        for (String id : new String[]{"spirit_infusion_chamber", "cursed_infusion_chamber", "starlight_condenser",
                "soul_absorption_chamber", "starlight_infusion_chamber", "runic_inscriber",
                "spirit_repair_chamber", "soul_mending_chamber", "dual_fluid_reactor", "grim_infusion_chamber",
                "spirit_focusing_crucible", "starlight_immersion_vat", "witch_brewing_vat",
                "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix", "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler", "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester"}) {
            var key = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id);
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow();
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(key).isEmpty(),
                    "Retired machine can still be crafted: " + id);
            var relative = new BlockPos(1 + index % 3 * 2, 2 + index / 9 * 3, 1 + (index / 3) % 3 * 2);
            index++;
            helper.setBlock(relative, block);
            helper.assertTrue(helper.getBlockEntity(relative) instanceof NativeMagicMachineBlockEntity,
                    "Machine is not independently usable as a native block: " + id);
            var drops = net.minecraft.world.level.block.Block.getDrops(
                    helper.getBlockState(relative), helper.getLevel(), helper.absolutePos(relative), helper.getBlockEntity(relative));
            helper.assertTrue(drops.stream().filter(stack -> stack.is(block.asItem())).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum() == 1,
                    "Actual loaded loot table must return exactly one machine: " + id);
        }
        helper.succeed();
    }
}
