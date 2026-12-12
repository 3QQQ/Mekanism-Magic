package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralInfusionRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralLightwellRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.world.item.Items;
import com.example.mekanismmagic.integration.astralsorcery.AstralWorkAreaLayout;

import java.util.Arrays;
import java.util.List;

/** Mekanism recipe descriptors and a compact native button without linking screen classes to JEI. */
public final class AstralSorceryRecipeViewerTypes {
    public static final IRecipeViewerRecipeType<AstralLightwellRecipeCatalog.Entry> STARLIGHT_CONDENSATION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "starlight_condensation"),
                    Component.translatable("jei.mekanism_magic.starlight_condensation"),
                    AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK,
                    AstralLightwellRecipeCatalog.Entry.class, false, 150, 76,
                    AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK);
    public static final IRecipeViewerRecipeType<AstralInfusionRecipeCatalog.Entry> STARLIGHT_INFUSION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "starlight_infusion"),
                    Component.translatable("jei.mekanism_magic.starlight_infusion"),
                    AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK,
                    AstralInfusionRecipeCatalog.Entry.class, false, 150, 88,
                    AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK);
    public static final IRecipeViewerRecipeType<AstralLiquidInteractionCatalog.Entry> DUAL_FLUID_REACTION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "dual_fluid_reaction"),
                    Component.translatable("jei.mekanism_magic.dual_fluid_reaction"), AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK,
                    AstralLiquidInteractionCatalog.Entry.class, false, 166, 96, AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK);

    public static final IRecipeViewerRecipeType<AstralImmersionRecipeBridge.Entry> STARLIGHT_IMMERSION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "starlight_immersion"),
                    Component.translatable("jei.mekanism_magic.starlight_immersion"), AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK,
                    AstralImmersionRecipeBridge.Entry.class, false, 150, 88, AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK);

    private AstralSorceryRecipeViewerTypes() { }

    public static MekanismButton recipeButton(IGuiWrapper gui, int x, int y,
                                              IRecipeViewerRecipeType<?>... categories) {
        MekanismButton button = new MekanismButton(gui, x, y, AstralWorkAreaLayout.RECIPE_BUTTON_SIZE, AstralWorkAreaLayout.RECIPE_BUTTON_SIZE,
                Component.translatable("gui.mekanism_magic.recipes"),
                (element, mouseX, mouseY) -> showRecipes(categories)) {
            @Override protected void drawButtonText(GuiGraphics graphics, int mouseX, int mouseY) {
                graphics.pose().pushPose();
                graphics.pose().translate(getRelativeX() + 2, getRelativeY() + 2, 0);
                graphics.pose().scale(0.625F, 0.625F, 1);
                graphics.renderItem(Items.BOOK.getDefaultInstance(), 0, 0);
                graphics.pose().popPose();
            }
        };
        button.setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic.recipes")));
        button.active = ModCompatibility.loaded("jei");
        return button;
    }

    private static boolean showRecipes(IRecipeViewerRecipeType<?>... categories) {
        if (!ModCompatibility.loaded("jei") || categories.length == 0) return false;
        List<ResourceLocation> ids = Arrays.stream(categories).map(IRecipeViewerRecipeType::id).toList();
        try {
            return (boolean) Class.forName("com.example.mekanismmagic.integration.astralsorcery.client."
                            + "AstralSorceryJeiRegistration")
                    .getMethod("showRecipeCategories", List.class).invoke(null, ids);
        } catch (ReflectiveOperationException | LinkageError failure) {
            MekanismMagic.LOGGER.warn("Could not open Astral machine recipe category", failure);
            return false;
        }
    }
}
