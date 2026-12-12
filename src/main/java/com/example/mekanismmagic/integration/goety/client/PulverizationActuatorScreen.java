package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.goety.PulverizationActuatorBlockEntity;
import com.example.mekanismmagic.integration.goety.PulverizationActuatorContainer;
import com.example.mekanismmagic.integration.goety.PulverizationLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class PulverizationActuatorScreen extends NativeMagicMachineScreen<PulverizationActuatorBlockEntity,PulverizationActuatorContainer>{
    public PulverizationActuatorScreen(PulverizationActuatorContainer menu,Inventory inventory,Component title){super(menu,inventory,title,PulverizationLayout.HEIGHT);imageWidth=PulverizationLayout.WIDTH;inventoryLabelX=MachinePanelLayout.inventoryX(imageWidth);}
    @Override protected boolean showProgress(){return false;}
    @Override protected boolean showUpArrow(){return false;}
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes(){return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.PULVERIZATION};}
    @Override protected void addMachineGuiElements(){var tile=getTileEntity();addRenderableWidget(new GuiProgress(()->tile.getProgress()/(double)Math.max(1,tile.getProgressRequired()),ProgressType.BAR,this,
            tile.isInternalMode()?PulverizationLayout.INTERNAL_ARROW_X:PulverizationLayout.ARROW_X,
            tile.isInternalMode()?PulverizationLayout.INTERNAL_ARROW_Y:PulverizationLayout.ARROW_Y){
        @Override public void tick(){
            super.tick();
            int x=tile.isInternalMode()?PulverizationLayout.INTERNAL_ARROW_X:PulverizationLayout.ARROW_X;
            int y=tile.isInternalMode()?PulverizationLayout.INTERNAL_ARROW_Y:PulverizationLayout.ARROW_Y;
            // Native movement updates both rendering and the recipe/tooltip hitbox.
            move(x-getRelativeX(),y-getRelativeY());
        }
        @Override public void updateTooltip(int x,int y){setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()),Component.translatable("gui.mekanism_magic.pulverization.soul_cost",tile.getSoulCost()),Component.translatable(tile.isInternalMode()?"gui.mekanism_magic.pulverization.internal_input":"gui.mekanism_magic.pulverization.front_target")));}
    }.recipeViewerCategories(recipeViewerTypes()));}
    @Override protected void addSlots(){super.addSlots();var tile=getTileEntity();for(var child:children())if(child instanceof GuiSlot slot){
        String key=isGuiSlotForInventory(slot,tile.getBlockInputSlot())?"internal_input":isGuiSlotForInventory(slot,tile.getBlockOutputSlot())?"block_output":null;
        if(key!=null){String role=key;slot.hover(ignored->List.of(Component.translatable("gui.mekanism_magic.pulverization."+role)));}
    }}
}
