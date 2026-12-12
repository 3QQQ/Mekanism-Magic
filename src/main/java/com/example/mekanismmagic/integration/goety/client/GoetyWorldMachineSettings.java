package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MachineSettingsSections;
import com.example.mekanismmagic.integration.goety.DarkRitualMatrixBlockEntity;
import com.example.mekanismmagic.integration.goety.DarkRitualMatrixContainer;
import com.example.mekanismmagic.integration.goety.PulverizationActuatorBlockEntity;
import com.example.mekanismmagic.integration.goety.PulverizationActuatorContainer;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** All new operational controls live in the existing nonmodal settings window. */
public final class GoetyWorldMachineSettings implements MachineSettingsSections.Section {
    private static final GoetyWorldMachineSettings INSTANCE=new GoetyWorldMachineSettings();
    private GoetyWorldMachineSettings(){ }
    public static void register(){MachineSettingsSections.register(INSTANCE);}
    @Override public String id(){return "goety_world_machine_work";}
    @Override public Component title(){return Component.translatable("gui.mekanism_magic.settings.work");}
    @Override public boolean supports(TileEntityMekanism tile){return tile instanceof DarkRitualMatrixBlockEntity||tile instanceof PulverizationActuatorBlockEntity;}
    @Override public int preferredHeight(TileEntityMekanism tile){return tile instanceof DarkRitualMatrixBlockEntity?90:36;}
    @Override public void build(MachineSettingsSections.Context context){
        if(context.tile() instanceof PulverizationActuatorBlockEntity){
            var actuator=(PulverizationActuatorBlockEntity)context.tile();context.add(button(context,0,2,context.width(),PulverizationActuatorContainer.TOGGLE,"pulverization.toggle",()->Component.translatable("gui.mekanism_magic.pulverization.toggle.value",Component.translatable(actuator.isEnabled()?"gui.mekanism_magic.settings.on":"gui.mekanism_magic.settings.off"))));
            context.add(button(context,0,20,context.width(),PulverizationActuatorContainer.MODE,"pulverization.mode",()->Component.translatable("gui.mekanism_magic.pulverization.mode_value",Component.translatable("gui.mekanism_magic.pulverization.mode."+(actuator.isInternalMode()?"internal":"world")))));return;
        }
        int half=(context.width()-4)/2;
        context.add(button(context,0,2,half,DarkRitualMatrixContainer.START,"dark_ritual.start",null));
        context.add(button(context,half+4,2,context.width()-half-4,DarkRitualMatrixContainer.CANCEL,"dark_ritual.cancel",null));
        var tile=(DarkRitualMatrixBlockEntity)context.tile();
        context.add(button(context,0,20,context.width(),DarkRitualMatrixContainer.MODE,"dark_ritual.mode",()->Component.translatable("gui.mekanism_magic.dark_ritual.mode_value."+(tile.isAssemblyMode()?"assembly":"ritual"))));
        context.add(button(context,0,38,half,DarkRitualMatrixContainer.PREVIOUS,"dark_ritual.previous_profile",()->Component.translatable("gui.mekanism_magic.dark_ritual.previous_profile",Component.translatable("gui.mekanism_magic.dark_ritual.profile."+tile.getSelectedProfile().id()))));
        context.add(button(context,half+4,38,context.width()-half-4,DarkRitualMatrixContainer.NEXT,"dark_ritual.next_profile",()->Component.translatable("gui.mekanism_magic.dark_ritual.next_profile",Component.translatable("gui.mekanism_magic.dark_ritual.profile."+tile.getSelectedProfile().id()))));
        context.add(button(context,0,56,half,DarkRitualMatrixContainer.LIGHT,"dark_ritual.light",null));
        context.add(button(context,half+4,56,context.width()-half-4,DarkRitualMatrixContainer.BIND,"dark_ritual.bind",null));
        context.add(button(context,0,74,context.width(),DarkRitualMatrixContainer.AUTO,"dark_ritual.auto",()->Component.translatable("gui.mekanism_magic.dark_ritual.auto_value",Component.translatable(tile.isAutomaticCraftingEnabled()?"gui.mekanism_magic.settings.on":"gui.mekanism_magic.settings.off"))));
    }
    private static MekanismButton button(MachineSettingsSections.Context context,int x,int y,int width,int id,String key,java.util.function.Supplier<Component> dynamic){
        var button=new MekanismButton(context.gui(),context.x()+x,context.y()+y,width,14,Component.translatable("gui.mekanism_magic."+key),(element,mx,my)->{
            var mc=Minecraft.getInstance();if(mc.gameMode==null)return false;mc.gameMode.handleInventoryButtonClick(context.gui().getMenu().containerId,id);return true;
        },null){@Override public void tick(){
            super.tick();if(dynamic!=null)setMessage(dynamic.get());
        }};
        button.setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic."+key+"_details")));return button;
    }
}
