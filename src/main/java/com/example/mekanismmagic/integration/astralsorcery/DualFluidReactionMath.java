package com.example.mekanismmagic.integration.astralsorcery;

import java.util.List;

/** One weighted result and two independent fluid-debit decisions per admitted reaction. */
public final class DualFluidReactionMath {
    private DualFluidReactionMath() { }
    public record Candidate(int weight, float chanceA, float chanceB) { }
    public record Decision(long nextState, int selectedIndex, boolean consumeA, boolean consumeB) { }

    public static Decision choose(long state, List<Candidate> candidates) {
        long total = 0;
        for (Candidate candidate : candidates) {
            if (!Float.isFinite(candidate.chanceA()) || !Float.isFinite(candidate.chanceB())
                    || candidate.chanceA() < 0 || candidate.chanceA() > 1
                    || candidate.chanceB() < 0 || candidate.chanceB() > 1) {
                throw new IllegalArgumentException("Invalid liquid reaction probability");
            }
            total += Math.max(0, candidate.weight());
        }
        if (total <= 0 || total > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid liquid reaction weight total");
        var random = new StarlightCondensationMath.Stream(state);
        int roll = random.nextInt((int) total);
        for (int index = 0; index < candidates.size(); index++) {
            Candidate candidate = candidates.get(index);
            roll -= Math.max(0, candidate.weight());
            if (roll < 0) {
                boolean consumeA = random.nextFloat() < candidate.chanceA();
                boolean consumeB = random.nextFloat() < candidate.chanceB();
                return new Decision(random.state(), index, consumeA, consumeB);
            }
        }
        throw new IllegalStateException("Positive weight total did not select a reaction");
    }
}
