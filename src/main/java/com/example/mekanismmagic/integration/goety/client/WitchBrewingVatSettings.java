package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.client.gui.MachineSettingsSections;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatBlockEntity;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatContainer;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

public final class WitchBrewingVatSettings implements MachineSettingsSections.Section {
    private static final WitchBrewingVatSettings INSTANCE = new WitchBrewingVatSettings();
    private WitchBrewingVatSettings() { }
    public static void register() { MachineSettingsSections.register(INSTANCE); }
    @Override public String id() { return "goety_brewing_work"; }
    @Override public Component title() { return Component.translatable("gui.mekanism_magic.settings.work"); }
    @Override public boolean supports(TileEntityMekanism tile) { return tile instanceof WitchBrewingVatBlockEntity; }
    @Override public int preferredHeight(TileEntityMekanism tile) { return 38; }
    @Override public void build(MachineSettingsSections.Context context) {
        context.add(button(context, 2, WitchBrewingVatContainer.STIR, "stir"));
        context.add(button(context, 20, WitchBrewingVatContainer.DISCARD, "discard"));
    }
    private static MekanismButton button(MachineSettingsSections.Context context, int y, int id, String name) {
        var button = new MekanismButton(context.gui(), context.x(), context.y() + y, context.width(), 14,
                Component.translatable("gui.mekanism_magic.witch_vat." + name), (element, x, mouseY) -> {
            var mc = Minecraft.getInstance(); if (mc.gameMode == null) return false;
            mc.gameMode.handleInventoryButtonClick(context.gui().getMenu().containerId, id); return true;
        }, null);
        button.setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic.witch_vat." + name + "_details")));
        return button;
    }
}
