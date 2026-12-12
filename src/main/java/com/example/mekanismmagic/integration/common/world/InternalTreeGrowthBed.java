package com.example.mekanismmagic.integration.common.world;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;

import java.util.function.BiConsumer;

/** Explicit non-world nursery contract: the soil is owned internally, never a fake LevelReader. */
public interface InternalTreeGrowthBed extends LevelSimulatedReader {
    void prepareSoil(BiConsumer<BlockPos, BlockState> setter, RandomSource random, BlockPos pos, TreeConfiguration config);
}
