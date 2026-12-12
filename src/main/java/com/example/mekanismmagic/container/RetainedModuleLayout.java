package com.example.mekanismmagic.container;

/** Chalk-style retained module geometry, independent of item storage and client rendering. */
public record RetainedModuleLayout(int panelX, int panelY, int width, int height, int columns, int slots, int tabY,
                                   boolean labeled) {
    public static final int SPACING = 18;
    public static final int HEADER = 16;

    public static RetainedModuleLayout of(int imageWidth, int slots, boolean dictionaryNeighbour) {
        int tabY = MachineSidebarLayout.moduleY(dictionaryNeighbour);
        int y = tabY - 2;
        var panel = DockedPanelLayout.grid(imageWidth, y, slots);
        return new RetainedModuleLayout(panel.x(), panel.y(), panel.width(), panel.height(),
                Math.min(4, slots), slots, tabY, false);
    }

    public static RetainedModuleLayout labeled(int imageWidth, int slots, int availableWidth) {
        boolean besideToolbar = availableWidth >= DockedPanelLayout.GAP + 90 + 4;
        int gap = besideToolbar ? DockedPanelLayout.GAP : 4;
        int width = Math.clamp(availableWidth - gap - 4, 44, 104);
        int y = besideToolbar ? 20 : MachineSidebarLayout.moduleY(false);
        return new RetainedModuleLayout(imageWidth + gap, y, width, HEADER + 9 + slots * 20, 1, slots, y, true);
    }

    public DockedPanelLayout panel() { return new DockedPanelLayout(panelX, panelY, width, height, HEADER); }
    public int slotX(int index) { check(index); return labeled ? panelX + 7 : panel().slotX(index, slots); }
    public int slotY(int index) { check(index); return labeled ? panelY + HEADER + 5 + index * 20 : panel().slotY(index, slots); }
    public boolean contains(double x, double y) { return x >= panelX && x < panelX + width && y >= panelY && y < panelY + height; }
    private void check(int index) { if (index < 0 || index >= slots) throw new IndexOutOfBoundsException(index); }
}
