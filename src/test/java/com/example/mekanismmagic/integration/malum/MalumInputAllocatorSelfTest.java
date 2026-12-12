package com.example.mekanismmagic.integration.malum;

import java.util.Arrays;
import java.util.Random;

/** Counterexamples for overlap, split stacks, missing auxiliary ingredients and accidental double spending. */
public final class MalumInputAllocatorSelfTest {
    public static void main(String[] args) {
        assertMachineGeometry();
        assertAllocation(new int[]{1, 1}, new int[]{1, 1}, new boolean[][]{{true, true}, {true, false}}, true);
        assertAllocation(new int[]{1}, new int[]{1, 1}, new boolean[][]{{true}, {true}}, false);
        assertAllocation(new int[]{3, 5}, new int[]{8}, new boolean[][]{{true, true}}, true);
        assertAllocation(new int[]{3, 4}, new int[]{8}, new boolean[][]{{true, true}}, false);
        assertAllocation(new int[]{64, 64}, new int[]{1, 8}, new boolean[][]{{true, false}, {false, false}}, false);
        assertAllocation(new int[]{0, 0}, new int[]{}, new boolean[][]{}, true);
        Random random = new Random(182);
        for (int trial = 0; trial < 3_000; trial++) {
            int[] capacities = {random.nextInt(4), random.nextInt(4), random.nextInt(4)};
            int[] demands = {random.nextInt(3) + 1, random.nextInt(3) + 1, random.nextInt(3) + 1};
            boolean[][] matches = new boolean[3][3];
            for (boolean[] demand : matches) for (int slot = 0; slot < demand.length; slot++) demand[slot] = random.nextBoolean();
            assertAllocation(capacities, demands, matches, bruteForce(capacities.clone(), demands, matches, 0, 0));
        }
        if (MalumInfusionTiming.cycleTicks(0) != 300 || MalumInfusionTiming.cycleTicks(4) != 540) {
            throw new AssertionError("Chamber timing lost its explicit auxiliary handoff cost");
        }
        System.out.println("Malum allocation: overlap, missing-extra, conservation and 3,000 exhaustive-oracle comparisons passed");
    }

    private static void assertMachineGeometry() {
        if (MalumMachineLayout.progressFraction(0, 300) != 0
                || MalumMachineLayout.progressFraction(150, 300) != 0.5
                || MalumMachineLayout.progressFraction(300, 300) != 1
                || MalumMachineLayout.progressFraction(600, 300) != 1
                || MalumMachineLayout.progressFraction(-1, 300) != 0
                || MalumMachineLayout.progressFraction(1, 0) != 1) {
            throw new AssertionError("Malum progress did not normalize work ticks");
        }
        int[][] slots = new int[18][2];
        slots[0] = new int[]{MalumMachineLayout.PRIMARY_X, MalumMachineLayout.PRIMARY_Y};
        for (int slot = 0; slot < 15; slot++) slots[slot + 1] = new int[]{
                MalumMachineLayout.auxiliaryX(slot), MalumMachineLayout.auxiliaryY(slot)};
        slots[16] = new int[]{MalumMachineLayout.OUTPUT_X, MalumMachineLayout.OUTPUT_Y};
        slots[17] = new int[]{MalumMachineLayout.ENERGY_X, MalumMachineLayout.ENERGY_Y};
        int inventoryCaption = MalumMachineLayout.GRID_HEIGHT - 94;
        for (int first = 0; first < slots.length; first++) {
            int[] a = slots[first];
            // Compare full 18px slot frames, never only the 16px icon areas.
            if (a[0] - 1 < 4 || a[0] + 17 > MalumMachineLayout.GRID_WIDTH - 16
                    || a[1] - 1 < 22 || inventoryCaption - (a[1] + 17) < 4) {
                throw new AssertionError("Malum grid lost its header, shell or inventory clearance");
            }
            for (int second = first + 1; second < slots.length; second++) {
                int[] b = slots[second];
                if (a[0] - 1 < b[0] + 17 && a[0] + 17 > b[0] - 1
                        && a[1] - 1 < b[1] + 17 && a[1] + 17 > b[1] - 1) {
                    throw new AssertionError("Malum menu slot frames overlap");
                }
            }
        }
        int inputRight = MalumMachineLayout.auxiliaryX(4) + 17;
        if (MalumMachineLayout.PROGRESS_X - inputRight < 4
                || MalumMachineLayout.OUTPUT_X - 1 - (MalumMachineLayout.PROGRESS_X + 25) < 4
                || Math.abs((2 * MalumMachineLayout.PROGRESS_Y + 9) - (2 * MalumMachineLayout.OUTPUT_Y + 16)) > 1) {
            throw new AssertionError("Native 25x9 Malum arrow is not centered between full slot frames");
        }
        if (MalumMachineLayout.RUNIC_HEIGHT - 94 - (MalumMachineLayout.RUNIC_AUXILIARY_Y + 18 + 17) < 4
                || MalumMachineLayout.RUNIC_HEIGHT - 94 - (MalumMachineLayout.RUNIC_ENERGY_Y + 17) < 4) {
            throw new AssertionError("Compact runic menu overlaps the inventory caption");
        }
        for (int invalid : new int[]{-1, 15}) {
            try {
                MalumMachineLayout.auxiliaryX(invalid);
                throw new AssertionError("Invalid auxiliary role accepted");
            } catch (IndexOutOfBoundsException expected) { }
        }
    }

    private static void assertAllocation(int[] capacities, int[] demands, boolean[][] matches, boolean expected) {
        int[] original = capacities.clone();
        var result = MalumInputAllocator.allocate(capacities, demands, matches);
        if (result.isPresent() != expected || !Arrays.equals(original, capacities)) throw new AssertionError("Allocation existence/mutation mismatch");
        result.ifPresent(use -> {
            if (Arrays.stream(use).sum() != Arrays.stream(demands).sum()) throw new AssertionError("Allocation did not conserve ingredients");
            for (int slot = 0; slot < use.length; slot++) if (use[slot] < 0 || use[slot] > capacities[slot]) throw new AssertionError("Spent unavailable inventory");
        });
    }

    private static boolean bruteForce(int[] capacities, int[] demands, boolean[][] matches, int demand, int consumed) {
        if (demand == demands.length) return true;
        if (consumed == demands[demand]) return bruteForce(capacities, demands, matches, demand + 1, 0);
        for (int slot = 0; slot < capacities.length; slot++) {
            if (capacities[slot] <= 0 || !matches[demand][slot]) continue;
            capacities[slot]--;
            boolean found = bruteForce(capacities, demands, matches, demand, consumed + 1);
            capacities[slot]++;
            if (found) return true;
        }
        return false;
    }
}
