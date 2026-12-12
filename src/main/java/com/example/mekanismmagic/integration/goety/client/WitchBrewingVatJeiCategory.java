package com.example.mekanismmagic.integration.goety.client;

import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.effects.brew.PotionBrewEffect;
import com.Polarice3.Goety.common.effects.brew.BrewEffectInstance;
import com.Polarice3.Goety.utils.BrewUtils;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

import java.util.List;

/** Native definitions describe preparation components; no synthesized fixed suspicious-stew effects. */
public final class WitchBrewingVatJeiCategory extends MagicJeiCategory<WitchBrewingVatRecipeBridge.DisplayRecipe> {
    public WitchBrewingVatJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.WITCH_BREWING_VAT_TYPE, Component.translatable("jei.mekanism_magic.witch_brewing_vat"),
                helper.createDrawableItemLike(GoetyRegistries.WITCH_BREWING_VAT_BLOCK), 180, 100);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, WitchBrewingVatRecipeBridge.DisplayRecipe display, IFocusGroup focus) {
        var level = Minecraft.getInstance().level;
        if (display.craft() != null) {
            var recipe = display.craft().source(); int index = 0;
            for (var ingredient : recipe.getIngredients()) input(builder.addInputSlot(8 + index % 4 * 18, 18 + index++ / 4 * 18)).addIngredients(ingredient);
            input(builder.addInputSlot(98, 27)).setSlotName("take_with_each_serving").addIngredients(recipe.getTakeWith());
            builder.addSlot(RecipeIngredientRole.CATALYST, 80, 27).setSlotName("native_nightshade_activation")
                    .addItemStack(new ItemStack(ModItems.NIGHTSHADE_BLOSSOM.get()));
            if (level != null) output(builder.addOutputSlot(146, 27)).setSlotName("one_native_serving").addItemStack(recipe.getResultItem(level.registryAccess()).copy());
        } else if (display.brew() != null) {
            var recipe = display.brew().source();
            input(builder.addInputSlot(8, 27)).setSlotName("native_initial_capacity_agent").addItemStack(new ItemStack(Items.NETHER_WART));
            if (!recipe.input.isEmpty()) input(builder.addInputSlot(44, 27)).setSlotName("ordered_native_catalyst").addIngredients(recipe.input);
            else {
                var entities = recipe.getEntityType() != null ? List.of(recipe.getEntityType()) : BuiltInRegistries.ENTITY_TYPE.stream()
                        .filter(type -> recipe.getEntityTypeTag() != null && type.is(recipe.getEntityTypeTag())).toList();
                var slot = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 44, 27).setSlotName("actual_living_sacrifice_not_egg_input");
                for (var type : entities) { var egg = SpawnEggItem.byId(type); if (egg != null) slot.addItemStack(new ItemStack(egg)); }
                slot.addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("gui.mekanism_magic.witch_vat.actual_sacrifice")));
            }
            input(builder.addInputSlot(98, 27)).setSlotName("native_bottling_each_serving").addItemStack(new ItemStack(Items.GLASS_BOTTLE));
            ItemStack preview = new ItemStack(ModItems.BREW.get());
            BrewUtils.setCustomEffects(preview, List.of(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(recipe.output), recipe.duration)), List.of());
            output(builder.addOutputSlot(146, 27)).setSlotName("unmodified_native_effect_preview").addItemStack(preview);
        } else if (display.builtin() != null) {
            var nativeEntry = display.builtin();
            if (nativeEntry.item() != null) input(builder.addInputSlot(44, 27)).setSlotName("native_ordered_component").addItemStack(new ItemStack(nativeEntry.item()));
            else {
                var slot = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 44, 27).setSlotName("actual_native_sacrifice_not_egg_input");
                var egg = SpawnEggItem.byId(nativeEntry.entity()); if (egg != null) slot.addItemStack(new ItemStack(egg));
                slot.addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("gui.mekanism_magic.witch_vat.actual_sacrifice")));
            }
            if (nativeEntry.effect() != null) {
                var effect = nativeEntry.effect(); ItemStack preview = new ItemStack(ModItems.BREW.get());
                if (effect instanceof PotionBrewEffect potion) BrewUtils.setCustomEffects(preview,
                        List.of(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(potion.mobEffect), potion.duration)), List.of());
                else BrewUtils.setCustomEffects(preview, List.of(), List.of(new BrewEffectInstance(effect, effect.isInstantenous() ? Math.max(1, effect.duration) : effect.duration)));
                output(builder.addOutputSlot(146, 27)).setSlotName("native_effect_component_preview").addItemStack(preview);
                input(builder.addInputSlot(8, 27)).setSlotName("native_initial_capacity_agent").addItemStack(new ItemStack(Items.NETHER_WART));
                input(builder.addInputSlot(98, 27)).setSlotName("native_bottling_each_serving").addItemStack(new ItemStack(Items.GLASS_BOTTLE));
            }
        }
    }
    @Override public void draw(WitchBrewingVatRecipeBridge.DisplayRecipe display, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        super.draw(display, slots, graphics, x, y);
        int souls = display.craft() != null ? display.craft().source().getSoulCost() : display.brew() != null ? display.brew().source().getSoulCost()
                : display.builtin() != null && display.builtin().effect() != null ? display.builtin().effect().getSoulCost() : 0;
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable(display.builtin() != null && display.builtin().modifier() != null
                ? "gui.mekanism_magic.witch_vat.jei_modifier" : "gui.mekanism_magic.witch_vat.jei_souls", souls), 90, 62, MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("gui.mekanism_magic.witch_vat.jei_sequence"), 90, 78, MagicGuiTheme.textMuted());
    }
    @Override public ResourceLocation getRegistryName(WitchBrewingVatRecipeBridge.DisplayRecipe recipe) { return recipe.id(); }
}
