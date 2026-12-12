package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.astralsorcery.AstralLightwellRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondensationMath;
import com.example.mekanismmagic.integration.astralsorcery.StarlightCondenserBlockEntity;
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

/** The fluid icon is an identity preview, never a promised output per catalyst. */
public final class StarlightCondensationJeiCategory extends MagicJeiCategory<AstralLightwellRecipeCatalog.Entry> {
    public StarlightCondensationJeiCategory(IGuiHelper helper) {
        super(helper, AstralSorceryJeiRegistration.CONDENSATION_TYPE,
                Component.translatable("jei.mekanism_magic.starlight_condensation"),
                helper.createDrawableItemLike(AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK), 150, 76);
    }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, AstralLightwellRecipeCatalog.Entry entry,
                                    IFocusGroup focuses) {
        input(builder.addInputSlot(24, 20)).setSlotName("catalyst")
                .addIngredients(entry.recipe().getInput()).addRichTooltipCallback((view, tooltip) -> {
                    tooltip.add(Component.translatable("tooltip.mekanism_magic.starlight_condenser.locked"));
                    view.getDisplayedItemStack().ifPresent(stack -> {
                        var recipe = entry.recipe();
                        int tiers = StarlightCondenserBlockEntity.crystalTierCount(stack);
                        var yield = StarlightCondensationMath.meanYield(tiers, recipe.getProductionMultiplier());
                        int shatter = StarlightCondensationMath.shatterDenominator(tiers, recipe.getShatterMultiplier());
                        if (yield < Integer.MAX_VALUE) {
                            int min = (int) Math.floor(yield);
                            int max = (int) Math.ceil(yield);
                            tooltip.add(min == max
                                    ? Component.translatable("jei.mekanism_magic.starlight_condensation.yield", min)
                                    : Component.translatable("jei.mekanism_magic.starlight_condensation.yield_range", min, max));
                        }
                        tooltip.add(shatter == 0
                                ? Component.translatable("jei.mekanism_magic.starlight_condensation.no_shatter")
                                : Component.translatable("jei.mekanism_magic.starlight_condensation.shatter", shatter));
                    });
                    tooltip.add(Component.translatable("jei.mekanism_magic.starlight_condensation.attributes"));
                });
        output(builder.addOutputSlot(110, 20)).setSlotName("generated_fluid")
                .addFluidStack(entry.recipe().getGeneratedFluid(), 1000)
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(
                        "jei.mekanism_magic.starlight_condensation.fluid_preview")));
    }

    @Override public void draw(AstralLightwellRecipeCatalog.Entry recipe, IRecipeSlotsView slots,
                               GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "→", 70, 24, 0xFF9ECDF5, false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.starlight_condensation.variable"),
                8, 49, 0xFF93A7BC, false);
    }

    @Override public ResourceLocation getRegistryName(AstralLightwellRecipeCatalog.Entry recipe) { return recipe.id(); }
}
