package com.example.mekanismmagic.integration.goety.client;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.SoulMendingPolicy;
import com.example.mekanismmagic.integration.goety.SoulMendingOperation;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Dynamic component-preserving operations; examples never become fixed item-output recipes. */
public final class SoulMendingJeiCategory extends MagicJeiCategory<SoulMendingOperation> {
    public SoulMendingJeiCategory(IGuiHelper helper) {
        super(helper, GoetyJeiIntegration.SOUL_MENDING_TYPE, Component.translatable("jei.mekanism_magic.soul_mending_chamber"),
                helper.createDrawableItemLike(GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK), 176, 86);
    }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, SoulMendingOperation mode, IFocusGroup focuses) {
        List<ItemStack> targets = BuiltInRegistries.ITEM.stream().map(item -> item.getDefaultInstance().copy()).filter(stack -> {
            if (mode == SoulMendingOperation.CHARGE) return stack.getItem() instanceof ITotem;
            return !(stack.getItem() instanceof ITotem) && stack.isDamageableItem() && stack.isRepairable();
        }).peek(stack -> { if (mode == SoulMendingOperation.REPAIR) stack.setDamageValue(1); }).toList();
        input(builder.addInputSlot(30, 16)).addItemStacks(targets).addRichTooltipCallback((view, tooltip) ->
                tooltip.add(Component.translatable("jei.mekanism_magic.soul_mending.original_components")));
        var sources = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(SoulMendingPolicy::isSource).toList();
        input(builder.addInputSlot(126, 16)).addItemStacks(sources).addRichTooltipCallback((view, tooltip) ->
                tooltip.add(Component.translatable("gui.mekanism_magic.soul_mending.source_details")));
    }
    @Override public void draw(SoulMendingOperation mode, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        super.draw(mode, slots, graphics, mouseX, mouseY);
        var font = Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.soul_mending."
                + (mode == SoulMendingOperation.REPAIR ? "repair" : "charge")), getWidth() / 2, 43, MagicGuiTheme.textPrimary());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.soul_mending.interval", SoulMendingPolicy.period()),
                getWidth() / 2, 59, MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics, font, Component.translatable("jei.mekanism_magic.soul_mending.strict_source"),
                getWidth() / 2, 73, MagicGuiTheme.textMuted());
    }
}
