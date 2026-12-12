package com.example.mekanismmagic.integration.astralsorcery;

/** Probabilistic conservation and continuation checks independent of a running mod registry. */
public final class StarlightCondensationMathSelfTest {
    private StarlightCondensationMathSelfTest() { }

    public static void main(String[] args) {
        check(Math.abs(StarlightCondensationMath.meanYield(9, 0.14F) - 0.42D) < 0.00001,
                "Crystal attributes must scale production by square root of total tiers");
        check(StarlightCondensationMath.maximumYield(0, 0.35F) == 1, "Ordinary catalyst output bound");
        check(StarlightCondensationMath.shatterDenominator(1, 0.15F) == 6667, "Native aquamarine lifetime bound");
        check(StarlightCondensationMath.shatterDenominator(9, 0.15F) == 60001, "Crystal quality extends lifetime");
        check(StarlightCondensationMath.shatterDenominator(5, 0F) == 0, "Datapack unbreakable catalyst");

        long seed = 0x723A5518D3L;
        long produced = 0;
        int shattered = 0;
        for (int i = 0; i < 500_000; i++) {
            var trial = StarlightCondensationMath.roll(seed, 1, 0.35F, 0.15F);
            check(trial.produced() >= 0 && trial.produced() <= 1, "Fractional gain is not a fixed bucket");
            produced += trial.produced();
            if (trial.shatter()) shattered++;
            seed = trial.nextState();
        }
        check(Math.abs(produced / 500_000D - 0.35D) < 0.003D, "Mean native catalyst fluid production");
        check(shattered > 40 && shattered < 120, "Catalyst must wear out at the native probability");

        // Saving a long seed and resuming after arbitrary draw counts must not
        // restart the stream or reselect an already sampled result.
        long saved = seed;
        var direct = StarlightCondensationMath.roll(seed, 4, 1.75F, 0.5F);
        var restored = StarlightCondensationMath.roll(saved, 4, 1.75F, 0.5F);
        check(direct.equals(restored), "Random continuation survives state serialization");
        check(direct.produced() >= 3 && direct.produced() <= 4, "Integer and fractional yield combine");
        for (int i = 0; i < 50; i++) {
            var unbreakable = StarlightCondensationMath.roll(i, 1, 2F, 0F);
            check(unbreakable.produced() == 2 && !unbreakable.shatter(), "No random wear when disabled");
        }
        rejects(() -> StarlightCondensationMath.meanYield(1, Float.NaN));
        rejects(() -> StarlightCondensationMath.meanYield(1, 0F));
        rejects(() -> StarlightCondensationMath.shatterDenominator(1, -1F));
        rejects(() -> StarlightCondensationMath.maximumYield(Integer.MAX_VALUE, Float.MAX_VALUE));
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1F}) {
            rejects(() -> StarlightCondensationMath.maximumYield(1, invalid));
            rejects(() -> StarlightCondensationMath.shatterDenominator(1, invalid));
        }
        check(StarlightCondensationMath.shatterDenominator(Integer.MAX_VALUE, Float.MIN_VALUE) == Integer.MAX_VALUE,
                "Extreme positive catalyst coefficients saturate safely instead of overflowing the random bound");
        System.out.println("Starlight condensation probability and continuation checks passed");
    }

    private static void rejects(Runnable operation) {
        try { operation.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid recipe coefficient accepted");
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
