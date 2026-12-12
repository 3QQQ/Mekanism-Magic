package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.container.MachineFrameLayout;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.GuiInsetElement;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.client.gui.element.tab.GuiRedstoneControlTab;
import mekanism.client.gui.element.tab.GuiSortingTab;
import mekanism.client.gui.element.tab.GuiWarningTab;
import net.minecraft.client.renderer.Rect2i;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/** Align the actual Mekanism tabs to the visible edge of the taller workshop casing. */
public final class WorkshopSidebars {
    // GuiElectricMachine and GuiFactory use the vanilla 166-high container. Their three lower controls
    // are positioned relative to that height, including the 3px margin underneath FE and redstone.
    private static final int MEK_PANEL_HEIGHT = 166;
    private final Map<GuiElement, NativeAnchor> nativeAnchors = new WeakHashMap<>();

    private record NativeAnchor(boolean right, int horizontalOffset, int verticalOffset, boolean fromBottom) { }

    void arrange(GuiMekanism<?> gui) {
        int width = gui.getXSize();
        int pad = MachineFrameLayout.CASE_PADDING;
        for (var child : gui.children()) {
            if (!(child instanceof GuiElement tab) || !isExternalTab(tab, width)) continue;
            var anchor = nativeAnchors.computeIfAbsent(tab, widget -> {
                boolean right = widget.getRelativeX() >= width;
                boolean lower = widget instanceof GuiRedstoneControlTab || widget instanceof GuiWarningTab || widget instanceof GuiEnergyTab;
                int y = lower ? MEK_PANEL_HEIGHT - widget.getRelativeBottom() : widget.getRelativeY();
                return new NativeAnchor(right, right ? widget.getRelativeX() - width : widget.getRelativeX(), y, lower);
            });
            int x = anchor.right() ? width + pad + anchor.horizontalOffset() : anchor.horizontalOffset() - pad;
            int y = anchor.fromBottom() ? gui.getYSize() + pad - anchor.verticalOffset() - tab.getHeight() : anchor.verticalOffset() - pad;
            tab.move(x - tab.getRelativeX(), y - tab.getRelativeY());
        }
    }

    public static boolean isExternalTab(GuiElement tab, int width) {
        if (tab.getRelativeX() >= 0 && tab.getRelativeX() < width) return false;
        return tab instanceof GuiInsetElement<?> || tab instanceof GuiEnergyTab || tab instanceof GuiWarningTab || tab instanceof GuiSortingTab;
    }

    /** The optional overlay supplies its own native row. Move its outer origin by exactly the case inset. */
    @Nullable
    public static Rect2i networkPort(GuiMekanism<?> gui, int nativeX, int nativeY) {
        if (!(gui instanceof UniversalWorkbenchScreen<?, ?> bench) || bench.workbench() == null) return null;
        int pad = MachineFrameLayout.CASE_PADDING;
        return new Rect2i(nativeX + pad, nativeY - pad, 26, 26);
    }

    public static Rect2i occupiedBounds(GuiMekanism<?> gui) {
        int pad = MachineFrameLayout.CASE_PADDING;
        int x1 = -pad, x2 = gui.getXSize() + pad;
        for (var child : gui.children()) {
            if (child instanceof GuiElement tab && tab.visible && isExternalTab(tab, gui.getXSize())) {
                x1 = Math.min(x1, tab.getRelativeX());
                x2 = Math.max(x2, tab.getRelativeRight());
            }
        }
        return new Rect2i(gui.getGuiLeft() + x1 - 1, gui.getGuiTop() - pad, x2 - x1 + 2, gui.getYSize() + 2 * pad);
    }
}
