package com.example.mekanismmagic.integration.astralsorcery;

/** Presentation-only coordinates shared by actual native slots, widgets and pure layout checks. */
public final class AstralWorkAreaLayout {
    public static final int WIDTH = 194;
    public static final int COMPLEX_HEIGHT = 194, LUMEN_HEIGHT = 184, MULTI_OUTPUT_HEIGHT = 180, SIMPLE_HEIGHT = 170;
    public static final int COMPLEX_FOOTER_Y = 84, LUMEN_FOOTER_Y = 72, MULTI_OUTPUT_FOOTER_Y = 68, SIMPLE_FOOTER_Y = 58;
    public static final int COMPLEX_ENERGY_Y = 28, LUMEN_ENERGY_Y = 24;
    public static final int COMPLEX_VESSEL_Y = 50, LUMEN_VESSEL_Y = 46, VESSEL_STEP = 22;
    public static final int COMPLEX_GAUGE_X = 104, COMPLEX_GAUGE_Y = 44, COMPLEX_GAUGE_HEIGHT = 36;
    public static final int LUMEN_GAUGE_X = 134, LUMEN_GAUGE_Y = 28, LUMEN_GAUGE_HEIGHT = 52;
    public static final int ARROW_Y = 32, BANK_ARROW_X = 99, SINGLE_ARROW_X = 82, TREE_ARROW_X = 91;

    public static final int INFUSION_INPUT_X = 38, INFUSION_WORKING_X = 64, INFUSION_OUTPUT_X = 118;
    public static final int INFUSION_MATERIAL_Y = 38, INFUSION_VESSEL_Y = 60, INFUSION_REMAINDER_X = 60;
    public static final int INFUSION_ARROW_X = 87, INFUSION_ARROW_Y = 42, INFUSION_GAUGE_X = 140;
    public static final int RECIPE_BUTTON_X = 104, RECIPE_BUTTON_Y = 20, RECIPE_BUTTON_SIZE = 14;

    public static final int DUAL_HEIGHT = 184, DUAL_GAUGE_A_X = 28, DUAL_GAUGE_B_X = 68;
    public static final int DUAL_GAUGE_Y = 26, DUAL_GAUGE_HEIGHT = 54;
    public static final int DUAL_VESSEL_A_X = 48, DUAL_VESSEL_B_X = 88, DUAL_VESSEL_Y = 27, DUAL_REMAINDER_Y = 63;
    public static final int DUAL_OUTPUT_X = 142, DUAL_OUTPUT_Y = 43, DUAL_ARROW_X = 110, DUAL_ARROW_Y = 47;
    public static final int DUAL_RECIPE_X = 110, DUAL_RECIPE_Y = 67;

    private AstralWorkAreaLayout() { }
    public static int mainX(int index) { return 38 + index % 3 * 18; }
    public static int mainY(int index) { return 28 + index / 3 * 18; }
    public static int outputX(int index) { return 134 + index % 2 * 18; }
    public static int outputY(int index) { return 28 + index / 2 * 18; }
    public static int vesselY(boolean lumen, int index) { return (lumen ? LUMEN_VESSEL_Y : COMPLEX_VESSEL_Y) + index * VESSEL_STEP; }
}
