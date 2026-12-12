package com.example.mekanismmagic.integration.malum;

/** Standalone chamber balance: a complete cold altar threshold plus its extra-ingredient handoff intervals. */
public final class MalumInfusionTiming {
    public static final int COLD_THRESHOLD = 300;
    public static final int EXTRA_HANDOFF = 60;

    private MalumInfusionTiming() { }

    /** This is deliberately a chamber cycle, not a claim that an accelerated/warm native altar has this duration. */
    public static int cycleTicks(int extraIngredientTypes) {
        if (extraIngredientTypes < 0 || extraIngredientTypes > 15) throw new IllegalArgumentException("Unsupported extra ingredient count");
        return COLD_THRESHOLD + EXTRA_HANDOFF * extraIngredientTypes;
    }
}
