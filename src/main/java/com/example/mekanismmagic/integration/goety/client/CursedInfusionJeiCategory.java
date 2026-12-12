package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.CursedInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class CursedInfusionJeiCategory extends MagicJeiCategory<CursedInfusionRecipeBridge.RecipeView> {
    public CursedInfusionJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.CURSED_INFUSION_TYPE,
                Component.translatable("jei.mekanism_magic.cursed_infusion"),
                helper.createDrawableItemLike(GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK), 150, 68);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CursedInfusionRecipeBridge.RecipeView recipe, IFocusGroup focuses) {
        input(builder.addInputSlot(32, 18)).addIngredients(recipe.input());
        var level = Minecraft.getInstance().level;
        if (level != null) output(builder.addOutputSlot(102, 18))
                .addItemStack(recipe.source().getResultItem(level.registryAccess()).copy());
    }

    @Override
    public void draw(CursedInfusionRecipeBridge.RecipeView recipe, IRecipeSlotsView slots,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        MagicGuiTheme.drawCenteredText(graphics, Minecraft.getInstance().font,
                Component.translatable("jei.mekanism_magic.cursed_infusion.time", recipe.duration() / 20.0D),
                getWidth() / 2, 48, MagicGuiTheme.textMuted());
    }
}
