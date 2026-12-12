package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.astralsorcery.AstralInfusionRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class StarlightInfusionJeiCategory extends MagicJeiCategory<AstralInfusionRecipeCatalog.Entry> {
    public StarlightInfusionJeiCategory(IGuiHelper helper) {
        super(helper, AstralSorceryJeiRegistration.INFUSION_TYPE,
                Component.translatable("jei.mekanism_magic.starlight_infusion"),
                helper.createDrawableItemLike(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK), 150, 88);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, AstralInfusionRecipeCatalog.Entry entry,
                                    IFocusGroup focuses) {
        input(builder.addInputSlot(18, 20)).addIngredients(entry.recipe().getItemInput());
        input(builder.addInputSlot(63, 20))
                .addFluidStack(entry.recipe().getFluidInput(), entry.workingVolume())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(
                        entry.recipe().acceptChaliceInput() ? "jei.mekanism_magic.starlight_infusion.chalice"
                                : "jei.mekanism_magic.starlight_infusion.pool")));
        output(builder.addOutputSlot(114, 20)).addItemStack(entry.recipe().getOutput());
    }
    @Override public void draw(AstralInfusionRecipeCatalog.Entry entry, IRecipeSlotsView slots,
                               GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(entry, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "→", 93, 24, 0xFF9ECDF5, false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.starlight_infusion.duration",
                entry.recipe().getDuration()), 8, 49, 0xFF93A7BC, false);
        graphics.drawString(font, Component.translatable(entry.recipe().acceptChaliceInput()
                        ? "jei.mekanism_magic.starlight_infusion.cost" : "jei.mekanism_magic.starlight_infusion.variable",
                entry.fixedFluidCost()), 8, 63, 0xFF93A7BC, false);
    }
    @Override public ResourceLocation getRegistryName(AstralInfusionRecipeCatalog.Entry recipe) { return recipe.id(); }
}
