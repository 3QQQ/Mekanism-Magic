package com.example.mekanismmagic.mixin;

import com.example.mekanismmagic.integration.common.world.InternalTreeGrowthBed;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiConsumer;

/** NeoForge's world-only onTreeGrow cast must not run against an explicitly internal growth bed. */
@Mixin(TrunkPlacer.class)
public abstract class InternalTreeSoilMixin {
    @Inject(method = "setDirtAt", at = @At("HEAD"), cancellable = true)
    private static void mekanismMagic$internalSoil(LevelSimulatedReader reader, BiConsumer<BlockPos, BlockState> setter,
                                                  RandomSource random, BlockPos pos, TreeConfiguration config, CallbackInfo callback) {
        if (reader instanceof InternalTreeGrowthBed bed) {
            bed.prepareSoil(setter, random, pos, config);
            callback.cancel();
        }
    }
}
