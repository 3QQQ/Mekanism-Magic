package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.MalumRunicRecipe;
import com.example.mekanismmagic.integration.malum.MalumRepairRecipe;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared category identity without a JEI linkage in the machine screen. */
public final class MalumRecipeViewerTypes {
    public static final ResourceLocation FOCUSING_ID = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_spirit_focusing");
    public static final IRecipeViewerRecipeType<SpiritFocusingRecipeBridge.View> SPIRIT_FOCUSING = new MagicRecipeViewerType<>(
            FOCUSING_ID, Component.translatable("jei.mekanism_magic.malum_spirit_focusing"), MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK,
            SpiritFocusingRecipeBridge.View.class, false, 176, 104, MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK);
    public static final ResourceLocation INFUSION_ID = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "malum_spirit_infusion");
    public static final IRecipeViewerRecipeType<MalumInfusionRecipe> SPIRIT_INFUSION = new MagicRecipeViewerType<>(
            INFUSION_ID, Component.translatable("jei.mekanism_magic.malum_spirit_infusion"),
            MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK, MalumInfusionRecipe.class,
            false, 176, 140, MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK);
    public static final ResourceLocation RUNEWORKING_ID = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_runeworking");
    public static final ResourceLocation REPAIR_ID = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "malum_spirit_repair");
    public static final IRecipeViewerRecipeType<MalumRunicRecipe> RUNEWORKING = new MagicRecipeViewerType<>(
            RUNEWORKING_ID, Component.translatable("jei.mekanism_magic.malum_runeworking"),
            MalumRegistries.RUNIC_INSCRIBER_BLOCK, MalumRunicRecipe.class, false, 156, 76, MalumRegistries.RUNIC_INSCRIBER_BLOCK);
    public static final IRecipeViewerRecipeType<MalumRepairRecipe> SPIRIT_REPAIR = new MagicRecipeViewerType<>(
            REPAIR_ID, Component.translatable("jei.mekanism_magic.malum_spirit_repair"),
            MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK, MalumRepairRecipe.class, false, 176, 130, MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK);

    private MalumRecipeViewerTypes() { }
}
