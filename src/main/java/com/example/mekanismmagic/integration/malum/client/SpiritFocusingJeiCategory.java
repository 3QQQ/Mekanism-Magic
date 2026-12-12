package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Impetus is a retained catalyst, not a consumed ingredient or advertised AE crafting pattern. */
public final class SpiritFocusingJeiCategory extends MagicJeiCategory<SpiritFocusingRecipeBridge.View> {
    public SpiritFocusingJeiCategory(IGuiHelper helper) {
        super(helper, MalumJeiIntegration.FOCUSING_TYPE, Component.translatable("jei.mekanism_magic.malum_spirit_focusing"),
                helper.createDrawableItemLike(MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK), 176, 104);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, SpiritFocusingRecipeBridge.View view, IFocusGroup focuses) {
        input(builder.addSlot(RecipeIngredientRole.CATALYST, 12, 29)).addIngredients(view.source().input);
        for (int i = 0; i < view.source().spirits.size(); i++) {
            var spirit = view.source().spirits.get(i);
            input(builder.addSlot(RecipeIngredientRole.INPUT, 42 + i * 21, 29)).addItemStacks(spirit.getItems()
                    .map(stack -> stack.copyWithCount(spirit.count())).toList());
        }
        output(builder.addSlot(RecipeIngredientRole.OUTPUT, 145, 29)).addItemStack(view.source().output);
    }
    @Override public void draw(SpiritFocusingRecipeBridge.View view, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(view, slots, graphics, mouseX, mouseY);
        graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.mekanism_magic.malum.duration", view.source().time), 8, 61, MagicGuiTheme.textMuted(), false);
        graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.mekanism_magic.malum.focusing_damage", view.source().durabilityCost), 8, 75, MagicGuiTheme.textMuted(), false);
        graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.mekanism_magic.malum.focusing_augments"), 8, 89, MagicGuiTheme.textMuted(), false);
    }
    @Override public ResourceLocation getRegistryName(SpiritFocusingRecipeBridge.View view) { return view.id(); }
    @Override public boolean isHandled(SpiritFocusingRecipeBridge.View view) { return view.source().input.getItems().length > 0; }
}
