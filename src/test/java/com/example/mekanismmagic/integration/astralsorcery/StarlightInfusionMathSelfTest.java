package com.example.mekanismmagic.integration.astralsorcery;

public final class StarlightInfusionMathSelfTest {
    private StarlightInfusionMathSelfTest() { }
    public static void main(String[] args) {
        check(StarlightInfusionMath.chaliceCost(0.01F, false) == 80, "Glass lens native chalice cost");
        check(StarlightInfusionMath.chaliceCost(0.015F, false) == 180, "Infused wood native chalice cost");
        check(StarlightInfusionMath.chaliceCost(0.03F, false) == 690, "Resonating gem native chalice cost");
        check(StarlightInfusionMath.chaliceCost(0.03F, true) == 8280, "Multiple sources multiply chalice cost by 12");
        check(StarlightInfusionMath.rollPool(3L, 0, true).finished(), "Zero probability means no fluid consumption");
        check(StarlightInfusionMath.rollPool(3L, 1, false).fluidCost() == 1000, "Single-source consumption stops after first success");
        check(StarlightInfusionMath.rollPool(3L, 1, true).fluidCost() == 12000, "All twelve sources are charged separately");
        long seed = 11L;
        long cost = 0;
        int successes = 0;
        for (int i = 0; i < 100_000; i++) {
            var attempt = StarlightInfusionMath.rollPool(seed, 0.03F, false);
            seed = attempt.nextState();
            check(attempt.fluidCost() == 0 || attempt.fluidCost() == 1000, "Single-source pool charges whole source blocks");
            if (attempt.finished()) successes++;
            cost += attempt.fluidCost();
        }
        double expected = 1 - Math.pow(0.97, 12);
        check(Math.abs(successes / 100_000D - expected) < 0.005, "Pool success probability must include 12 opportunities");
        check(cost == successes * 1000L, "Failed finish attempts must not consume fluid");
        check(StarlightInfusionMath.rollPool(seed, 0.2F, true).equals(StarlightInfusionMath.rollPool(seed, 0.2F, true)),
                "Persisted random state must reproduce the selected finish cost");
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -0.01F, 1.01F}) {
            rejects(() -> StarlightInfusionMath.chaliceCost(invalid, false));
            rejects(() -> StarlightInfusionMath.rollPool(1L, invalid, true));
        }
        var free = StarlightInfusionMath.rollPool(seed, 0F, true);
        check(free.fluidCost() == 0 && free.nextState() == seed,
                "A zero-cost recipe must not silently consume fluid or random decisions");
        System.out.println("Starlight infusion native charge and probability checks passed");
    }
    private static void rejects(Runnable operation) {
        try { operation.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid infusion probability accepted");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
