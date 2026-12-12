package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The result is an owner-bound native award, deliberately not an item output slot. */
public final class SoulAbsorptionJeiCategory extends MagicJeiCategory<SoulAbsorptionRecipeBridge.RecipeView> {
    public SoulAbsorptionJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.SOUL_ABSORPTION_TYPE, Component.translatable("jei.mekanism_magic.soul_absorption"),
                helper.createDrawableItemLike(GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK), 166, 76);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, SoulAbsorptionRecipeBridge.RecipeView recipe, IFocusGroup focuses) {
        input(builder.addInputSlot(20, 18)).addIngredients(recipe.input());
    }
    @Override public void draw(SoulAbsorptionRecipeBridge.RecipeView recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.soul_absorption.award", recipe.souls()),
                108, 21, MagicGuiTheme.textPrimary());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable(recipe.totem()
                        ? "jei.mekanism_magic.soul_absorption.totem" : "jei.mekanism_magic.soul_absorption.time", recipe.duration()),
                getWidth() / 2, 48, MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.soul_absorption.owner"),
                getWidth() / 2, 62, MagicGuiTheme.textMuted());
    }
}
