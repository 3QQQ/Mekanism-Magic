package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

public final class PulverizationJeiCategory extends MagicJeiCategory<PulverizationRecipeBridge.View>{
    public PulverizationJeiCategory(IGuiHelper helper){super(helper,GoetyJeiIntegration.PULVERIZATION_TYPE,Component.translatable("jei.mekanism_magic.pulverization"),helper.createDrawableItemLike(GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK),170,80);}
    @Override public void setRecipe(IRecipeLayoutBuilder builder,PulverizationRecipeBridge.View view,IFocusGroup focuses){
        input(builder.addInputSlot(26,18)).addIngredients(view.recipe().ingredient);
        if(view.recipe().getBlockResult()!=Blocks.CAVE_AIR)builder.addSlot(RecipeIngredientRole.RENDER_ONLY,100,18).addItemStack(new ItemStack(view.recipe().getBlockResult()));
        var level=Minecraft.getInstance().level;if(level!=null&&!view.product(level).isEmpty())output(builder.addOutputSlot(136,18)).addItemStack(view.product(level));
    }
    @Override public void draw(PulverizationRecipeBridge.View view,IRecipeSlotsView slots,GuiGraphics graphics,double x,double y){super.draw(view,slots,graphics,x,y);var font=Minecraft.getInstance().font;
        MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("jei.mekanism_magic.pulverization.front_target"),getWidth()/2,49,MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("jei.mekanism_magic.pulverization.world_result"),getWidth()/2,64,MagicGuiTheme.textMuted());
    }
    @Override public ResourceLocation getRegistryName(PulverizationRecipeBridge.View view){return view.id();}
}
