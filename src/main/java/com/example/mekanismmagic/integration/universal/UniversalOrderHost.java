package com.example.mekanismmagic.integration.universal;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/** AE-facing admission operates on a whole recipe, before either item or fluid input is changed. */
public interface UniversalOrderHost {
    UniversalMachineProfile orderProfile();
    UniversalRecipeSelection orderSelection();
    UniversalFluidInventory fluids();
    boolean admitOrder(ResourceLocation id, ResourceLocation branch, List<ItemStack> items, List<FluidStack> liquids, Direction side);
    void rejectOrder(ResourceLocation recipe, String product);
    String rejectedOrder();
}
