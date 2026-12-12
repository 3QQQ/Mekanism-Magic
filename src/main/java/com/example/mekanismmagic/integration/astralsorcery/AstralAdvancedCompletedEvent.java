package com.example.mekanismmagic.integration.astralsorcery;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/** An already-paid addon result. A defensive receipt cannot mutate or re-roll machine inventory. */
public final class AstralAdvancedCompletedEvent extends Event {
    private final AstralAdvancedMachineBlockEntity machine;
    private final ResourceLocation recipe;
    private final CompoundTag receipt;
    public AstralAdvancedCompletedEvent(AstralAdvancedMachineBlockEntity machine, ResourceLocation recipe, CompoundTag receipt) {
        this.machine = machine; this.recipe = recipe; this.receipt = receipt.copy();
    }
    public AstralAdvancedMachineBlockEntity getMachine() { return machine; }
    public ResourceLocation getRecipeId() { return recipe; }
    public CompoundTag getReceipt() { return receipt.copy(); }
}
