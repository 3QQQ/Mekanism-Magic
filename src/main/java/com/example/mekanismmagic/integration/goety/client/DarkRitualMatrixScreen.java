package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.goety.DarkRitualLayout;
import com.example.mekanismmagic.integration.goety.DarkRitualMatrixBlockEntity;
import com.example.mekanismmagic.integration.goety.DarkRitualMatrixContainer;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

public final class DarkRitualMatrixScreen extends NativeMagicMachineScreen<DarkRitualMatrixBlockEntity,DarkRitualMatrixContainer>{
    public DarkRitualMatrixScreen(DarkRitualMatrixContainer menu,Inventory inventory,Component title){super(menu,inventory,title,DarkRitualLayout.HEIGHT);imageWidth=DarkRitualLayout.WIDTH;inventoryLabelX=MachinePanelLayout.inventoryX(imageWidth);}
    @Override protected boolean showProgress(){return false;}
    @Override protected boolean showUpArrow(){return false;}
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes(){return new IRecipeViewerRecipeType<?>[]{GoetyRecipeViewerTypes.DARK_RITUAL};}
    @Override protected void addMachineGuiElements(){
        var tile=getTileEntity();
        // Two reserves share the old gauge's footprint; no larger screen or additional container slots.
        var reserves=tile.getEnvironmentFluidTanks();
        for(int i=0;i<reserves.size();i++){
            IExtendedFluidTank reserve=reserves.get(i);
            addRenderableWidget(new GuiFluidGauge(()->reserve,tile::getEnvironmentFluidTanks,GaugeType.SMALL,this,116,25+i*30,16,28){
                @Override public List<Component> getTooltipText(){var tooltip=new ArrayList<>(super.getTooltipText());tooltip.addAll(mediumDetails());return tooltip;}
            }.setLabel(Component.translatable("gui.mekanism_magic.dark_ritual.medium")));
        }
        addRenderableWidget(new GuiProgress(()->tile.getProgress()/(double)Math.max(1,tile.getProgressRequired()),ProgressType.DOWN,this,DarkRitualLayout.ARROW_X,DarkRitualLayout.ARROW_Y){
            @Override public void updateTooltip(int x,int y){setTooltip(TooltipUtils.create(Component.translatable("gui.mekanism_magic.dark_ritual.mode_value."+(tile.isAssemblyMode()?"assembly":"ritual")),Component.translatable(tile.getStatusKey()),Component.translatable("gui.mekanism_magic.dark_ritual.soul_cost",tile.getSoulCost()),Component.translatable("gui.mekanism_magic.dark_ritual.progress",tile.getConsumedMaterials(),tile.getExperienceTaken())));}
        }.recipeViewerCategories(recipeViewerTypes()));
    }
    @Override protected void addSlots(){super.addSlots();var tile=getTileEntity();for(var child:children())if(child instanceof GuiSlot slot){
        String key=isGuiSlotForInventory(slot,tile.getStructureModuleSlot())?"module":isGuiSlotForInventory(slot,tile.getBookSlot())?"book":isGuiSlotForInventory(slot,tile.getIgniterSlot())?"igniter":isGuiSlotForInventory(slot,tile.getSoulSourceSlot())?"soul_source":isGuiSlotForInventory(slot,tile.getLogicalSlot(24))?"medium_input":isGuiSlotForInventory(slot,tile.getLogicalSlot(25))?"medium_return":null;
        if(key!=null){String role=key;slot.hover(ignored->{var tooltip=new ArrayList<Component>();tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual."+role));if(role.equals("medium_input")||role.equals("medium_return"))tooltip.addAll(mediumDetails());return tooltip;});}
    }}
    private static List<Component> mediumDetails(){return List.of(Component.translatable("gui.mekanism_magic.dark_ritual.medium_forge"),Component.translatable("gui.mekanism_magic.dark_ritual.medium_deep"),Component.translatable("gui.mekanism_magic.dark_ritual.medium_retained"),Component.translatable("gui.mekanism_magic.dark_ritual.material_buckets"));}
}
