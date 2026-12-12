package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.container.DockedPanelLayout;
import com.example.mekanismmagic.container.MachineFrameLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** Optional Astral-only pages over the shared 2px case/4px padding/18px complete-slot primitives. */
public final class AstralModuleLayout {
    public static final int TOP = 12, BUTTON_SIZE = 14, MATRIX_COLUMNS = 5;
    private static final int TOOLS_PER_PAGE = 16, NATIVE_TAB_WIDTH = 26, PARKING_X = -4_096;
    private final DockedPanelLayout panel;
    private final List<Placement> placements;
    private final int page, pages;
    private final boolean altar;

    private AstralModuleLayout(DockedPanelLayout panel, List<Placement> placements, int page, int pages, boolean altar) {
        this.panel = panel; this.placements = List.copyOf(placements); this.page = page; this.pages = pages; this.altar = altar;
    }
    public static AstralModuleLayout of(int imageWidth, List<Integer> roles, boolean altar, int requestedPage) {
        if (roles.isEmpty() || new HashSet<>(roles).size() != roles.size() || roles.stream().anyMatch(role -> role < 0))
            throw new IllegalArgumentException("Astral module requires unique real physical roles");
        if (altar && !new HashSet<>(roles).equals(new HashSet<>(altarRoles())))
            throw new IllegalArgumentException("Altar module must expose exactly 24 relays, 10 extras and one focus; no center slot");
        int pages = altar ? 2 : Math.ceilDiv(roles.size(), TOOLS_PER_PAGE);
        int page = Math.clamp(requestedPage, 0, pages - 1);
        List<Integer> current = roles.stream().filter(role -> pageFor(roles, altar, role) == page).toList();
        int columns = altar && page == 0 ? MATRIX_COLUMNS : Math.min(4, current.size());
        int rows = altar && page == 0 ? MATRIX_COLUMNS : Math.ceilDiv(current.size(), columns);
        DockedPanelLayout base = altar
                ? new DockedPanelLayout(imageWidth + DockedPanelLayout.GAP, TOP,
                    MATRIX_COLUMNS * DockedPanelLayout.SLOT + 2 * DockedPanelLayout.PADDING,
                    DockedPanelLayout.HEADER + 2 * DockedPanelLayout.PADDING + rows * DockedPanelLayout.SLOT,
                    DockedPanelLayout.HEADER)
                : DockedPanelLayout.grid(imageWidth, TOP, current.size());
        DockedPanelLayout panel = pages == 1 ? base : new DockedPanelLayout(base.x(), base.y(), base.width(),
                base.height() + BUTTON_SIZE + DockedPanelLayout.PADDING, base.headerHeight());
        List<Placement> positions = new ArrayList<>();
        for (int index = 0; index < roles.size(); index++) {
            int role = roles.get(index), rolePage = pageFor(roles, altar, role), itemX, itemY;
            if (rolePage != page) {
                // Unique parking coordinates keep every real overlay bound to its exact physical slot.
                itemX = PARKING_X - index * DockedPanelLayout.SLOT;
                itemY = panel.y() + panel.headerHeight() + DockedPanelLayout.PADDING + index / MATRIX_COLUMNS * DockedPanelLayout.SLOT + 1;
            } else if (altar && page == 0) {
                int cell = role - 9;
                itemX = panel.x() + DockedPanelLayout.PADDING + cell % MATRIX_COLUMNS * DockedPanelLayout.SLOT + 1;
                itemY = panel.y() + panel.headerHeight() + DockedPanelLayout.PADDING + cell / MATRIX_COLUMNS * DockedPanelLayout.SLOT + 1;
            } else {
                int inPage = current.indexOf(role), rowSize = Math.min(columns, current.size() - inPage / columns * columns);
                itemX = panel.x() + (panel.width() - rowSize * DockedPanelLayout.SLOT) / 2 + inPage % columns * DockedPanelLayout.SLOT + 1;
                itemY = panel.y() + panel.headerHeight() + DockedPanelLayout.PADDING + inPage / columns * DockedPanelLayout.SLOT + 1;
            }
            positions.add(new Placement(role, rolePage, itemX, itemY, rolePage == page));
        }
        return new AstralModuleLayout(panel, positions, page, pages, altar);
    }
    private static int pageFor(List<Integer> roles, boolean altar, int role) { return altar ? isRelay(role) ? 0 : 1 : roles.indexOf(role) / TOOLS_PER_PAGE; }
    public static boolean isRelay(int role) { return role >= 9 && role < 34 && role != 21; }
    public static List<Integer> altarRoles() {
        List<Integer> roles = new ArrayList<>(); for (int role = 9; role < 34; role++) if (role != 21) roles.add(role);
        for (int role = 34; role < 42; role++) roles.add(role); roles.add(56); roles.add(57); roles.add(42); return List.copyOf(roles);
    }
    public DockedPanelLayout panel() { return panel; }
    public int page() { return page; }
    public int pageCount() { return pages; }
    public List<Placement> placements() { return placements; }
    public Placement placement(int logicalRole) { return placements.stream().filter(p -> p.logicalRole == logicalRole).findFirst().orElseThrow(() -> new IllegalArgumentException("Not a physical module role: " + logicalRole)); }
    public int footerY() { return panel.y() + panel.height() - DockedPanelLayout.PADDING - BUTTON_SIZE; }
    public int previousX() { return panel.x() + DockedPanelLayout.PADDING; }
    public int nextX() { return panel.x() + panel.width() - DockedPanelLayout.PADDING - BUTTON_SIZE; }
    public String captionKey() { return altar ? page == 0 ? "gui.mekanism_magic.astral_advanced.relay_matrix" : "gui.mekanism_magic.astral_advanced.auxiliary_module" : "gui.mekanism_magic.astral_advanced.tools_module"; }
    /** Geometry only. The center is empty space, never a ghost or physical inventory slot. */
    public Optional<DockedPanelLayout.Rect> emptyMatrixCenter() {
        return altar && page == 0 ? Optional.of(new DockedPanelLayout.Rect(panel.x() + DockedPanelLayout.PADDING + 2 * DockedPanelLayout.SLOT,
                panel.y() + panel.headerHeight() + DockedPanelLayout.PADDING + 2 * DockedPanelLayout.SLOT, DockedPanelLayout.SLOT, DockedPanelLayout.SLOT)) : Optional.empty();
    }
    public Envelope envelope(int imageWidth, int imageHeight, boolean moduleOpen) {
        int left = MachineFrameLayout.sideTabX(-NATIVE_TAB_WIDTH, imageWidth);
        int right = MachineFrameLayout.sideTabX(imageWidth, imageWidth) + NATIVE_TAB_WIDTH;
        return new Envelope(left, -MachineFrameLayout.CASE_PADDING, moduleOpen ? Math.max(right, panel.x() + panel.width()) : right,
                moduleOpen ? Math.max(imageHeight + MachineFrameLayout.CASE_PADDING, panel.y() + panel.height()) : imageHeight + MachineFrameLayout.CASE_PADDING);
    }
    public record Placement(int logicalRole, int page, int itemX, int itemY, boolean currentPage) { }
    public record Envelope(int left, int top, int right, int bottom) {
        public int width() { return right - left; }
        public int height() { return bottom - top; }
        public int centeredLeft(int viewportWidth) { return Math.floorDiv(viewportWidth - width(), 2) - left; }
        public int centeredTop(int viewportHeight) { return Math.floorDiv(viewportHeight - height(), 2) - top; }
    }
}
