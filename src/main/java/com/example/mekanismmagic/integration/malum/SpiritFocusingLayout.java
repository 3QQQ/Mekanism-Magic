package com.example.mekanismmagic.integration.malum;

/** Compact deck; augmentation slots are the real slots in the retained module. */
public final class SpiritFocusingLayout {
    public static final int WIDTH = 194, HEIGHT = 182;
    public static final int IMPETUS_X = 28, IMPETUS_Y = 35;
    public static final int PROGRESS_X = 102, PROGRESS_Y = 39;
    public static final int ENERGY_X = 28, ENERGY_Y = 66;
    public static int spiritX(int index) { return 58 + index % 2 * 18; }
    public static int spiritY(int index) { return 26 + index / 2 * 18; }
    public static int outputX(int index) { return 136 + index % 2 * 18; }
    public static int outputY(int index) { return 26 + index / 2 * 18; }
    public static final int FUEL_X = 58, FUEL_Y = 66;
    private SpiritFocusingLayout() { }
}
