package com.example.mekanismmagic.integration.astralsorcery;

import java.util.List;

public final class DualFluidReactionMathSelfTest {
    private DualFluidReactionMathSelfTest() { }
    public static void main(String[] args) {
        var recipes = List.of(new DualFluidReactionMath.Candidate(6, 0, 0),
                new DualFluidReactionMath.Candidate(3, .1F, .1F), new DualFluidReactionMath.Candidate(1, .5F, .5F));
        int[] selected = new int[3];
        int[] debitA = new int[3];
        int[] debitB = new int[3];
        long state = 5;
        for (int i = 0; i < 300_000; i++) {
            var decision = DualFluidReactionMath.choose(state, recipes);
            state = decision.nextState();
            selected[decision.selectedIndex()]++;
            if (decision.consumeA()) debitA[decision.selectedIndex()]++;
            if (decision.consumeB()) debitB[decision.selectedIndex()]++;
        }
        check(Math.abs(selected[0] / 300_000D - .6D) < .005, "Cobblestone weight must be 6/10");
        check(Math.abs(selected[1] / 300_000D - .3D) < .005, "Stone weight must be 3/10");
        check(Math.abs(selected[2] / 300_000D - .1D) < .005, "Obsidian weight must be 1/10");
        check(debitA[0] == 0 && debitB[0] == 0, "Zero-consumption outcome must retain both working fluids");
        check(Math.abs(debitA[1] / (double) selected[1] - .1) < .01
                && Math.abs(debitB[1] / (double) selected[1] - .1) < .01, "Independent stone debit probabilities");
        check(Math.abs(debitA[2] / (double) selected[2] - .5) < .015
                && Math.abs(debitB[2] / (double) selected[2] - .5) < .015, "Independent obsidian debit probabilities");
        var forward = DualFluidReactionMath.choose(5, List.of(new DualFluidReactionMath.Candidate(1, 1, 0)));
        var reverse = DualFluidReactionMath.choose(5, List.of(new DualFluidReactionMath.Candidate(1, 0, 1)));
        check(forward.consumeA() && !forward.consumeB() && !reverse.consumeA() && reverse.consumeB(),
                "Reversing fluid roles must reverse their debit probabilities");
        check(forward.nextState() == reverse.nextState(), "Each outcome makes exactly two debit draws, including endpoints");
        check(DualFluidReactionMath.choose(state, recipes).equals(DualFluidReactionMath.choose(state, recipes)),
                "Saved random stream continuation must be deterministic");
        boolean rejected = false;
        try { DualFluidReactionMath.choose(1, List.of(new DualFluidReactionMath.Candidate(0, 0, 0))); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "Inactive weighted groups must not generate items");
        rejects(() -> DualFluidReactionMath.choose(1, List.of()));
        rejects(() -> DualFluidReactionMath.choose(1, List.of(
                new DualFluidReactionMath.Candidate(Integer.MAX_VALUE, 1, 1),
                new DualFluidReactionMath.Candidate(1, 1, 1))));
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -0.01F, 1.01F}) {
            rejects(() -> DualFluidReactionMath.choose(1, List.of(new DualFluidReactionMath.Candidate(1, invalid, 0))));
            rejects(() -> DualFluidReactionMath.choose(1, List.of(new DualFluidReactionMath.Candidate(1, 0, invalid))));
        }
        for (long continuation = 0; continuation < 1000; continuation++) {
            var single = DualFluidReactionMath.choose(continuation, List.of(
                    new DualFluidReactionMath.Candidate(0, 1, 1),
                    new DualFluidReactionMath.Candidate(1, 1, 1),
                    new DualFluidReactionMath.Candidate(-1, 1, 1)));
            check(single.selectedIndex() == 1 && single.consumeA() && single.consumeB(),
                    "Inactive branches never become an output and unit probability always debits both fluids");
        }
        System.out.println("Dual fluid reaction weights, independent debit and continuation checks passed");
    }
    private static void rejects(Runnable operation) {
        try { operation.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid weighted reaction accepted");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
