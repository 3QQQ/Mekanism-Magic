package com.example.mekanismmagic.integration.astralsorcery;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Real compact-machine events. They deliberately do not impersonate TileInfuser events. */
public abstract class StarlightInfusionEvent extends Event {
    private final StarlightInfusionChamberBlockEntity machine;
    private final ResourceLocation recipe;
    private final ItemStack input;
    private final ItemStack output;
    protected StarlightInfusionEvent(StarlightInfusionChamberBlockEntity machine, ResourceLocation recipe,
                                     ItemStack input, ItemStack output) {
        this.machine = machine;
        this.recipe = recipe;
        this.input = input.copy();
        this.output = output.copy();
    }
    public StarlightInfusionChamberBlockEntity machine() { return machine; }
    public ResourceLocation recipeId() { return recipe; }
    public ItemStack input() { return input.copy(); }
    public ItemStack output() { return output.copy(); }

    /** Fires before material reservation, FE debit, fluid debit or any random draw. */
    public static final class Start extends StarlightInfusionEvent implements ICancellableEvent {
        public Start(StarlightInfusionChamberBlockEntity machine, ResourceLocation recipe, ItemStack input, ItemStack output) {
            super(machine, recipe, input, output);
        }
    }
    /** Fires once after real resource commitment; output may still be waiting inside the machine. */
    public static final class Complete extends StarlightInfusionEvent {
        private final int fluidConsumed;
        public Complete(StarlightInfusionChamberBlockEntity machine, ResourceLocation recipe,
                        ItemStack input, ItemStack output, int fluidConsumed) {
            super(machine, recipe, input, output);
            this.fluidConsumed = fluidConsumed;
        }
        public int fluidConsumed() { return fluidConsumed; }
    }
}
