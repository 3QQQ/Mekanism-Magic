package com.example.mekanismmagic.integration.goety;

/** Four independent work cells are an addon design choice, not the original block's 64 slots. */
public final class GrimInfusionLayout {
    public static final int LANES = 4;
    public static final int WIDTH = 194;
    public static final int HEIGHT = 169;
    public static final int ENERGY_X = 8;
    public static final int ENERGY_Y = 43;
    public static final int OUTPUT_LOGICAL_START = 16;

    private GrimInfusionLayout() { }

    public static int inputX(int lane) { checkLane(lane); return 29 + lane % 2 * 82; }
    public static int outputX(int lane) { checkLane(lane); return 79 + lane % 2 * 82; }
    public static int slotY(int lane) { checkLane(lane); return 22 + lane / 2 * 33; }
    public static int arrowX(int lane) { return inputX(lane) + 20; }
    public static int arrowY(int lane) { return slotY(lane) + 4; }
    public static int outputLogicalIndex(int lane) { checkLane(lane); return OUTPUT_LOGICAL_START + lane; }
    public static int laneAt(int first, int offset) {
        checkLane(first); checkLane(offset);
        return (first + offset) % LANES;
    }
    public static void checkLane(int lane) {
        if (lane < 0 || lane >= LANES) throw new IndexOutOfBoundsException("Grim infusion lane " + lane);
    }
}
