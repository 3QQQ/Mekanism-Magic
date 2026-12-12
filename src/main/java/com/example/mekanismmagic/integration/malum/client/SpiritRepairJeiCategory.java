package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.MalumRepairRecipe;
import com.example.mekanismmagic.integration.malum.SpiritRepairChamberBlockEntity;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Paired damaged target/result previews; components in an actual player's equipment are never replaced with these examples. */
public final class SpiritRepairJeiCategory extends MagicJeiCategory<MalumRepairRecipe> {
    public SpiritRepairJeiCategory(IGuiHelper helper) {
        super(helper, MalumJeiIntegration.REPAIR_TYPE, Component.translatable("jei.mekanism_magic.malum_spirit_repair"),
                helper.createDrawableItemLike(MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK), 176, 130);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, MalumRepairRecipe recipe, IFocusGroup focuses) {
        input(builder.addSlot(RecipeIngredientRole.INPUT, 10, 26).setSlotName("target"))
                .addItemStacks(recipe.examples().stream().map(MalumRepairRecipe.Example::input).toList());
        output(builder.addSlot(RecipeIngredientRole.OUTPUT, 146, 26).setSlotName("result"))
                .addItemStacks(recipe.examples().stream().map(MalumRepairRecipe.Example::output).toList());
        List<MalumInfusionRecipe.Demand> demands = new ArrayList<>();
        demands.add(recipe.material());
        demands.addAll(recipe.spirits());
        for (int index = 0; index < demands.size(); index++) {
            input(builder.addSlot(RecipeIngredientRole.INPUT, 38 + (index % 5) * 18, 16 + (index / 5) * 18))
                    .addItemStacks(demands.get(index).examples());
        }
    }
    @Override public void draw(MalumRepairRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.duration", MalumRepairRecipe.DURATION), 8, 80, MagicGuiTheme.textMuted(), false);
        graphics.drawString(font, Component.translatable("jei.mekanism_magic.malum.power", SpiritRepairChamberBlockEntity.BASE_ENERGY_PER_TICK), 8, 93, MagicGuiTheme.textMuted(), false);
        graphics.drawWordWrap(font, Component.translatable("jei.mekanism_magic.malum.repair_once"), 8, 106, 160, MagicGuiTheme.textMuted());
    }
    @Override public void onDisplayedIngredientsUpdate(MalumRepairRecipe recipe, List<IRecipeSlotDrawable> slots, IFocusGroup focuses) {
        var target = slots.stream().filter(slot -> slot.getSlotName().filter("target"::equals).isPresent()).findFirst();
        var result = slots.stream().filter(slot -> slot.getSlotName().filter("result"::equals).isPresent()).findFirst();
        if (target.isEmpty() || result.isEmpty()) return;
        ItemStack expected = target.get().getDisplayedItemStack().flatMap(shown -> recipe.examples().stream()
                .filter(pair -> ItemStack.isSameItemSameComponents(pair.input(), shown)).findFirst()
                .map(MalumRepairRecipe.Example::output)).orElse(ItemStack.EMPTY);
        result.get().clearDisplayOverrides();
        result.get().createDisplayOverrides().addItemStacks(!expected.isEmpty() && MalumJeiIntegration.isItemVisible(expected) ? List.of(expected) : List.of());
    }
    @Override public ResourceLocation getRegistryName(MalumRepairRecipe recipe) { return recipe.id(); }
    @Override public boolean isHandled(MalumRepairRecipe recipe) {
        return !recipe.examples().isEmpty() && !recipe.material().examples().isEmpty()
                && recipe.spirits().stream().allMatch(demand -> !demand.examples().isEmpty());
    }
}
