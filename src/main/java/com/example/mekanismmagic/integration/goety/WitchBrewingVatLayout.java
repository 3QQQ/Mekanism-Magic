package com.example.mekanismmagic.integration.goety;

/** Real slots only; the ordered material sequence is already committed by native-style one-at-a-time feeding. */
public final class WitchBrewingVatLayout {
    public static final int WIDTH = 194, HEIGHT = 184;
    public static final int FEED = 0, TAKE_WITH = 1, WATER_VESSEL = 2, SOUL_SOURCE = 3, FIRST_POLE = 4;
    public static final int PRODUCT = 16, RETURN = 17;
    public static final int FEED_X = 52, FEED_Y = 30, TAKE_X = 80, TAKE_Y = 30;
    public static final int WATER_X = 52, WATER_Y = 68, RETURN_X = 80, RETURN_Y = 68;
    public static final int OUTPUT_X = 146, OUTPUT_Y = 30;
    public static final int ARROW_X = 109, ARROW_Y = 34;
    public static final int ENERGY_X = 8, ENERGY_Y = 28, SOURCE_X = 8, SOURCE_Y = 64;
    private WitchBrewingVatLayout() { }
    public static int poleX(int index) { if (index < 0 || index >= 3) throw new IndexOutOfBoundsException(index); return 108 + 18 * index; }
}
