package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity.ProductionMode;
import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared category identity for the GUI arrow and optional JEI plugin. */
public final class UniversalProductionRecipeViewerTypes {
    public static final ResourceLocation POWER = ResourceLocation.parse("mekanism_magic:universal_resource_power");

    private UniversalProductionRecipeViewerTypes() { }

    public static IRecipeViewerRecipeType<ProductionMode> power() {
        var block = UniversalProductionRegistries.RESOURCE_BLOCK;
        return new MagicRecipeViewerType<>(POWER, Component.translatable("jei.mekanism_magic.universal_magic_resource"),
                block, ProductionMode.class, false, 170, 78, block);
    }
}
