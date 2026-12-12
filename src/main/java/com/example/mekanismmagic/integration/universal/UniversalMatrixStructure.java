package com.example.mekanismmagic.integration.universal;

import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Positions and formation rules for the open matrix frame. */
public final class UniversalMatrixStructure {
    public static final int WIDTH = 9;
    public static final int CASING_COUNT = 93;

    private UniversalMatrixStructure() { }

    /** Controller is at the front face centre; its facing points out of the frame. */
    public static List<BlockPos> requiredCasings(BlockPos controller, Direction facing) {
        if (!facing.getAxis().isHorizontal()) return List.of();
        Direction depth = facing.getOpposite();
        Direction right = facing.getClockWise();
        List<BlockPos> positions = new ArrayList<>(CASING_COUNT);
        for (int x = -4; x <= 4; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = 0; z <= 8; z++) {
                    int boundaries = (Math.abs(x) == 4 ? 1 : 0)
                            + (Math.abs(y) == 4 ? 1 : 0)
                            + (z == 0 || z == 8 ? 1 : 0);
                    if (boundaries >= 2 || (x == 0 && y == 0 && z == 4)) {
                        positions.add(controller.relative(right, x).above(y).relative(depth, z));
                    }
                }
            }
        }
        return List.copyOf(positions);
    }

    public static boolean isFormed(Level level, BlockPos controller, Direction facing) {
        return missingCasings(level, controller, facing) == 0;
    }

    /** Returns -1 when any required position is unavailable for inspection. */
    public static int missingCasings(Level level, BlockPos controller, Direction facing) {
        List<BlockPos> positions = requiredCasings(controller, facing);
        if (positions.size() != CASING_COUNT) return -1;
        int missing = 0;
        for (BlockPos position : positions) {
            // Never force-load surrounding chunks merely by checking a machine.
            if (!level.hasChunkAt(position)) return -1;
            if (!level.getBlockState(position).is(MekanismBlocks.STEEL_CASING.get())) {
                missing++;
            }
        }
        return missing;
    }
}
