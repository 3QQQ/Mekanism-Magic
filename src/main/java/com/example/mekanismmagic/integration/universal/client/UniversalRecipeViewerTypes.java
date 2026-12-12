package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalMachineRegistries;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/** Category IDs shared by the machine progress arrow and the optional JEI plugin. */
public final class UniversalRecipeViewerTypes {
    public static final int WIDTH = 176;
    public static final int HEIGHT = 122;

    private UniversalRecipeViewerTypes() { }

    public static IRecipeViewerRecipeType<UniversalRecipeDisplay> type(UniversalMachineProfile profile) {
        String path = switch (profile) {
            case CONVERSION -> "universal_magic_machine";
            case ASSEMBLY -> "universal_magic_assembly";
            case RITUAL -> "universal_magic_ritual";
            case MATRIX -> "universal_magic_matrix";
        };
        ItemLike machine = switch (profile) {
            case CONVERSION -> UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK;
            case ASSEMBLY -> UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK;
            case RITUAL -> UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_BLOCK;
            case MATRIX -> UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_BLOCK;
        };
        return new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, path),
                Component.translatable("jei.mekanism_magic." + path), machine,
                UniversalRecipeDisplay.class, false, WIDTH, HEIGHT, machine);
    }
}
