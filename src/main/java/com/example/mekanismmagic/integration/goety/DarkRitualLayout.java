package com.example.mekanismmagic.integration.goety;

public final class DarkRitualLayout {
    public static final int WIDTH = 212, HEIGHT = 208, ARROW_X = 153, ARROW_Y = 47;
    public static final int ACTIVATION_X = 149, ACTIVATION_Y = 27;
    private DarkRitualLayout() { }
    public static int materialX(int i) { if (i < 0 || i >= 12) throw new IndexOutOfBoundsException(i); return 42 + i % 4 * 18; }
    public static int materialY(int i) { if (i < 0 || i >= 12) throw new IndexOutOfBoundsException(i); return 27 + i / 4 * 18; }
    public static int productX(int i) { if (i < 0 || i >= 4) throw new IndexOutOfBoundsException(i); return 140 + i % 2 * 18; }
    public static int productY(int i) { if (i < 0 || i >= 4) throw new IndexOutOfBoundsException(i); return 71 + i / 2 * 18; }
}
