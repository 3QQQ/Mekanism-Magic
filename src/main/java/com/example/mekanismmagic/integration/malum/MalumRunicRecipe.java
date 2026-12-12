package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Optional;

/** Two ordered native runeworking roles; the secondary role may be assembled from split stacks. */
public record MalumRunicRecipe(ResourceLocation id, String signature, MalumInfusionRecipe.Demand primary,
                              MalumInfusionRecipe.Demand secondary, ItemStack output) {
    public static final int DURATION = 20;
    public MalumRunicRecipe { output = output.copy(); }
    @Override public ItemStack output() { return output.copy(); }

    public Optional<List<InputUse>> allocate(ItemStackHandler inventory) {
        if (!primary.accepts(inventory.getStackInSlot(0)) || output.isEmpty() || output.getCount() > output.getMaxStackSize()) return Optional.empty();
        return MalumItemAllocation.allocate(inventory, primary.count(), List.of(secondary));
    }

    public Optional<MachineRecipeResult> prepare(ItemStackHandler inventory) {
        return allocate(inventory).map(uses -> new MachineRecipeResult(id, output, DURATION, uses, -1));
    }
}
