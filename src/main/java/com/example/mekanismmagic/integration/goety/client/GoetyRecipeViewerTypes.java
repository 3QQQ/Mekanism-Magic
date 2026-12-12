package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.MagicRecipeViewerType;
import com.example.mekanismmagic.integration.goety.CursedInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.GrimInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class GoetyRecipeViewerTypes {
    public static final IRecipeViewerRecipeType<com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.View> NECROTIC_FABRICATION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,"necrotic_fabrication"),Component.translatable("jei.mekanism_magic.necrotic_fabrication"),GoetyRegistries.NECROTIC_FABRICATOR_BLOCK,com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.View.class,false,170,84,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK);
    public static final IRecipeViewerRecipeType<com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.View> PULVERIZATION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,"pulverization"),Component.translatable("jei.mekanism_magic.pulverization"),GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK,com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.View.class,false,170,80,GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK);
    public static final IRecipeViewerRecipeType<com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.Display> DARK_RITUAL =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,"dark_ritual"),Component.translatable("jei.mekanism_magic.dark_ritual"),GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK,com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.Display.class,false,186,140,GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK);
    public static final IRecipeViewerRecipeType<WitchBrewingVatRecipeBridge.DisplayRecipe> WITCH_BREWING_VAT =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "witch_brewing_vat"),
                    Component.translatable("jei.mekanism_magic.witch_brewing_vat"), GoetyRegistries.WITCH_BREWING_VAT_BLOCK,
                    WitchBrewingVatRecipeBridge.DisplayRecipe.class, false, 180, 100, GoetyRegistries.WITCH_BREWING_VAT_BLOCK);
    public static final IRecipeViewerRecipeType<GrimInfusionRecipeBridge.RecipeView> GRIM_INFUSION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "grim_infusion"),
                    Component.translatable("jei.mekanism_magic.grim_infusion"), GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK,
                    GrimInfusionRecipeBridge.RecipeView.class, false, 164, 82, GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK);
    public static final IRecipeViewerRecipeType<CursedInfusionRecipeBridge.RecipeView> CURSED_INFUSION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "cursed_infusion"),
                    Component.translatable("jei.mekanism_magic.cursed_infusion"), GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK,
                    CursedInfusionRecipeBridge.RecipeView.class, false, 150, 68, GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK);
    public static final IRecipeViewerRecipeType<com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.RecipeView> SOUL_ABSORPTION =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "soul_absorption"),
                    Component.translatable("jei.mekanism_magic.soul_absorption"), GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK,
                    com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.RecipeView.class,
                    false, 166, 76, GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK);
    public static final IRecipeViewerRecipeType<com.example.mekanismmagic.integration.goety.SoulMendingOperation> SOUL_MENDING =
            new MagicRecipeViewerType<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "soul_mending"),
                    Component.translatable("jei.mekanism_magic.soul_mending_chamber"), GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK,
                    com.example.mekanismmagic.integration.goety.SoulMendingOperation.class, false, 176, 86, GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK);
    private GoetyRecipeViewerTypes() { }

    public static mekanism.client.gui.element.button.MekanismButton recipeButton(mekanism.client.gui.IGuiWrapper gui,
                                                                                int x, int y,
                                                                                IRecipeViewerRecipeType<?>... categories) {
        var button = new mekanism.client.gui.element.button.MekanismButton(gui, x, y, 14, 14,
                Component.translatable("gui.mekanism_magic.recipes"), (element, mouseX, mouseY) -> {
            if (!com.example.mekanismmagic.integration.ModCompatibility.loaded("jei")) return false;
            try {
                return (boolean) Class.forName("com.example.mekanismmagic.integration.goety.client.GoetyJeiIntegration")
                        .getMethod("showRecipeCategories", java.util.List.class)
                        .invoke(null, java.util.Arrays.stream(categories).map(IRecipeViewerRecipeType::id).toList());
            } catch (ReflectiveOperationException | LinkageError failure) {
                MekanismMagic.LOGGER.warn("Could not open Goety machine recipe category", failure);
                return false;
            }
        }) {
            @Override protected void drawButtonText(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY) {
                // Preserve the complete label for narration and category routing; only the presentation is compact.
                graphics.pose().pushPose();
                graphics.pose().translate(getRelativeX() + 2, getRelativeY() + 2, 0);
                graphics.pose().scale(0.625F, 0.625F, 1);
                graphics.renderItem(net.minecraft.world.item.Items.BOOK.getDefaultInstance(), 0, 0);
                graphics.pose().popPose();
            }
        };
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.mekanism_magic.recipes")));
        button.active = com.example.mekanismmagic.integration.ModCompatibility.loaded("jei");
        return button;
    }
}
