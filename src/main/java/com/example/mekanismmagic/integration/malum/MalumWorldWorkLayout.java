package com.example.mekanismmagic.integration.malum;

/** Compact work decks. All coordinates locate real item areas inside native 18px slot frames. */
public final class MalumWorldWorkLayout {
    public static final int BINDING_WIDTH = 194, BINDING_HEIGHT = 194;
    public static final int BINDING_IGNITER_X = 8, BINDING_IGNITER_Y = 62;
    public static final int BINDING_SUMMARY_X = 32, BINDING_SUMMARY_Y = 84, BINDING_SUMMARY_WIDTH = 138;
    public static int bindingMaterialX(int index) { return 38 + index % 3 * 18; }
    public static int bindingSpiritX(int index) { return 112 + index % 3 * 18; }
    public static int bindingY(int index) { return 26 + index / 3 * 18; }

    public static final int COLLECTOR_WIDTH = 176, COLLECTOR_HEIGHT = 178;
    public static final int COLLECTOR_SUMMARY_X = 28, COLLECTOR_SUMMARY_Y = 66, COLLECTOR_SUMMARY_WIDTH = 128;
    public static int collectorOutputX(int index) { return index < 5 ? 54 + index * 18 : 63 + (index - 5) * 18; }
    public static int collectorOutputY(int index) { return index < 5 ? 26 : 44; }

    public static final int WELL_WIDTH = 194, WELL_HEIGHT = 176;
    public static final int WELL_FEED_X = 52, WELL_FEED_Y = 34;
    public static final int WELL_PROGRESS_X = 80, WELL_PROGRESS_Y = 38;
    public static final int WELL_SUMMARY_X = 32, WELL_SUMMARY_Y = 66, WELL_SUMMARY_WIDTH = 130;
    public static int wellOutputX(int index) { return 116 + index % 2 * 18; }
    public static int wellOutputY(int index) { return 26 + index / 2 * 18; }

    public static final int RITE_WIDTH = 194, RITE_HEIGHT = 182;
    public static final int RITE_WOOD_X = 44, RITE_WOOD_Y = 58;
    public static final int RITE_SUMMARY_X = 80, RITE_SUMMARY_Y = 60, RITE_SUMMARY_WIDTH = 90;
    public static int riteRuneX(int index) { return 44 + index * 18; }
    public static final int RITE_RUNE_Y = 28;

    public static final int TRANSMUTER_WIDTH = 176, TRANSMUTER_HEIGHT = 172;
    public static final int TRANSMUTER_CATALYST_X = 44, TRANSMUTER_INPUT_X = 72, TRANSMUTER_OUTPUT_X = 132;
    public static final int TRANSMUTER_SLOT_Y = 34;
    public static final int TRANSMUTER_PROGRESS_X = 98, TRANSMUTER_PROGRESS_Y = 38;
    public static final int TRANSMUTER_SUMMARY_X = 32, TRANSMUTER_SUMMARY_Y = 62, TRANSMUTER_SUMMARY_WIDTH = 120;

    private MalumWorldWorkLayout() { }
}
