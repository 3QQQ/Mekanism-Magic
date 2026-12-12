package com.example.mekanismmagic.integration.goety;

public final class NecroticFabricationLayout {
    public static final int WIDTH = 194, HEIGHT = 176, ARROW_X = 109, ARROW_Y = 43;
    private NecroticFabricationLayout() { }
    public static int inputX(int i) { if (i < 0 || i >= 5) throw new IndexOutOfBoundsException(i); return 42 + i % 3 * 18; }
    public static int inputY(int i) { if (i < 0 || i >= 5) throw new IndexOutOfBoundsException(i); return 31 + i / 3 * 18; }
}
