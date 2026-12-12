package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.gui.MachineSettingsSections;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** All modes extend the existing non-modal 14px-control settings module. */
public final class AstralAdvancedMachineSettings implements MachineSettingsSections.Section {
    private static final AstralAdvancedMachineSettings INSTANCE = new AstralAdvancedMachineSettings();
    private AstralAdvancedMachineSettings() { }
    public static void register() { MachineSettingsSections.register(INSTANCE); }
    @Override public String id() { return "astral_advanced_work"; }
    @Override public Component title() { return Component.translatable("gui.mekanism_magic.settings.work"); }
    @Override public boolean supports(TileEntityMekanism tile) {
        return tile instanceof AstralAdvancedMachineBlockEntity machine && switch (machine.kind().family) {
            case ALTAR, TREE, TRANSMUTATION, COMBINATION, GENERATION, ALCHEMY, CRYSTALLIZATION, CELESTIAL, GEM -> true; default -> false;
        };
    }
    @Override public int preferredHeight(TileEntityMekanism tile) {
        var family = ((AstralAdvancedMachineBlockEntity)tile).kind().family;
        if (family == AstralAdvancedMachineKind.Family.TREE) return 56;
        return family == AstralAdvancedMachineKind.Family.CELESTIAL || family == AstralAdvancedMachineKind.Family.GEM
                || family == AstralAdvancedMachineKind.Family.CRYSTALLIZATION || family == AstralAdvancedMachineKind.Family.ALTAR
                || family == AstralAdvancedMachineKind.Family.TREE ? 38 : 20;
    }
    @Override public void build(MachineSettingsSections.Context context) {
        var tile = (AstralAdvancedMachineBlockEntity)context.tile();
        if (tile.kind().family == AstralAdvancedMachineKind.Family.ALTAR || tile.kind().family == AstralAdvancedMachineKind.Family.TREE) {
            context.add(button(context, 2, AstralAdvancedMachineContainer.START, "start"));
            context.add(button(context, 20, AstralAdvancedMachineContainer.STOP, "stop"));
        }
        if (tile.kind().family == AstralAdvancedMachineKind.Family.TREE || tile.kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION
                || tile.kind().family == AstralAdvancedMachineKind.Family.COMBINATION) {
            var mode = button(context, tile.kind().family == AstralAdvancedMachineKind.Family.TREE ? 38 : 2, AstralAdvancedMachineContainer.MODE, "mode");
            if (tile.kind().family != AstralAdvancedMachineKind.Family.TREE)
                mode.setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic.astral_advanced.focal_mode_description")));
            context.add(mode);
        }
        if (tile.kind().producesLumen()) context.add(button(context, 2, AstralAdvancedMachineContainer.NEXT_LUMEN, "next_lumen"));
        if (tile.kind().family == AstralAdvancedMachineKind.Family.CELESTIAL || tile.kind().family == AstralAdvancedMachineKind.Family.GEM
                || tile.kind().family == AstralAdvancedMachineKind.Family.CRYSTALLIZATION) {
            context.add(button(context, 2, AstralAdvancedMachineContainer.AUTO_HARVEST, "harvest_mode"));
            context.add(button(context, 20, AstralAdvancedMachineContainer.HARVEST, "harvest"));
        }
    }
    private static MekanismButton button(MachineSettingsSections.Context context, int y, int command, String name) {
        var button = new MekanismButton(context.gui(), context.x(), context.y() + y, context.width(), 14,
                Component.translatable("gui.mekanism_magic.astral_advanced." + name), (element, x, mouseY) -> {
                    var mc = Minecraft.getInstance(); if (mc.gameMode == null) return false;
                    mc.gameMode.handleInventoryButtonClick(context.gui().getMenu().containerId, command); return true;
                }, null);
        button.setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic.astral_advanced." + name + "_description"))); return button;
    }
}
