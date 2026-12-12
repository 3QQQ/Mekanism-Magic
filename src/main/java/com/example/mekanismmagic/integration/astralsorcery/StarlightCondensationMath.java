package com.example.mekanismmagic.integration.astralsorcery;

/** Astral 2.0.2 lightwell probabilities, with an explicitly persistable random stream. */
public final class StarlightCondensationMath {
    private StarlightCondensationMath() { }

    public static double meanYield(int crystalTiers, float productionMultiplier) {
        if (!Float.isFinite(productionMultiplier) || productionMultiplier <= 0) {
            throw new IllegalArgumentException("Invalid lightwell production multiplier");
        }
        return Math.max(1D, Math.sqrt(Math.max(1, crystalTiers))) * productionMultiplier;
    }

    public static int maximumYield(int crystalTiers, float productionMultiplier) {
        double mean = meanYield(crystalTiers, productionMultiplier);
        if (mean > Integer.MAX_VALUE - 1D) {
            throw new IllegalArgumentException("Lightwell yield exceeds fluid stack range");
        }
        return (int) Math.ceil(mean);
    }

    public static int shatterDenominator(int crystalTiers, float shatterMultiplier) {
        if (!Float.isFinite(shatterMultiplier) || shatterMultiplier < 0) {
            throw new IllegalArgumentException("Invalid lightwell shatter multiplier");
        }
        if (shatterMultiplier == 0) return 0;
        // Keep the upstream float arithmetic; saturate malformed/extreme datapack values
        // instead of allowing its int + 1 expression to overflow a random bound.
        float denominator = 1000F * (Math.max(1, crystalTiers) * (1F / shatterMultiplier));
        return denominator >= Integer.MAX_VALUE - 1F ? Integer.MAX_VALUE : 1 + (int) denominator;
    }

    public static Cycle roll(long state, int crystalTiers, float productionMultiplier,
                             float shatterMultiplier) {
        maximumYield(crystalTiers, productionMultiplier);
        int denominator = shatterDenominator(crystalTiers, shatterMultiplier);
        Stream random = new Stream(state);
        double mean = meanYield(crystalTiers, productionMultiplier);
        int produced = (int) Math.floor(mean);
        if (random.nextFloat() < mean - produced) produced++;
        boolean shatter = denominator > 0 && random.nextInt(denominator) == 0;
        return new Cycle(random.state, produced, shatter);
    }

    public record Cycle(long nextState, int produced, boolean shatter) { }

    /** SplitMix64: the complete stream state is one saved long, with unbiased bounded draws. */
    static final class Stream {
        private long state;
        Stream(long state) { this.state = state; }
        long state() { return state; }
        private long nextLong() {
            long value = (state += 0x9E3779B97F4A7C15L);
            value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
            value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
            return value ^ (value >>> 31);
        }
        float nextFloat() { return (nextLong() >>> 40) * 0x1.0p-24F; }
        int nextInt(int bound) {
            int bits = (int) (nextLong() >>> 33);
            int result = bits % bound;
            while (bits - result + (bound - 1) < 0) {
                bits = (int) (nextLong() >>> 33);
                result = bits % bound;
            }
            return result;
        }
    }
}
