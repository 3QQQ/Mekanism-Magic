package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GrimInfusionLayout;
import com.example.mekanismmagic.integration.goety.GrimInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** One recipe describes one lane; parallelism is an explicit addon machine capacity, never 64x output. */
public final class GrimInfusionJeiCategory extends MagicJeiCategory<GrimInfusionRecipeBridge.RecipeView> {
    public GrimInfusionJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.GRIM_INFUSION_TYPE, Component.translatable("jei.mekanism_magic.grim_infusion"),
                helper.createDrawableItemLike(GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK), 164, 82);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, GrimInfusionRecipeBridge.RecipeView recipe, IFocusGroup focuses) {
        input(builder.addInputSlot(32, 18)).setSlotName("single_lane_input").addIngredients(recipe.input());
        var level = Minecraft.getInstance().level;
        if (level != null) output(builder.addOutputSlot(116, 18)).setSlotName("single_lane_output")
                .addItemStack(recipe.source().getResultItem(level.registryAccess()).copy());
    }
    @Override public void draw(GrimInfusionRecipeBridge.RecipeView recipe, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        super.draw(recipe, slots, graphics, x, y);
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.cursed_infusion.time", recipe.duration() / 20.0D),
                getWidth() / 2, 48, MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.grim_infusion.parallel", GrimInfusionLayout.LANES),
                getWidth() / 2, 63, MagicGuiTheme.textMuted());
    }
    @Override public ResourceLocation getRegistryName(GrimInfusionRecipeBridge.RecipeView recipe) { return recipe.id(); }
}
