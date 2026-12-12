package com.example.mekanismmagic.item;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure catalog/source-contract checks; no Minecraft bootstrap, registry writes or client is needed. */
public final class MagicCreativeTabOrderSelfTest {
    // Exact pre-reordering display membership, with its five dynamically generated disk sizes expanded.
    // This is deliberately independent of the new catalog so omissions and added placeholders cannot pass.
    private static final List<String> LEGACY_PATHS = List.of("""
            universal_magic_machine
            universal_magic_assembly
            basic_universal_conversion_factory
            advanced_universal_conversion_factory
            elite_universal_conversion_factory
            ultimate_universal_conversion_factory
            absolute_universal_conversion_factory
            supreme_universal_conversion_factory
            cosmic_universal_conversion_factory
            infinite_universal_conversion_factory
            basic_universal_assembly_factory
            advanced_universal_assembly_factory
            elite_universal_assembly_factory
            ultimate_universal_assembly_factory
            absolute_universal_assembly_factory
            supreme_universal_assembly_factory
            cosmic_universal_assembly_factory
            infinite_universal_assembly_factory
            universal_magic_ritual
            universal_magic_matrix
            universal_magic_resource
            universal_magic_collector
            environment_upgrade
            spirit_infusion_chamber
            runic_inscriber
            spirit_repair_chamber
            cursed_infusion_chamber
            grim_infusion_chamber
            soul_absorption_chamber
            soul_mending_chamber
            starlight_condenser
            starlight_infusion_chamber
            dual_fluid_reactor
            spirit_focusing_crucible
            starlight_immersion_vat
            witch_brewing_vat
            soulbinding_furnace
            unchained_transmuter
            unchained_totem_assembly
            miniature_weeping_well
            spirit_rite_engine
            spirit_collector
            necrotic_fabricator
            pulverization_actuator
            dark_ritual_matrix
            dark_ritual_structure_module
            illumination_altar_assembler
            resonance_altar_assembler
            luminance_altar_assembler
            radiance_altar_assembler
            focal_transmuter
            focal_combiner
            lumen_generator
            lumen_alchemy_furnace
            lumen_crystallization_chamber
            celestial_crystal_cultivator
            dynamism_gem_cultivator
            item_attunement_station
            starmetal_chiseling_workbench
            tree_beacon_harvester
            source_generator
            source_converter
            catalyst_identifier_assembler
            basic_imbuement_factory
            advanced_imbuement_factory
            elite_imbuement_factory
            ultimate_imbuement_factory
            absolute_imbuement_factory
            supreme_imbuement_factory
            cosmic_imbuement_factory
            infinite_imbuement_factory
            imbuement_processor
            enchanting_apparatus_processor
            drygmy_simulator
            magic_source_pipe
            advanced_magic_source_pipe
            elite_magic_source_pipe
            ultimate_magic_source_pipe
            absolute_magic_source_pipe
            supreme_magic_source_pipe
            cosmic_magic_source_pipe
            infinite_magic_source_pipe
            source_link_tool
            creative_source_upgrade
            magic_resource_marker
            aura_field_interface
            fe_aura_converter
            aura_fuel_generator
            nature_altar_processor
            basic_nature_altar_factory
            advanced_nature_altar_factory
            elite_nature_altar_factory
            ultimate_nature_altar_factory
            absolute_nature_altar_factory
            supreme_nature_altar_factory
            cosmic_nature_altar_factory
            infinite_nature_altar_factory
            offering_processor
            tree_ritual_processor
            animal_spawner_processor
            clibano_processor
            hephaestus_forge_processor
            essence_condenser
            spirit_processor
            dimension_miner
            basic_spirit_factory
            advanced_spirit_factory
            elite_spirit_factory
            ultimate_spirit_factory
            absolute_spirit_factory
            supreme_spirit_factory
            cosmic_spirit_factory
            infinite_spirit_factory
            ritual_engine
            mini_ritual_assembler
            mini_ritual
            ultimate_mini_ritual
            ritual_spawn_egg
            magic_storage_cell_1k
            magic_storage_cell_4k
            magic_storage_cell_16k
            magic_storage_cell_64k
            magic_storage_cell_256k
            """.strip().split("\\s+"));
    private static final List<String> TIERS = List.of("basic", "advanced", "elite", "ultimate",
            "absolute", "supreme", "cosmic", "infinite");

    private MagicCreativeTabOrderSelfTest() { }

    public static void main(String[] args) throws IOException {
        preservesExactExistingMembership();
        moduleGroupsAreContiguousAndInTheRequestedOrder();
        relatedDevicesAndFactoryTiersStayTogether();
        visibilityPreservesTheExistingSingleExplicitGate();
        retiredMachinesHaveNoCraftingOutputs();
        immutablePresentationData();
        tabConsumesTheCatalogAndStillSkipsAir();
        System.out.println("MagicCreativeTabOrderSelfTest: 123 original entries, the ritual substrate and Mohist Core, 9 contiguous groups, 3 eight-tier factory chains and optional visibility passed");
    }

    private static void preservesExactExistingMembership() {
        var actual = MagicCreativeTabOrder.allPaths();
        require(LEGACY_PATHS.size() == 123 && new HashSet<>(LEGACY_PATHS).size() == 123,
                "Legacy display-membership fixture is malformed");
        var expected = new HashSet<>(LEGACY_PATHS);
        expected.addAll(List.of("mohist_core", "mohist_pattern_vault", "mohist_base", "mohist_axis", "mohist_arc"));
        expected.add("ritual_substrate");
        require(actual.size() == expected.size() && new HashSet<>(actual).size() == actual.size(),
                "Creative tab lost entries or introduced duplicates/placeholders");
        require(new HashSet<>(actual).equals(expected),
                "Creative tab missed an original path or the ritual substrate");
        require(actual.stream().allMatch(path -> path.matches("[a-z][a-z0-9_]*")),
                "Catalog contains non-registry decoration or an invalid path");
    }

    private static void moduleGroupsAreContiguousAndInTheRequestedOrder() {
        var groups = MagicCreativeTabOrder.groups();
        require(groups.stream().map(MagicCreativeTabOrder.Section::mod).toList().equals(List.of(
                "common", "ae2", "occultism", "ars_nouveau", "naturesaura", "forbidden_arcanus",
                "malum", "goety", "astralsorcery")), "Wrong compatibility-module group order");
        require(groups.stream().map(group -> group.paths().size()).toList().equals(List.of(
                34, 11, 15, 14, 15, 3, 10, 9, 18)), "A module lost a displayed device or auxiliary item");
        int cursor = 0;
        Set<String> seen = new HashSet<>();
        for (var group : groups) {
            require(MagicCreativeTabOrder.allPaths().subList(cursor, cursor + group.paths().size()).equals(group.paths()),
                    "Module group was interrupted by another module: " + group.mod());
            for (String path : group.paths()) require(seen.add(path), "Path appears in multiple module groups: " + path);
            cursor += group.paths().size();
        }
        require(cursor == MagicCreativeTabOrder.allPaths().size(), "Flattening omitted or appended entries");
        require(group("forbidden_arcanus").equals(List.of("clibano_processor", "hephaestus_forge_processor", "essence_condenser")),
                "Forbidden machines were split from their resource producer");
        require(group("astralsorcery").equals(List.of(
                "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler",
                "focal_transmuter", "focal_combiner", "starlight_condenser", "starlight_infusion_chamber",
                "dual_fluid_reactor", "starlight_immersion_vat", "lumen_generator", "lumen_alchemy_furnace",
                "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator",
                "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester")),
                "Astral altar tiers, paired devices or functional subgroups are out of order");
    }

    private static void relatedDevicesAndFactoryTiersStayTogether() {
        assertFactoryChain("occultism", "spirit_processor", "spirit_factory");
        assertFactoryChain("ars_nouveau", "imbuement_processor", "imbuement_factory");
        assertFactoryChain("naturesaura", "nature_altar_processor", "nature_altar_factory");
        var pipes = TIERS.stream().map(tier -> tier.equals("basic") ? "magic_source_pipe" : tier + "_magic_source_pipe").toList();
        adjacent(group("common"), "ritual_substrate", "environment_upgrade");
        var originalCommon = group("common").stream().filter(path -> !path.equals("ritual_substrate")).toList();
        require(originalCommon.subList(0, 23).equals(LEGACY_PATHS.subList(0, 23)), "Universal entries must retain their existing prelude order");
        require(originalCommon.subList(23, 31).equals(pipes), "Magic pipe tiers must be contiguous and ascending");
        require(group("ae2").equals(List.of("mohist_core", "mohist_pattern_vault", "mohist_base", "mohist_axis", "mohist_arc",
                "magic_storage_cell_1k", "magic_storage_cell_4k", "magic_storage_cell_16k",
                "magic_storage_cell_64k", "magic_storage_cell_256k", "magic_resource_marker")),
                "Magic disks must be contiguous and ordered by capacity");
        adjacent(group("malum"), "unchained_transmuter", "unchained_totem_assembly");
        adjacent(group("goety"), "dark_ritual_matrix", "dark_ritual_structure_module");
        adjacent(group("goety"), "cursed_infusion_chamber", "grim_infusion_chamber");
        require(group("occultism").subList(9, 15).equals(List.of("dimension_miner", "ritual_engine",
                "mini_ritual_assembler", "mini_ritual", "ultimate_mini_ritual", "ritual_spawn_egg")),
                "Occultism mining/ritual family was separated from its related items");
    }

    private static void visibilityPreservesTheExistingSingleExplicitGate() {
        var enabled = MagicCreativeTabOrder.visiblePaths(true);
        var disabled = MagicCreativeTabOrder.visiblePaths(false);
        var retired = MagicCreativeTabOrder.allPaths().stream().filter(MagicCreativeTabOrder::isRetiredMachine).toList();
        require(retired.contains("universal_magic_matrix") && retired.size() == 79 + 1,
                "Keep the 79 legacy integrations and the original matrix out of new creative inventories");
        require(enabled.contains("mohist_core"), "Retiring the prototype must not hide the new AE2 core");
        require(enabled.equals(MagicCreativeTabOrder.allPaths().stream()
                .filter(path -> !MagicCreativeTabOrder.isRetiredMachine(path)).toList()),
                "The filtered creative tab changed the relative order of current entries");
        require(disabled.equals(enabled.stream().filter(path -> !path.equals("mini_ritual")).toList())
                        && disabled.size() == enabled.size() - 1 && !disabled.contains("mini_ritual"),
                "Occultism's explicit mini_ritual visibility rule changed");
        require(disabled.contains("ultimate_mini_ritual") && disabled.contains("ritual_spawn_egg"),
                "Reordering silently expanded the original mod gate to other registered items");
    }

    private static void immutablePresentationData() {
        expectImmutable(() -> MagicCreativeTabOrder.groups().clear());
        expectImmutable(() -> MagicCreativeTabOrder.groups().getFirst().paths().clear());
        expectImmutable(() -> MagicCreativeTabOrder.allPaths().clear());
        expectImmutable(() -> MagicCreativeTabOrder.visiblePaths(false).clear());
    }

    private static void retiredMachinesHaveNoCraftingOutputs() throws IOException {
        Path recipes = Path.of("build/resources/main/data/mekanism_magic/recipe");
        try (var files = Files.walk(recipes)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                var result = JsonParser.parseString(Files.readString(file)).getAsJsonObject().get("result");
                if (result == null) continue;
                var id = result.isJsonObject() ? result.getAsJsonObject().get("id") : result;
                if (id == null || !id.isJsonPrimitive()) continue;
                String output = id.getAsString();
                String prefix = "mekanism_magic:";
                require(!output.startsWith(prefix) || !MagicCreativeTabOrder.isRetiredMachine(output.substring(prefix.length())),
                        "Recipe " + file + " still crafts retired machine " + output);
            }
        }
    }

    private static void tabConsumesTheCatalogAndStillSkipsAir() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/example/mekanismmagic/MekanismMagic.java"))
                .replaceAll("\\s+", "");
        int start = source.indexOf(".displayItems(");
        int end = source.indexOf("}).build());", start);
        require(start >= 0 && end > start, "Cannot find the actual creative-tab display callback");
        String tab = source.substring(start, end);
        require(tab.contains("MagicCreativeTabOrder.visiblePaths(ModCompatibility.occultismLoaded())"),
                "Actual creative tab does not consume the tested optional catalog");
        require(tab.indexOf("acceptOptional(output,id);") >= 0
                        && tab.indexOf("acceptOptional(", tab.indexOf("acceptOptional(") + 1) < 0,
                "Creative tab appends a second untested display list");
        require(source.contains("if(item!=net.minecraft.world.item.Items.AIR){output.accept(item);}"),
                "Missing optional registrations no longer skip AIR");
        require(source.contains(".icon(MekanismMagic::creativeIcon)"), "Tab icon selection changed");
    }

    private static void assertFactoryChain(String mod, String machine, String factorySuffix) {
        var paths = group(mod);
        int start = paths.indexOf(machine);
        require(start >= 0 && paths.subList(start + 1, start + 9)
                .equals(TIERS.stream().map(tier -> tier + "_" + factorySuffix).toList()),
                "Eight-tier factory chain must directly follow its single machine: " + machine);
    }
    private static List<String> group(String mod) {
        return MagicCreativeTabOrder.groups().stream().filter(section -> section.mod().equals(mod)).findFirst().orElseThrow().paths();
    }
    private static void adjacent(List<String> paths, String first, String second) {
        require(paths.indexOf(first) >= 0 && paths.indexOf(second) == paths.indexOf(first) + 1,
                "Related device/item are separated: " + first + " / " + second);
    }
    private static void expectImmutable(Runnable mutation) {
        try { mutation.run(); throw new AssertionError("Mutable creative-tab presentation list"); }
        catch (UnsupportedOperationException expected) { }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
