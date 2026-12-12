package com.example.mekanismmagic.integration.common.resource;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.BlockCapability;

/** Dependency-free typed port. The optional Astral module supplies native capability adapters. */
public final class LumenResourceCapabilities {
    public static final BlockCapability<LumenResourceHost, Direction> LUMEN = BlockCapability.createSided(
            ResourceLocation.parse("mekanism_magic:lumen"), LumenResourceHost.class);
    private LumenResourceCapabilities() { }
}
