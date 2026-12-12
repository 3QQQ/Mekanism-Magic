package com.example.mekanismmagic.integration.naturesaura.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraFuelCatalog;
import com.example.mekanismmagic.integration.naturesaura.NaturesAuraRegistries;
import com.example.mekanismmagic.integration.universal.UniversalNatureFuel;
import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Native material/variant previews, not new item-crafting recipes. */
public final class AuraFuelJeiCategory extends MagicJeiCategory<NatureAuraFuelCatalog.Fuel> {
    private final boolean common;

    public AuraFuelJeiCategory(IGuiHelper helper) { this(helper, false); }

    AuraFuelJeiCategory(IGuiHelper helper, boolean common) {
        super(helper, common ? NaturesAuraJeiIntegration.UNIVERSAL_AURA_FUEL_TYPE : NaturesAuraJeiIntegration.AURA_FUEL_TYPE,
                Component.translatable(common ? "jei.mekanism_magic.universal_aura_fuel" : "jei.mekanism_magic.aura_fuel"),
                helper.createDrawableItemLike(common ? UniversalProductionRegistries.RESOURCE_BLOCK : NaturesAuraRegistries.AURA_FUEL_GENERATOR_BLOCK),
                166, 82);
        this.common = common;
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, NatureAuraFuelCatalog.Fuel recipe, IFocusGroup focuses) {
        input(builder.addInputSlot(22, 20)).addItemStack(recipe.input()).addRichTooltipCallback((view, tooltip) -> {
            tooltip.add(Component.translatable("jei.mekanism_magic.aura_fuel.consume"));
            if (recipe.kind() == NatureAuraFuelCatalog.Kind.FLOWER) {
                tooltip.add(Component.translatable(common ? "jei.mekanism_magic.universal_aura_fuel.flower" : "jei.mekanism_magic.aura_fuel.flower"));
            } else if (!common && recipe.overworldOnly()) {
                tooltip.add(Component.translatable("jei.mekanism_magic.aura_fuel.overworld"));
            }
            if (recipe.kind() == NatureAuraFuelCatalog.Kind.FIREWORK || recipe.kind() == NatureAuraFuelCatalog.Kind.POTION) {
                tooltip.add(Component.translatable("jei.mekanism_magic.aura_fuel.components"));
            }
        });
        if (!recipe.secondary().isEmpty()) input(builder.addInputSlot(48, 20)).addItemStack(recipe.secondary());
        if (!recipe.remainder().isEmpty()) output(builder.addOutputSlot(130, 20)).addItemStack(recipe.remainder());
    }
    @Override public void draw(NatureAuraFuelCatalog.Fuel recipe, IRecipeSlotsView slots, GuiGraphics graphics,
                               double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font,
                common ? Component.translatable("jei.mekanism_magic.universal_aura_fuel.amount", UniversalNatureFuel.commonYield(recipe.aura()))
                        : Component.translatable("jei.mekanism_magic.aura_fuel.amount", recipe.aura()),
                getWidth() / 2, 48, MagicGuiTheme.textPrimary());
        if (!common && recipe.overworldOnly()) {
            MagicGuiTheme.drawCenteredText(graphics, font,
                    Component.translatable("jei.mekanism_magic.aura_fuel.overworld"),
                    getWidth() / 2, 64, MagicGuiTheme.textMuted());
        }
    }
}
