package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/** Compact native material cards with explicit non-item world/Geas result roles. */
public final class MalumWorldJeiCategory extends MagicJeiCategory<MalumWorldRecipeCard> {
    public MalumWorldJeiCategory(IGuiHelper gui, RecipeType<MalumWorldRecipeCard> type, String machine, ItemLike block) {
        super(gui, type, Component.translatable("jei.mekanism_magic.malum_" + machine), gui.createDrawableItemLike(block), 176, 108);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, MalumWorldRecipeCard card, IFocusGroup focuses) {
        int index = 0;
        for (var group : card.inputs()) input(builder.addSlot(RecipeIngredientRole.INPUT, 8 + index % 7 * 20, 8 + index++ / 7 * 20)).addItemStacks(group);
        int catalystIndex = 0;
        for (var group : card.catalysts()) input(builder.addSlot(RecipeIngredientRole.CATALYST, 8 + catalystIndex++ * 20, 73)).addItemStacks(group)
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.mekanism_magic.malum_world." + card.machine())));
        if (!card.result().isEmpty()) output(builder.addSlot(card.physicalResult() ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.RENDER_ONLY, 148, 73)).addItemStack(card.result())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.mekanism_magic.malum_world." + card.machine())));
    }
    @Override public void draw(MalumWorldRecipeCard card, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(card, slots, graphics, mouseX, mouseY);
        // Full explanation lives on the real catalyst/result hover, not a reduced-font paragraph.
        graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.mekanism_magic.malum_" + card.machine()), 8, 96, MagicGuiTheme.textMuted(), false);
    }
    @Override public ResourceLocation getRegistryName(MalumWorldRecipeCard card) { return card.id(); }
}
