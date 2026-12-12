package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.common.registration.impl.BlockRegistryObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Machine screens do not statically link optional JEI. */
public final class MalumRemainingRecipeViewerTypes {
    public static final IRecipeViewerRecipeType<MalumWorldRecipeCard> BINDING = type("soulbinding_furnace", MalumRegistries.SOULBINDING_FURNACE_BLOCK);
    public static final IRecipeViewerRecipeType<MalumWorldRecipeCard> TRANSMUTATION = type("unchained_transmuter", MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK);
    public static final IRecipeViewerRecipeType<MalumWorldRecipeCard> WELL = type("miniature_weeping_well", MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK);
    public static final IRecipeViewerRecipeType<MalumWorldRecipeCard> RITE = type("spirit_rite_engine", MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK);
    public static final IRecipeViewerRecipeType<MalumWorldRecipeCard> COLLECTOR = type("spirit_collector", MalumRegistries.SPIRIT_COLLECTOR_BLOCK);
    private MalumRemainingRecipeViewerTypes() { }
    public static ResourceLocation id(String machine) { return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_" + machine); }
    private static IRecipeViewerRecipeType<MalumWorldRecipeCard> type(String id, BlockRegistryObject<?, ?> block) {
        return new MagicRecipeViewerType<>(id(id), Component.translatable("jei.mekanism_magic.malum_" + id), block,
                MalumWorldRecipeCard.class, false, 176, 108, block);
    }
}
