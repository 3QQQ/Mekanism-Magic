package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native API classes must stay optional even after adding a shared machine. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UniversalPrototypeAbsentGameTests {
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void sharedPrototypeClassesLoadWithoutTheSourceMods(GameTestHelper helper) throws ClassNotFoundException {
        helper.assertTrue(!ModCompatibility.arsNouveauLoaded() && !ModCompatibility.forbiddenArcanusLoaded()
                        && !ModCompatibility.occultismLoaded(),
                "The absence matrix accidentally loaded a native target mod");
        Class.forName(UniversalMagicMachineBlockEntity.class.getName(), true,
                UniversalPrototypeAbsentGameTests.class.getClassLoader());
        Class.forName(UniversalMagicMatrixBlockEntity.class.getName(), true,
                UniversalPrototypeAbsentGameTests.class.getClassLoader());
        for (String id : new String[]{"universal_magic_machine", "universal_magic_assembly",
                "universal_magic_ritual", "universal_magic_matrix", "universal_magic_collector"}) {
            var key = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id);
            helper.assertTrue(!BuiltInRegistries.BLOCK.containsKey(key) && !BuiltInRegistries.ITEM.containsKey(key),
                    "Prototype content registered without a supported native recipe family: " + id);
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(key).isEmpty(),
                    "Prototype crafting recipe loaded with its output unregistered: " + id);
        }
        helper.assertTrue(!ModCompatibility.goetyIntegrationEnabled()
                        && UniversalProcessRecipe.all(helper.getLevel()).stream()
                        .noneMatch(process -> process.id().getNamespace().equals("goety")),
                "The shared catalog tried to import Goety while it was absent");
        var resource = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_magic_resource");
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(resource)
                        && helper.getLevel().getRecipeManager().byKey(resource).isPresent(),
                "Common Magic production required an optional magic mod");
        helper.assertTrue(UniversalMagicResourceBlockEntity.availableProduction().stream()
                        .allMatch(mode -> mode.output().equals(UniversalMagicResources.COMMON)),
                "The resource machine advertised an absent optional conversion");
        helper.succeed();
    }
}
