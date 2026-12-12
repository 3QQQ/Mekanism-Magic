package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.MalumRunicRecipe;
import com.example.mekanismmagic.integration.malum.RunicInscriberBlockEntity;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class RunicInscriberJeiCategory extends MagicJeiCategory<MalumRunicRecipe> {
    public RunicInscriberJeiCategory(IGuiHelper helper) {
        super(helper, MalumJeiIntegration.RUNEWORKING_TYPE, Component.translatable("jei.mekanism_magic.malum_runeworking"),
                helper.createDrawableItemLike(MalumRegistries.RUNIC_INSCRIBER_BLOCK), 156, 76);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, MalumRunicRecipe recipe, IFocusGroup focuses) {
        input(builder.addSlot(RecipeIngredientRole.INPUT, 20, 20)).addItemStacks(recipe.primary().examples());
        input(builder.addSlot(RecipeIngredientRole.INPUT, 48, 20)).addItemStacks(recipe.secondary().examples());
        output(builder.addSlot(RecipeIngredientRole.OUTPUT, 116, 20)).addItemStack(recipe.output());
    }
    @Override public void draw(MalumRunicRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.duration", MalumRunicRecipe.DURATION), 8, 47, MagicGuiTheme.textMuted(), false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.power", RunicInscriberBlockEntity.BASE_ENERGY_PER_TICK), 8, 60, MagicGuiTheme.textMuted(), false);
    }
    @Override public ResourceLocation getRegistryName(MalumRunicRecipe recipe) { return recipe.id(); }
    @Override public boolean isHandled(MalumRunicRecipe recipe) { return !recipe.primary().examples().isEmpty() && !recipe.secondary().examples().isEmpty(); }
}
