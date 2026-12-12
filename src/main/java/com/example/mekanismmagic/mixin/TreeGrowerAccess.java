package com.example.mekanismmagic.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read-only access to vanilla's real weighted tree selection, not a sapling-name output table. */
@Mixin(TreeGrower.class)
public interface TreeGrowerAccess {
    @Invoker("getConfiguredFeature")
    ResourceKey<ConfiguredFeature<?, ?>> mekanismMagic$feature(RandomSource random, boolean flowers);

    @Invoker("getConfiguredMegaFeature")
    ResourceKey<ConfiguredFeature<?, ?>> mekanismMagic$megaFeature(RandomSource random);
}
