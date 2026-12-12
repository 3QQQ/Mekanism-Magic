package com.example.mekanismmagic.integration.universal;

/** Recipe roles and inventory sizes shared by the server and its menu. */
public enum UniversalMachineProfile {
    CONVERSION(2, UniversalPanelLayout.CONVERSION.height),
    ASSEMBLY(9, UniversalPanelLayout.A2.height),
    RITUAL(16, UniversalPanelLayout.RITUAL.height),
    MATRIX(16, 238);

    private final int inputCount;
    private final int screenHeight;

    UniversalMachineProfile(int inputCount, int screenHeight) {
        this.inputCount = inputCount;
        this.screenHeight = screenHeight;
    }

    public int inputCount() {
        return inputCount;
    }

    public int screenHeight() {
        return screenHeight;
    }

    public UniversalPanelLayout panel() {
        return switch (this) {
            case CONVERSION -> UniversalPanelLayout.CONVERSION;
            case RITUAL -> UniversalPanelLayout.RITUAL;
            case ASSEMBLY, MATRIX -> UniversalPanelLayout.A2;
        };
    }
    public int stockSize() {
        return this == CONVERSION ? panel().inputColumns * panel().inputRows : inputCount;
    }

    public boolean hasRitualSlots() {
        return this == RITUAL || this == MATRIX;
    }

    /** Menu hitboxes and the screen use the same origin and row spacing. */
    public int materialX(int slot) {
        if (this != MATRIX) return panel().input(slot).x() + 1;
        return switch (this) {
            case CONVERSION -> 45 + slot * 19;
            case ASSEMBLY -> 36 + slot % 3 * 19;
            case RITUAL -> 29 + slot % 4 * 18;
            case MATRIX -> 30 + slot % 4 * 18;
        };
    }

    public int materialY(int slot) {
        if (this != MATRIX) return panel().input(slot).y() + 1;
        return switch (this) {
            case CONVERSION -> 30;
            case ASSEMBLY -> 24 + slot / 3 * 19;
            case RITUAL -> 26 + slot / 4 * 18;
            case MATRIX -> 39 + slot / 4 * 20;
        };
    }

    public int resultX() { return this == MATRIX ? 121 : panel().output(0).x() + 1; }
    public int resultY() {
        return this == MATRIX ? 63 : panel().output(0).y() + 1;
    }

    public int progressX() { return this == MATRIX ? 102 : panel().arrow().x(); }
    public int progressY() { return this == MATRIX ? 73 : panel().arrow().y(); }
    public int returnY() { return this == MATRIX ? resultY() + 21 : panel().output(2).y() + 1; }
    public int reserveY() { return screenHeight - 105; }

}
