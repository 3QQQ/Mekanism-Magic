package com.example.mekanismmagic.integration.astralsorcery;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Addon event, not an impersonation of an original event requiring an original tile. */
public final class AstralAdvancedMachineEvent extends Event implements ICancellableEvent {
    private final AstralAdvancedMachineBlockEntity machine;
    private final ResourceLocation recipe;
    public AstralAdvancedMachineEvent(AstralAdvancedMachineBlockEntity machine, ResourceLocation recipe) {
        this.machine = machine; this.recipe = recipe;
    }
    public AstralAdvancedMachineBlockEntity getMachine() { return machine; }
    public ResourceLocation getRecipeId() { return recipe; }
}
