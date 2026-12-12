package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRegistries;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;

public final class AstralAdvancedRecipeViewerTypes {
    private static final EnumMap<AstralAdvancedMachineKind, IRecipeViewerRecipeType<AstralAdvancedRecipeCatalog.Entry>> TYPES = new EnumMap<>(AstralAdvancedMachineKind.class);
    static {
        for (var kind : AstralAdvancedMachineKind.values()) TYPES.put(kind, new MagicRecipeViewerType<>(id(kind),
                Component.translatable("jei.mekanism_magic." + kind.id), AstralAdvancedRegistries.block(kind),
                AstralAdvancedRecipeCatalog.Entry.class, false, 194, 188, AstralAdvancedRegistries.block(kind)));
    }
    private AstralAdvancedRecipeViewerTypes() { }
    public static ResourceLocation id(AstralAdvancedMachineKind kind) { return ResourceLocation.fromNamespaceAndPath("mekanism_magic", kind.id + "_work"); }
    public static IRecipeViewerRecipeType<AstralAdvancedRecipeCatalog.Entry> type(AstralAdvancedMachineKind kind) { return TYPES.get(kind); }
}
