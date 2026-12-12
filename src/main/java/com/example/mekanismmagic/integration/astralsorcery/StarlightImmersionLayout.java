package com.example.mekanismmagic.integration.astralsorcery;

public final class StarlightImmersionLayout {
    public static final int HEIGHT = 194;
    public static final int ARROW_X = 73, ARROW_Y = 34;
    private StarlightImmersionLayout() { }
    public static int inputX(int slot) { return slot == 0 ? 38 : 38 + (slot - 1) % 2 * 18; }
    public static int inputY(int slot) { return slot == 0 ? 30 : 56 + (slot - 1) / 2 * 18; }
    public static int outputX(int slot) { return 116 + slot % 2 * 18; }
    public static int outputY(int slot) { return 30 + slot / 2 * 18; }
}
