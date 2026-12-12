package com.example.mekanismmagic.integration.malum;

/** Shared menu/screen geometry; positions describe item areas, not the surrounding 18px frames. */
public final class MalumMachineLayout {
    public static final int GRID_WIDTH = 194;
    public static final int GRID_HEIGHT = 180;
    public static final int PRIMARY_X = 8;
    public static final int PRIMARY_Y = 46;
    public static final int OUTPUT_X = 158;
    public static final int OUTPUT_Y = 46;
    public static final int ENERGY_X = 8;
    public static final int ENERGY_Y = 24;
    public static final int PROGRESS_X = 127;
    public static final int PROGRESS_Y = 50;
    public static final int RUNIC_HEIGHT = 167;
    public static final int RUNIC_PRIMARY_X = 42, RUNIC_PRIMARY_Y = 38;
    public static final int RUNIC_AUXILIARY_X = 64, RUNIC_AUXILIARY_Y = 29;
    public static final int RUNIC_OUTPUT_X = 124, RUNIC_OUTPUT_Y = 38;
    public static final int RUNIC_ENERGY_X = 14, RUNIC_ENERGY_Y = 50;
    public static final int RUNIC_PROGRESS_X = 90, RUNIC_PROGRESS_Y = 42;

    private MalumMachineLayout() { }

    public static int auxiliaryX(int index) {
        checkIndex(index);
        return 33 + index % 5 * 18;
    }

    public static int auxiliaryY(int index) {
        checkIndex(index);
        return 28 + index / 5 * 18;
    }

    public static double progressFraction(int progress, int required) {
        return Math.clamp(progress / (double) Math.max(1, required), 0, 1);
    }

    private static void checkIndex(int index) {
        if (index < 0 || index >= 15) throw new IndexOutOfBoundsException(index);
    }
}
