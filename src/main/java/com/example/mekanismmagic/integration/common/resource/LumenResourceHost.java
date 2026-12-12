package com.example.mekanismmagic.integration.common.resource;

import java.util.List;
import mekanism.api.Action;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Transport view over the host's actual typed native lumen inventory, never a second balance.
 * Long arguments are bounded by the native integer handler; SIMULATE is strictly read-only.
 */
public interface LumenResourceHost {
    default List<ResourceLocation> lumenResources() { return LumenResources.IDS; }
    /** Pure structural features: no world lookups, recipe scans, mutations or actual transfer probes. */
    default boolean supportsLumenInput() { return false; }
    default boolean supportsLumenOutput() { return false; }
    long getStoredLumen(ResourceLocation resource);
    long getLumenCapacity(ResourceLocation resource);
    long insertLumen(ResourceLocation resource, long requested, Action action);
    long extractLumen(ResourceLocation resource, long requested, Action action);

    /** Refund only the unaccepted portion of an extraction owned by this caller. */
    default long refundExtractedLumen(ResourceLocation resource, long requested, Action action) { return 0; }
    default boolean canInputLumen(ResourceLocation resource, @Nullable Direction side) { return false; }
    default boolean canOutputLumen(ResourceLocation resource, @Nullable Direction side) { return false; }
}
