package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge;
import com.example.mekanismmagic.integration.goety.DarkRitualStructureModules;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public final class DarkRitualJeiCategory extends MagicJeiCategory<DarkRitualRecipeBridge.Display>{
    public DarkRitualJeiCategory(IGuiHelper helper){super(helper,GoetyJeiIntegration.DARK_RITUAL_TYPE,Component.translatable("jei.mekanism_magic.dark_ritual"),helper.createDrawableItemLike(GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK),186,140);}
    @Override public void setRecipe(IRecipeLayoutBuilder builder,DarkRitualRecipeBridge.Display display,IFocusGroup focuses){
        var level=Minecraft.getInstance().level;
        if(display.assembly()!=null){var costs=display.assembly().costs();for(int i=0;i<costs.size();i++){var cost=costs.get(i);input(builder.addInputSlot(44+i%4*18,16+i/4*18)).addItemStacks(java.util.Arrays.stream(cost.ingredient().getItems()).map(s->s.copyWithCount(cost.amount())).toList());}
            output(builder.addOutputSlot(158,34)).addItemStack(DarkRitualStructureModules.create(display.assembly()));return;
        }
        var view=display.ritual();input(builder.addInputSlot(8,34)).addIngredients(view.recipe().getActivationItem());
        for(int i=0;i<view.recipe().getIngredients().size();i++)input(builder.addInputSlot(44+i%4*18,16+i/4*18)).addIngredients((Ingredient)view.recipe().getIngredients().get(i));
        if(level!=null&&(view.kind()==DarkRitualRecipeBridge.Kind.CRAFT||view.kind()==DarkRitualRecipeBridge.Kind.ENCHANT))output(builder.addOutputSlot(158,34)).addItemStack(view.recipe().getResultItem(level.registryAccess()).copy());
    }
    @Override public void draw(DarkRitualRecipeBridge.Display display,IRecipeSlotsView slots,GuiGraphics graphics,double x,double y){
        super.draw(display,slots,graphics,x,y);var font=Minecraft.getInstance().font;var profile=display.assembly()!=null?display.assembly():display.ritual().profile();
        var profileTitle=Component.translatable("gui.mekanism_magic.dark_ritual.profile."+profile.id());
        if(display.ritual()!=null&&hasMedium(profile))profileTitle.withStyle(ChatFormatting.UNDERLINE);
        MagicGuiTheme.drawCenteredText(graphics,font,profileTitle,getWidth()/2,84,MagicGuiTheme.textMuted());
        if(display.assembly()!=null){MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("jei.mekanism_magic.dark_ritual.assembly"),getWidth()/2,102,MagicGuiTheme.textMuted());return;}
        var view=display.ritual();MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("gui.mekanism_magic.dark_ritual.soul_cost",view.recipe().getSoulCost()),getWidth()/2,100,MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("jei.mekanism_magic.dark_ritual.time",view.recipe().getDuration()),getWidth()/2,115,MagicGuiTheme.textMuted());
        MagicGuiTheme.drawCenteredText(graphics,font,Component.translatable("jei.mekanism_magic.dark_ritual.kind."+view.kind().name().toLowerCase(java.util.Locale.ROOT)),getWidth()/2,130,MagicGuiTheme.textMuted());
    }
    @Override public void getTooltip(ITooltipBuilder tooltip,DarkRitualRecipeBridge.Display display,IRecipeSlotsView slots,double mouseX,double mouseY){
        if(display.ritual()==null)return;var profile=display.ritual().profile();if(!hasMedium(profile))return;
        var title=Component.translatable("gui.mekanism_magic.dark_ritual.profile."+profile.id());int width=Minecraft.getInstance().font.width(title);
        if(mouseX<(getWidth()-width)/2D||mouseX>=(getWidth()+width)/2D||mouseY<83||mouseY>=94)return;
        tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual.medium_"+profile.id()));
        tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual.medium_retained"));
        tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual.material_buckets"));
    }
    private static boolean hasMedium(DarkRitualStructureModules.Profile profile){return profile==DarkRitualStructureModules.Profile.FORGE||profile==DarkRitualStructureModules.Profile.DEEP;}
    @Override public ResourceLocation getRegistryName(DarkRitualRecipeBridge.Display display){return display.id();}
}
