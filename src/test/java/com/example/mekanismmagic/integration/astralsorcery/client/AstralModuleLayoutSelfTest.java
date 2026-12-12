package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.container.DockedPanelLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Pure geometry; actual native slot identities and mouse event chains are checked by the real client suite. */
public final class AstralModuleLayoutSelfTest {
    private AstralModuleLayoutSelfTest() { }
    public static void main(String[] args) {
        int cases = 0;
        for (int width = 176; width <= 608; width += 2) {
            for (int page = 0; page < 2; page++) { altar(width, page); cases++; }
            for (int count = 1; count <= 16; count++) { tools(width, count); cases++; }
        }
        centering(); invalidRoles();
        System.out.println("AstralModuleLayoutSelfTest: " + cases + " exact five-by-five/empty-center, 24+11 paged roles, compact tools, native rims and centered envelopes passed");
    }
    private static void altar(int width, int page) {
        var layout = AstralModuleLayout.of(width, AstralModuleLayout.altarRoles(), true, page);
        var panel = layout.panel(); frame(panel);
        require(panel.width() == 98 && panel.height() == (page == 0 ? 132 : 96), "Altar pages lost their compact fixed width or content-sized heights");
        require(layout.pageCount() == 2 && layout.placements().size() == 35, "Physical module roles were omitted or duplicated");
        var visible = layout.placements().stream().filter(AstralModuleLayout.Placement::currentPage).toList();
        require(visible.size() == (page == 0 ? 24 : 11), "Current page does not expose its exact physical role set");
        var coordinates = new HashSet<String>();
        for (var placement : layout.placements()) {
            require(coordinates.add(placement.itemX() + "," + placement.itemY()), "Native overlay bindings share coordinates");
            require(placement.page() == (AstralModuleLayout.isRelay(placement.logicalRole()) ? 0 : 1), "Relay/auxiliary role crossed pages");
            if (!placement.currentPage()) { require(!panel.contains(placement.itemX(), placement.itemY()), "Inactive page occupied the visible slot layer"); continue; }
            slotInside(panel, placement.itemX(), placement.itemY());
            require(placement.itemY() + 17 <= layout.footerY() - DockedPanelLayout.PADDING, "Actual 18px slot frame overlaps footer");
            if (page == 0) {
                int cell = placement.logicalRole() - 9;
                require(placement.itemX() == panel.x() + 5 + cell % 5 * 18 && placement.itemY() == panel.y() + 21 + cell / 5 * 18,
                        "Native 5x5 relay position was flattened or recentered around the missing center");
            }
        }
        require(layout.footerY() + 14 == panel.y() + panel.height() - 4, "Footer stopped using a 14px control and shared 4px bottom inset");
        require(layout.previousX() - panel.x() == 4 && panel.x() + panel.width() - (layout.nextX() + 14) == 4, "Navigation side insets differ");
        if (page == 0) {
            var center = layout.emptyMatrixCenter().orElseThrow();
            require(center.width() == 18 && center.height() == 18 && visible.stream().noneMatch(p -> centerContains(center, p.itemX(), p.itemY())), "Native center became an actual or ghost slot");
        } else {
            require(layout.emptyMatrixCenter().isEmpty(), "Auxiliary page exposes a fictitious relay center");
            for (int row = 0; row < 3; row++) {
                var first = visible.get(row * 4); var last = visible.get(Math.min(visible.size() - 1, row * 4 + 3));
                require(first.itemX() - 1 - panel.x() == panel.x() + panel.width() - (last.itemX() + 17), "Auxiliary partial/full rows are not centered by complete frames");
            }
        }
        boolean centerRejected = false; try { layout.placement(21); } catch (IllegalArgumentException expected) { centerRejected = true; }
        require(centerRejected, "A caller can request a center inventory role");
    }
    private static void tools(int width, int count) {
        var roles = java.util.stream.IntStream.range(100, 100 + count).boxed().toList();
        var layout = AstralModuleLayout.of(width, roles, false, 0); var shared = DockedPanelLayout.grid(width, AstralModuleLayout.TOP, count);
        require(layout.panel().equals(shared) && layout.pageCount() == 1, "Compact tools diverged from shared sidebar geometry or added a useless page footer");
        frame(shared);
        for (int i = 0; i < count; i++) {
            var position = layout.placement(roles.get(i));
            require(position.currentPage() && position.itemX() == shared.slotX(i, count) && position.itemY() == shared.slotY(i, count), "Tool slot no longer uses the exact shared 18px grid");
            slotInside(shared, position.itemX(), position.itemY());
        }
    }
    private static void centering() {
        for (int viewportWidth : new int[]{426, 640, 960}) for (int viewportHeight : new int[]{240, 300, 450}) {
            int closed = (viewportWidth - 194) / 2;
            for (int page = 0; page < 2; page++) {
                var layout = AstralModuleLayout.of(194, AstralModuleLayout.altarRoles(), true, page);
                var envelope = layout.envelope(194, 194, true); int left = envelope.centeredLeft(viewportWidth), top = envelope.centeredTop(viewportHeight);
                require(left + envelope.left() >= 0 && left + envelope.right() <= viewportWidth && top + envelope.top() >= 0 && top + envelope.bottom() <= viewportHeight, "Scale-2/3 envelope clips the native tabs, padded machine or actual module");
                require(Math.abs(left + envelope.left() - (viewportWidth - left - envelope.right())) <= 1, "Main GUI and sidebar were not centered together");
                for (int repeat = 0; repeat < 100; repeat++) {
                    require(layout.envelope(194, 194, false).centeredLeft(viewportWidth) == closed
                                    && layout.envelope(194, 194, true).centeredLeft(viewportWidth) == left,
                            "Repeated module open/close accumulated origin offsets");
                }
            }
        }
    }
    private static void invalidRoles() {
        var missing = new ArrayList<>(AstralModuleLayout.altarRoles()); missing.removeFirst(); rejects(missing, true);
        var ghost = new ArrayList<>(AstralModuleLayout.altarRoles()); ghost.add(21); rejects(ghost, true);
        rejects(List.of(42, 42), false); rejects(List.of(), false);
        boolean sharedRejects = false; try { DockedPanelLayout.grid(194, 12, 17); } catch (IllegalArgumentException expected) { sharedRejects = true; }
        require(sharedRejects, "Astral matrix silently expanded the existing retained-module sixteen-slot limit");
    }
    private static void rejects(List<Integer> roles, boolean altar) {
        boolean rejected = false; try { AstralModuleLayout.of(194, roles, altar, 0); } catch (IllegalArgumentException expected) { rejected = true; }
        require(rejected, "Invalid physical role set was accepted");
    }
    private static void frame(DockedPanelLayout panel) {
        var inner = panel.interior();
        require(inner.x() - panel.x() == 2 && inner.y() - panel.y() == 2 && panel.x() + panel.width() - inner.right() == 2 && panel.y() + panel.height() - inner.bottom() == 2, "Sidebar no longer has a uniform 2px rim");
    }
    private static void slotInside(DockedPanelLayout panel, int x, int y) {
        require(x - 1 >= panel.x() + 4 && x + 17 <= panel.x() + panel.width() - 4 && y - 1 >= panel.y() + panel.headerHeight() + 4 && y + 17 <= panel.y() + panel.height() - 4, "Complete native slot frame violates shared content insets");
    }
    private static boolean centerContains(DockedPanelLayout.Rect center, int x, int y) { return x >= center.x() && x < center.right() && y >= center.y() && y < center.bottom(); }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
