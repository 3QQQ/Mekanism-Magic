package com.example.mekanismmagic.integration.universal;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** The same real resource banks back the machine, magic pipe and AE views. */
public interface UniversalMagicResourceHost {
    int getResource(ResourceLocation resource);
    int getResourceCapacity(ResourceLocation resource);
    boolean acceptsResource(ResourceLocation resource);
    boolean providesResource(ResourceLocation resource);
    int insertResource(ResourceLocation resource, int amount, boolean simulate);
    int extractResource(ResourceLocation resource, int amount, boolean simulate);
    int refundExtractedResource(ResourceLocation resource, int amount);

    default @Nullable ResourceLocation getAuraResource() { return null; }
}
