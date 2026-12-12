package com.example.mekanismmagic.integration.malum;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Optional;

/** Integer allocation shared by item, tag and spirit demands. Never greedily spends an overlapping ingredient. */
public final class MalumInputAllocator {
    private MalumInputAllocator() { }

    /** Matches[demand][slot] describes eligibility; the returned counts are total consumption per slot. */
    public static Optional<int[]> allocate(int[] capacities, int[] demands, boolean[][] matches) {
        if (capacities == null || demands == null || matches == null || matches.length != demands.length) {
            throw new IllegalArgumentException("Malformed ingredient allocation");
        }
        long available = 0;
        long required = 0;
        for (int count : capacities) {
            if (count < 0) throw new IllegalArgumentException("Negative inventory capacity");
            available += count;
        }
        for (int demand = 0; demand < demands.length; demand++) {
            if (demands[demand] <= 0 || matches[demand] == null || matches[demand].length != capacities.length) {
                throw new IllegalArgumentException("Malformed ingredient demand");
            }
            required += demands[demand];
        }
        if (required > available || required > Integer.MAX_VALUE) return Optional.empty();
        int source = capacities.length + demands.length;
        int sink = source + 1;
        int[][] residual = new int[sink + 1][sink + 1];
        for (int slot = 0; slot < capacities.length; slot++) {
            residual[source][slot] = capacities[slot];
            for (int demand = 0; demand < demands.length; demand++) {
                if (matches[demand][slot]) residual[slot][capacities.length + demand] = Math.min(capacities[slot], demands[demand]);
            }
        }
        for (int demand = 0; demand < demands.length; demand++) residual[capacities.length + demand][sink] = demands[demand];
        int supplied = 0;
        int[] parent = new int[sink + 1];
        while (supplied < required) {
            Arrays.fill(parent, -1);
            parent[source] = source;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(source);
            while (!queue.isEmpty() && parent[sink] == -1) {
                int current = queue.removeFirst();
                for (int next = 0; next < residual.length; next++) {
                    if (parent[next] == -1 && residual[current][next] > 0) {
                        parent[next] = current;
                        queue.addLast(next);
                    }
                }
            }
            if (parent[sink] == -1) return Optional.empty();
            int amount = (int) required - supplied;
            for (int node = sink; node != source; node = parent[node]) amount = Math.min(amount, residual[parent[node]][node]);
            for (int node = sink; node != source; node = parent[node]) {
                residual[parent[node]][node] -= amount;
                residual[node][parent[node]] += amount;
            }
            supplied += amount;
        }
        int[] use = new int[capacities.length];
        for (int slot = 0; slot < use.length; slot++) use[slot] = capacities[slot] - residual[source][slot];
        return Optional.of(use);
    }
}
