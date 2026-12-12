package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.client.gui.GuiMachineSettingsTab;
import com.example.mekanismmagic.container.MachineFrameLayout;
import com.example.mekanismmagic.integration.universal.client.WorkshopSidebars;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.client.gui.element.tab.GuiRedstoneControlTab;
import mekanism.client.gui.element.tab.GuiSecurityTab;
import mekanism.client.gui.element.tab.GuiWarningTab;
import mekanism.client.gui.element.tab.window.GuiSideConfigurationTab;
import mekanism.client.gui.element.tab.window.GuiTransporterConfigTab;
import mekanism.client.gui.element.tab.window.GuiUpgradeWindowTab;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Measure the actual native machine and factory in this client, then compare distances to their visible case edges. */
record WorkshopMekReference(Map<String, Anchor> tabs, Map<String, List<Integer>> networkTabs, int width, int height) {
    record Anchor(boolean right, int horizontal, int top, int bottom, int width, int height) { }

    private static final List<String> OVERLAYS = List.of("MePatternWindowOverlay", "MeInterfaceWindowOverlay");

    static WorkshopMekReference capture(GuiMekanism<?> gui) {
        var tabs = positions(gui, 0);
        for (var name : List.of("configuration", "transport", "upgrade", "security", "redstone", "warning", "energy")) {
            check(tabs.containsKey(name), "Missing native reference tab " + name);
        }
        var network = new LinkedHashMap<String,List<Integer>>();
        for (var overlay : OVERLAYS) network.put(overlay, overlayBounds(gui, overlay, 0));
        return new WorkshopMekReference(tabs, network, gui.getXSize(), gui.getYSize());
    }

    void verify(GuiMekanism<?> gui) {
        int pad = MachineFrameLayout.CASE_PADDING;
        var jei = DevelopmentMigrationClient.jeiRuntime();
        check(jei != null, "Missing JEI runtime");
        var props = jei.getScreenHelper().getGuiProperties(gui).orElseThrow();
        var sampled = positions(gui, pad);
        check(sampled.keySet().containsAll(List.of("configuration", "transport", "upgrade", "security", "redstone", "warning", "energy")),
                "A standard machine sidebar control is missing");
        for (var entry : sampled.entrySet()) {
            var expected = tabs.get(entry.getKey());
            var actual = entry.getValue();
            boolean bottom = List.of("redstone", "energy", "warning").contains(entry.getKey());
            check(expected != null && actual.right() == expected.right() && actual.horizontal() == expected.horizontal()
                    && actual.width() == expected.width() && actual.height() == expected.height()
                    && (bottom ? actual.bottom() == expected.bottom() : actual.top() == expected.top()),
                    "Native anchor mismatch for " + entry.getKey() + ": expected=" + expected + ", actual=" + actual);
        }
        var visible = gui.children().stream().filter(GuiElement.class::isInstance).map(GuiElement.class::cast)
                .filter(tab -> tab.visible && WorkshopSidebars.isExternalTab(tab, gui.getXSize())).toList();
        for (int i=0; i<visible.size(); i++) {
            var a=visible.get(i);
            check(a.getX()==gui.getGuiLeft()+a.getRelativeX() && a.getY()==gui.getGuiTop()+a.getRelativeY()
                    && a.getX()>=0 && a.getRight()<=gui.width && a.getY()>=0 && a.getBottom()<=gui.height,
                    "Clipped or displaced native hitbox: " + role(a));
            check(props.guiLeft()<=a.getX() && props.guiLeft()+props.guiXSize()>=a.getRight()
                    && props.guiTop()<=a.getY() && props.guiTop()+props.guiYSize()>=a.getBottom(),
                    "JEI omitted a side tab: " + role(a));
            for (int j=0; j<i; j++) {
                var b=visible.get(j);
                check(a.getX()>=b.getRight() || b.getX()>=a.getRight() || a.getY()>=b.getBottom() || b.getY()>=a.getBottom(),
                        "Overlapping tabs: " + role(a) + " and " + role(b));
            }
        }
        check(gui.children().stream().noneMatch(GuiMachineSettingsTab.class::isInstance),
                "Duplicate exterior machine-settings gear");
        check(gui.children().stream().filter(GuiElement.class::isInstance).map(GuiElement.class::cast)
                .filter(e -> e.visible && e.getRelativeX()==gui.getXSize()-34 && e.getRelativeY()==2
                        && e.getWidth()==13 && e.getHeight()==13).count()==1, "Upper-right gear missing");
        for (var overlay : OVERLAYS) {
            var actual = overlayBounds(gui, overlay, pad);
            check(actual.equals(networkTabs.get(overlay)), "ME overlay differs from native bounds: " + overlay + "=" + actual);
        }
    }

    private static Map<String, Anchor> positions(GuiMekanism<?> gui, int pad) {
        var positions = new LinkedHashMap<String,Anchor>();
        for (var child : gui.children()) {
            if (!(child instanceof GuiElement tab) || !WorkshopSidebars.isExternalTab(tab, gui.getXSize())) continue;
            boolean right = tab.getRelativeX()>=gui.getXSize();
            int edge = right ? tab.getRelativeX()-gui.getXSize()-pad : -pad-tab.getRelativeRight();
            positions.put(role(tab), new Anchor(right,edge,tab.getRelativeY()+pad,
                    gui.getYSize()+pad-tab.getRelativeBottom(),tab.getWidth(),tab.getHeight()));
        }
        return positions;
    }

    private static String role(GuiElement tab) {
        if (tab instanceof GuiSideConfigurationTab<?>) return "configuration";
        if (tab instanceof GuiTransporterConfigTab<?>) return "transport";
        if (tab instanceof GuiUpgradeWindowTab) return "upgrade";
        if (tab instanceof GuiSecurityTab) return "security";
        if (tab instanceof GuiRedstoneControlTab) return "redstone";
        if (tab instanceof GuiWarningTab) return "warning";
        if (tab instanceof GuiEnergyTab) return "energy";
        return tab.getClass().getName();
    }

    private static List<Integer> overlayBounds(GuiMekanism<?> gui, String owner, int pad) {
        try {
            var type = Class.forName("com.beipuo.mekenergistics.client.overlay." + owner);
            var method = type.getDeclaredMethod("buttonBounds", GuiMekanism.class);
            method.setAccessible(true);
            var box = method.invoke(null, gui);
            int x = read(box, "tabX"), y = read(box, "tabY");
            return List.of(x-gui.getGuiLeft()-gui.getXSize()-pad, y-gui.getGuiTop()+pad,
                    read(box,"buttonX")-x, read(box,"buttonY")-y);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot inspect installed " + owner, error);
        }
    }

    private static int read(Object box, String name) throws ReflectiveOperationException {
        var method = box.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return (Integer) method.invoke(box);
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
