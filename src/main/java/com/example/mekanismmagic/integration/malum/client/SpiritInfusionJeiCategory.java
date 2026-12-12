package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.SpiritInfusionChamberBlockEntity;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Static visual examples only: real equipment components are resolved by the server against actual inputs. */
public final class SpiritInfusionJeiCategory extends MagicJeiCategory<MalumInfusionRecipe> {
    public SpiritInfusionJeiCategory(IGuiHelper helper) {
        super(helper, MalumJeiIntegration.INFUSION_TYPE, Component.translatable("jei.mekanism_magic.malum_spirit_infusion"),
                helper.createDrawableItemLike(MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK), 176, 140);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MalumInfusionRecipe recipe, IFocusGroup focuses) {
        input(builder.addSlot(RecipeIngredientRole.INPUT, 10, 24).setSlotName("primary"))
                .addItemStacks(recipe.primary().examples())
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable("jei.mekanism_magic.malum.primary")));
        int index = 0;
        for (var demand : recipe.extras()) addAuxiliary(builder, demand, index++, "extra");
        for (var demand : recipe.spirits()) addAuxiliary(builder, demand, index++, "spirit");
        var result = output(builder.addSlot(RecipeIngredientRole.OUTPUT, 146, 42)).addItemStack(recipe.displayOutput());
        if (recipe.carriesComponents()) result.addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable("jei.mekanism_magic.malum.components")));
    }

    private void addAuxiliary(IRecipeLayoutBuilder builder, MalumInfusionRecipe.Demand demand, int index, String role) {
        input(builder.addSlot(RecipeIngredientRole.INPUT, 38 + (index % 5) * 18, 16 + (index / 5) * 18)
                .setSlotName(role + index)).addItemStacks(demand.examples())
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable("jei.mekanism_magic.malum." + role)));
    }

    @Override
    public void draw(MalumInfusionRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.duration", recipe.duration()), 8, 82, MagicGuiTheme.textMuted(), false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.power", SpiritInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK), 8, 96, MagicGuiTheme.textMuted(), false);
        if (recipe.carriesComponents()) {
            graphics.drawWordWrap(font, Component.translatable("jei.mekanism_magic.malum.components"), 8, 110, 160, MagicGuiTheme.textMuted());
        }
    }

    @Override public ResourceLocation getRegistryName(MalumInfusionRecipe recipe) { return recipe.id(); }
    @Override public boolean isHandled(MalumInfusionRecipe recipe) {
        return !recipe.primary().examples().isEmpty() && recipe.extras().stream().allMatch(demand -> !demand.examples().isEmpty())
                && recipe.spirits().stream().allMatch(demand -> !demand.examples().isEmpty());
    }
}
