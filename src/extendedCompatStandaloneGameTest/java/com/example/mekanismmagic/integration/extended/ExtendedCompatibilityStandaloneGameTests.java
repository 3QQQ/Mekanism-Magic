package com.example.mekanismmagic.integration.extended;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRepair;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExtendedCompatibilityStandaloneGameTests {
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void repairLocksFollowEachInstalledModIndependently(GameTestHelper helper) {
        var level = helper.getLevel();
        var repairs = UniversalRecipeCatalog.read(level).stream()
                .filter(row -> UniversalRepair.find(level, row.profile(), row.id()).isPresent()).toList();
        var soulMending = ResourceLocation.parse("mekanism_magic:soul_mending_equipment");
        helper.assertTrue(repairs.stream().anyMatch(row -> row.id().equals(soulMending)) == ModCompatibility.goetyIntegrationEnabled(),
                "Goety repair depends on another optional integration");
        helper.assertTrue(repairs.stream().anyMatch(row -> row.id().getNamespace().equals("malum")) == ModCompatibility.malumIntegrationEnabled(),
                "Malum repair depends on another optional integration");
        helper.assertTrue(repairs.stream().allMatch(row -> UniversalRecipeCatalog.canLock(level, row)),
                "An installed repair was missing its lock contract");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeRitualMaterialsAreAvailableWithIndependentCompatibility(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        boolean goety = ModCompatibility.goetyIntegrationEnabled();
        boolean occultism = ModCompatibility.occultismLoaded();
        var environment = ResourceLocation.parse("mekanism_magic:environment_upgrade");
        var substrate = ResourceLocation.parse("mekanism_magic:ritual_substrate");
        helper.assertTrue(manager.byKey(substrate).isPresent() && manager.byKey(environment).isPresent(),
                "The environment upgrade or its substrate has an optional mod dependency");
        for (String machine : new String[]{"universal_magic_machine", "universal_magic_assembly",
                "basic_universal_conversion_factory", "basic_universal_assembly_factory",
                "universal_magic_ritual", "universal_magic_resource"}) {
            var blockId = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, machine);
            var recipeId = machine.equals("universal_magic_ritual") ? blockId.withSuffix("_workstation") : blockId;
            helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(blockId) && manager.byKey(recipeId).isPresent(),
                    "Missing independent workstation or construction recipe: " + machine);
        }
        if (goety) {
            helper.assertTrue(MekanismMagic.RITUAL_SPAWN_EGG.isBound(),
                    "Goety's ritual imprint registry depended on Occultism");
            var recipes = com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog.read(helper.getLevel());
            helper.assertTrue(recipes.stream().anyMatch(row -> row.output().is(MekanismMagic.RITUAL_SPAWN_EGG.get())),
                    "The Goety ritual catalog could not build its fixed imprints");
        }
        for (String type : new String[]{"chicken", "villager", "cat"}) {
            boolean allowed = type.equals("cat") ? goety : goety || occultism;
            helper.assertTrue(manager.byKey(ResourceLocation.parse("mekanism_magic:sacrifice_egg/" + type)).isPresent() == allowed,
                    "Cross-mod requirement on a supported sacrifice egg: " + type);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void onlyTheInstalledModuleRegistersContent(GameTestHelper helper) {
        int installed = 0;
        for (String[] target : new String[][]{
                {"malum", "spirit_infusion_chamber", "runic_inscriber", "spirit_repair_chamber", "spirit_focusing_crucible", "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector"},
                {"goety", "cursed_infusion_chamber", "grim_infusion_chamber", "soul_absorption_chamber", "soul_mending_chamber", "witch_brewing_vat", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix"},
                {"astralsorcery", "starlight_condenser", "starlight_infusion_chamber", "dual_fluid_reactor", "starlight_immersion_vat", "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler", "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester"}}) {
            boolean loaded = ModList.get().isLoaded(target[0]);
            if (loaded) installed++;
            helper.assertTrue(ModCompatibility.verifiedIntegrationEnabled(target[0]) == loaded,
                    "Incorrect independent gate for " + target[0]);
            for (int i = 1; i < target.length; i++) {
                var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, target[i]);
                helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(id) == loaded, "Incorrect block presence " + id);
                helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isEmpty(),
                        "Retired machine can still be crafted: " + id);
                if (loaded) {
                    var block = BuiltInRegistries.BLOCK.get(id);
                    var pos = new net.minecraft.core.BlockPos(1 + (i - 1) % 3 * 2, 2 + (i - 1) / 9 * 3, 1 + ((i - 1) / 3) % 3 * 2);
                    helper.setBlock(pos, block);
                    var drops = net.minecraft.world.level.block.Block.getDrops(helper.getBlockState(pos),
                            helper.getLevel(), helper.absolutePos(pos), helper.getBlockEntity(pos));
                    helper.assertTrue(drops.stream().filter(stack -> stack.is(block.asItem()))
                                    .mapToInt(net.minecraft.world.item.ItemStack::getCount).sum() == 1,
                            "Missing actual conditional machine loot: " + id);
                }
            }
        }
        int expected = Integer.getInteger("mekanism_magic.expected_extended_mod_count", 1);
        helper.assertTrue(installed == expected, "Matrix expected " + expected + " targets, found " + installed);
        helper.succeed();
    }
}
