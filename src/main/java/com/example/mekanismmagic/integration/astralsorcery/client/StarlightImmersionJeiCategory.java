package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputDropItem;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;

/** Non-item world effects are not advertised as deterministic item-output recipes. */
public final class StarlightImmersionJeiCategory extends MagicJeiCategory<AstralImmersionRecipeBridge.Entry> {
    public StarlightImmersionJeiCategory(IGuiHelper helper) {
        super(helper, AstralSorceryJeiRegistration.IMMERSION_TYPE, Component.translatable("jei.mekanism_magic.starlight_immersion"),
                helper.createDrawableItemLike(AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK), 150, 88);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, AstralImmersionRecipeBridge.Entry entry, IFocusGroup focuses) {
        var recipe = entry.holder().value();
        input(builder.addInputSlot(4, 12)).addItemStacks(Arrays.stream(recipe.getInput().ingredient().getItems()).map(stack -> stack.copyWithCount(recipe.getInput().count())).toList());
        for (int i = 0; i < recipe.getOtherInputs().size(); i++) {
            var ingredient = recipe.getOtherInputs().get(i);
            input(builder.addInputSlot(4 + i * 20, 34)).addItemStacks(Arrays.stream(ingredient.ingredient().getItems()).map(stack -> stack.copyWithCount(ingredient.count())).toList());
        }
        input(builder.addInputSlot(89, 34)).addFluidStack(FluidsAS.LIQUID_STARLIGHT.getSource().get(), AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB)
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("tooltip.mekanism_magic.starlight_immersion_vat.source_equivalent")));
        if (recipe.getOutputModifiers().getFirst() instanceof LiquidStarlightOutputDropItem drop) output(builder.addOutputSlot(128, 12)).addItemStack(drop.getResult());
    }
    @Override public void draw(AstralImmersionRecipeBridge.Entry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(entry, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font; var recipe = entry.holder().value();
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.starlight_immersion.duration", recipe.getDuration() + 1,
                recipe.getDuration() + recipe.getRandomAdditionalDuration() + 1), 4, 59, 0xFF93A7BC, false);
        graphics.drawString(font, Component.translatable(recipe.getOutputModifiers().getFirst() instanceof LiquidStarlightOutputDropItem
                ? "jei.mekanism_magic.starlight_immersion.medium" : "jei.mekanism_magic.starlight_immersion.dynamic"), 4, 73, 0xFF93A7BC, false);
    }
    @Override public ResourceLocation getRegistryName(AstralImmersionRecipeBridge.Entry entry) { return entry.holder().id(); }
}
