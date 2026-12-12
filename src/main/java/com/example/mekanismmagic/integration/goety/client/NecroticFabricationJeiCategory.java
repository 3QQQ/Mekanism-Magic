package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;

public final class NecroticFabricationJeiCategory extends MagicJeiCategory<NecroticFabricationRecipeBridge.View> {
    public NecroticFabricationJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.NECROTIC_FABRICATION_TYPE, Component.translatable("jei.mekanism_magic.necrotic_fabrication"),
                helper.createDrawableItemLike(GoetyRegistries.NECROTIC_FABRICATOR_BLOCK), 170, 84);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, NecroticFabricationRecipeBridge.View view, IFocusGroup focuses) {
        for (int i = 0; i < view.recipe().getIngredients().size(); i++) input(builder.addInputSlot(14 + i % 3 * 18, 12 + i / 3 * 18))
                .addIngredients((Ingredient)view.recipe().getIngredients().get(i));
        var level = Minecraft.getInstance().level;
        if (level != null) output(builder.addOutputSlot(130, 21)).addItemStack(view.recipe().getResultItem(level.registryAccess()).copy());
    }
    @Override public void draw(NecroticFabricationRecipeBridge.View view, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        super.draw(view, slots, graphics, x, y);
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("gui.mekanism_magic.necrotic.progress", view.recipe().getSoulCost(), view.recipe().getSoulCost()), getWidth()/2, 56, MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("gui.mekanism_magic.necrotic.deep_dark"), getWidth()/2, 70, MagicGuiTheme.textMuted());
    }
    @Override public ResourceLocation getRegistryName(NecroticFabricationRecipeBridge.View view) { return view.id(); }
}
