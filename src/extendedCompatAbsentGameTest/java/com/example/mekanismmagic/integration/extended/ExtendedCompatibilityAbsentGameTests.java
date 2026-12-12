package com.example.mekanismmagic.integration.extended;

import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExtendedCompatibilityAbsentGameTests {
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void missingTargetsNeverRegisterTheirMachines(GameTestHelper helper) {
        for (String mod : new String[]{"malum", "goety", "astralsorcery"}) {
            helper.assertTrue(!ModList.get().isLoaded(mod), "Absent matrix unexpectedly loaded " + mod);
        }
        for (String id : new String[]{"spirit_infusion_chamber", "cursed_infusion_chamber", "starlight_condenser",
                "soul_absorption_chamber", "starlight_infusion_chamber", "runic_inscriber",
                "spirit_repair_chamber", "soul_mending_chamber", "dual_fluid_reactor", "grim_infusion_chamber",
                "spirit_focusing_crucible", "starlight_immersion_vat", "witch_brewing_vat",
                "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix", "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler", "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester"}) {
            var key = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id);
            helper.assertTrue(BuiltInRegistries.BLOCK.getOptional(key).isEmpty(), "Unexpected block " + key);
            helper.assertTrue(BuiltInRegistries.ITEM.getOptional(key).isEmpty(), "Unexpected item " + key);
        }
        for (String id : new String[]{"unchained_totem_assembly", "dark_ritual_structure_module"}) {
            var key = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id);
            helper.assertTrue(BuiltInRegistries.ITEM.getOptional(key).isEmpty(), "Unexpected optional auxiliary item " + key);
        }
        helper.succeed();
    }
}
