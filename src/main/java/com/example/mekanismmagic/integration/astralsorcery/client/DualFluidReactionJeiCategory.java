package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.DualFluidReactorBlockEntity;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.Locale;

/** Shows weights and independent consumption chances without offering an output selector. */
public final class DualFluidReactionJeiCategory extends MagicJeiCategory<AstralLiquidInteractionCatalog.Entry> {
    public DualFluidReactionJeiCategory(IGuiHelper helper) {
        super(helper, AstralSorceryJeiRegistration.DUAL_FLUID_TYPE,
                Component.translatable("jei.mekanism_magic.dual_fluid_reaction"),
                helper.createDrawableItemLike(AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK), 166, 96);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, AstralLiquidInteractionCatalog.Entry entry,
                                    IFocusGroup focuses) {
        input(builder.addInputSlot(18, 20)).setSlotName("reactant_a")
                .addIngredients(NeoForgeTypes.FLUID_STACK, Arrays.asList(entry.recipe().getReactantA().getFluids()))
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable(
                        "jei.mekanism_magic.dual_fluid_reaction.debit", entry.recipe().getReactantA().amount(),
                        String.format(Locale.ROOT, "%.1f", entry.recipe().getChanceConsumeA() * 100F))));
        input(builder.addInputSlot(65, 20)).setSlotName("reactant_b")
                .addIngredients(NeoForgeTypes.FLUID_STACK, Arrays.asList(entry.recipe().getReactantB().getFluids()))
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable(
                        "jei.mekanism_magic.dual_fluid_reaction.debit", entry.recipe().getReactantB().amount(),
                        String.format(Locale.ROOT, "%.1f", entry.recipe().getChanceConsumeB() * 100F))));
        output(builder.addOutputSlot(132, 20)).addItemStack(entry.output())
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable(
                        "jei.mekanism_magic.dual_fluid_reaction.selection")));
    }
    @Override public void draw(AstralLiquidInteractionCatalog.Entry entry, IRecipeSlotsView slots,
                               GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(entry, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "→", 106, 24, 0xFF9ECDF5, false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.dual_fluid_reaction.base",
                DualFluidReactorBlockEntity.BASE_DURATION, DualFluidReactorBlockEntity.BASE_ENERGY_PER_TICK), 8, 48, 0xFF93A7BC, false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.dual_fluid_reaction.weight",
                entry.recipe().getWeight()), 8, 62, 0xFF93A7BC, false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.dual_fluid_reaction.automatic"),
                8, 76, 0xFF93A7BC, false);
    }
    @Override public ResourceLocation getRegistryName(AstralLiquidInteractionCatalog.Entry recipe) { return recipe.id(); }
}
