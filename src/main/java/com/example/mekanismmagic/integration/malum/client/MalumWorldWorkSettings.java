package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.client.gui.MachineSettingsSections;
import com.example.mekanismmagic.integration.malum.MalumWorldMachineBlockEntity;
import com.example.mekanismmagic.integration.malum.SoulbindingFurnaceBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritCollectorBlockEntity;
import com.example.mekanismmagic.integration.malum.SpiritRiteEngineBlockEntity;
import com.example.mekanismmagic.integration.malum.UnchainedTransmuterBlockEntity;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Optional work controls plug into the existing non-modal 14px settings window. */
public final class MalumWorldWorkSettings implements MachineSettingsSections.Section {
    private static final MalumWorldWorkSettings INSTANCE = new MalumWorldWorkSettings();
    private record Control(String key, int action) { }
    private MalumWorldWorkSettings() { }
    public static void register() { MachineSettingsSections.register(INSTANCE); }
    @Override public String id() { return "malum_world_work"; }
    @Override public Component title() { return Component.translatable("gui.mekanism_magic.settings.work"); }
    @Override public boolean supports(TileEntityMekanism tile) { return !controls(tile).isEmpty(); }
    @Override public int preferredHeight(TileEntityMekanism tile) { return controls(tile).size() * 18 + 2; }
    private static List<Control> controls(TileEntityMekanism tile) {
        if (tile instanceof SoulbindingFurnaceBlockEntity) return List.of(new Control("binding_start", 0), new Control("binding_unbind", 1), new Control("binding_sacrifice", 2), new Control("binding_cancel", 3));
        if (tile instanceof UnchainedTransmuterBlockEntity) return List.of(new Control("transmuter_toggle", 0), new Control("transmuter_mode", 1));
        if (tile instanceof SpiritRiteEngineBlockEntity) return List.of(new Control("rite_imprint", 0), new Control("rite_toggle", 1));
        if (tile instanceof SpiritCollectorBlockEntity) return List.of(new Control("collector_bind", 0), new Control("collector_toggle", 1));
        return List.of();
    }
    @Override public void build(MachineSettingsSections.Context context) {
        int row = 0;
        for (Control control : controls(context.tile())) {
            String key = "gui.mekanism_magic.malum_controls." + control.key();
            var button = new MekanismButton(context.gui(), context.x(), context.y() + 2 + row++ * 18, context.width(), 14,
                    Component.translatable(key), (element, mouseX, mouseY) -> {
                var game = Minecraft.getInstance(); if (game.gameMode == null) return false;
                game.gameMode.handleInventoryButtonClick(context.gui().getMenu().containerId, 60 + control.action()); return true;
            }, null);
            button.setTooltip(Tooltip.create(Component.translatable(key + "_details"))); context.add(button);
        }
    }
}
