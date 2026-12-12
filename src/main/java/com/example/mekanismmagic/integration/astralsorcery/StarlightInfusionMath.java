package com.example.mekanismmagic.integration.astralsorcery;

import net.minecraft.util.RandomSource;

/** Exact .51 charge policy, independent from native world tiles and fake liquid blocks. */
public final class StarlightInfusionMath {
    /** TileInfuser has four groups of three liquid offsets. */
    public static final int POOL_SOURCES = 12;
    public static final int POOL_WORKING_VOLUME = POOL_SOURCES * 1000;
    private StarlightInfusionMath() { }

    public static int chaliceCost(float chance, boolean multiple) {
        validate(chance);
        int base = Math.round(1000F * chance);
        long amount = (long) base * (int) Math.ceil(base * 0.75F);
        if (multiple) amount *= POOL_SOURCES;
        if (amount > Integer.MAX_VALUE) throw new IllegalArgumentException("Infusion charge exceeds fluid stack range");
        return (int) amount;
    }

    public static PoolAttempt rollPool(long state, float chance, boolean multiple) {
        validate(chance);
        if (chance == 0) return new PoolAttempt(state, 0, true);
        var random = new StarlightCondensationMath.Stream(state);
        int consumed = 0;
        for (int source = 0; source < POOL_SOURCES; source++) {
            if (random.nextFloat() <= chance) {
                consumed++;
                if (!multiple) break;
            }
        }
        return new PoolAttempt(random.state(), consumed * 1000, consumed > 0);
    }

    /** Samples the failed trials and the first successful trial in bounded time. */
    public static PaidPool planPool(RandomSource random, float chance, boolean multiple, int maxDelay) {
        validate(chance);
        if (chance == 0) return new PaidPool(0, 0);
        // The native comparison is inclusive on a 24-bit random float.
        double p = Math.min(1D, (Math.floor(chance * 0x1.0p24) + 1) / 0x1.0p24);
        if (p == 1) return new PaidPool((multiple ? POOL_SOURCES : 1) * 1_000, 0);
        double miss = POOL_SOURCES * Math.log1p(-p);
        int delay = (int) Math.min(Math.max(0, maxDelay), Math.floor(Math.log1p(-random.nextDouble()) / miss));
        if (!multiple) return new PaidPool(1_000, delay);

        double threshold = random.nextDouble() * -Math.expm1(miss);
        double probability = Math.exp(miss);
        for (int n = 1; n < POOL_SOURCES; n++) {
            probability *= (POOL_SOURCES - n + 1) / (double) n * p / (1D - p);
            threshold -= probability;
            if (threshold <= 0) return new PaidPool(n * 1_000, delay);
        }
        return new PaidPool(POOL_SOURCES * 1_000, delay);
    }

    public record PaidPool(int fluidCost, int delay) { }

    private static void validate(float chance) {
        if (!Float.isFinite(chance) || chance < 0 || chance > 1) {
            throw new IllegalArgumentException("Infusion probability must be between zero and one");
        }
    }
    public record PoolAttempt(long nextState, int fluidCost, boolean finished) { }
}
