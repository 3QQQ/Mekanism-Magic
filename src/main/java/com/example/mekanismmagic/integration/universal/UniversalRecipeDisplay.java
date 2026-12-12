package com.example.mekanismmagic.integration.universal;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;
import java.util.Map;

/** Detached recipe-viewer data for synced native recipes and machine resource exchanges. */
public record UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile,
                                     List<Slot> slots, ItemStack output, int duration,
                                     Map<ResourceLocation, Integer> resourceCosts,
                                     Map<ResourceLocation, Integer> resourceOutputs,
                                     boolean matrixCompatible, List<Integer> supportedForgeTiers, int targetForgeTier,
                                     List<FluidStack> fluidInputs, FluidStack fluidOutput, boolean dynamic, ItemStack byproduct) {
    public UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile, List<Slot> slots,
                                  ItemStack output, int duration, Map<ResourceLocation, Integer> resourceCosts,
                                  Map<ResourceLocation, Integer> resourceOutputs,
                                  boolean matrixCompatible, List<Integer> supportedForgeTiers, int targetForgeTier,
                                  List<FluidStack> fluidInputs, FluidStack fluidOutput, boolean dynamic) {
        this(id, profile, slots, output, duration, resourceCosts, resourceOutputs, matrixCompatible,
                supportedForgeTiers, targetForgeTier, fluidInputs, fluidOutput, dynamic, ItemStack.EMPTY);
    }


    public UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile, List<Slot> slots,
                                  ItemStack output, int duration, Map<ResourceLocation, Integer> resourceCosts,
                                  Map<ResourceLocation, Integer> resourceOutputs, boolean matrixCompatible,
                                  List<Integer> supportedForgeTiers, int targetForgeTier,
                                  List<FluidStack> fluidInputs, FluidStack fluidOutput) {
        this(id, profile, slots, output, duration, resourceCosts, resourceOutputs, matrixCompatible,
                supportedForgeTiers, targetForgeTier, fluidInputs, fluidOutput, false);
    }


    public UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile, List<Slot> slots,
                                  ItemStack output, int duration, Map<ResourceLocation, Integer> resourceCosts,
                                  Map<ResourceLocation, Integer> resourceOutputs,
                                  boolean matrixCompatible, List<Integer> supportedForgeTiers, int targetForgeTier) {
        this(id, profile, slots, output, duration, resourceCosts, resourceOutputs, matrixCompatible,
                supportedForgeTiers, targetForgeTier, List.of(), FluidStack.EMPTY);
    }


    public UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile, List<Slot> slots,
                                  ItemStack output, int duration, Map<ResourceLocation, Integer> resourceCosts,
                                  Map<ResourceLocation, Integer> resourceOutputs) {
        this(id, profile, slots, output, duration, resourceCosts, resourceOutputs, true, List.of(), 0);
    }

    public UniversalRecipeDisplay(ResourceLocation id, UniversalMachineProfile profile, List<Slot> slots,
                                  ItemStack output, int duration, Map<ResourceLocation, Integer> resourceCosts,
                                  Map<ResourceLocation, Integer> resourceOutputs, boolean matrixCompatible) {
        this(id, profile, slots, output, duration, resourceCosts, resourceOutputs, matrixCompatible, List.of(), 0);
    }

    public UniversalRecipeDisplay {
        slots = List.copyOf(slots);
        output = output.copy();
        byproduct = byproduct.copy();
        resourceCosts = Map.copyOf(resourceCosts);
        resourceOutputs = Map.copyOf(resourceOutputs);
        supportedForgeTiers = List.copyOf(supportedForgeTiers);
        fluidInputs = fluidInputs.stream().map(FluidStack::copy).toList();
        fluidOutput = fluidOutput.copy();
    }

    @Override
    public ItemStack output() {
        return output.copy();
    }

    @Override public ItemStack byproduct() { return byproduct.copy(); }

    @Override public List<FluidStack> fluidInputs() { return fluidInputs.stream().map(FluidStack::copy).toList(); }
    @Override public FluidStack fluidOutput() { return fluidOutput.copy(); }

    private static boolean sameFluid(FluidStack first, FluidStack second) {
        return first.getAmount() == second.getAmount() && FluidStack.isSameFluidSameComponents(first, second);
    }

    /** Keep unchanged JEI rows across reloads without depending on ItemStack reference equality. */
    public boolean matches(UniversalRecipeDisplay other) {
        if (profile != other.profile || !id.equals(other.id) || duration != other.duration || matrixCompatible != other.matrixCompatible || dynamic != other.dynamic
                || !ItemStack.matches(output, other.output) || !ItemStack.matches(byproduct, other.byproduct)
                || !supportedForgeTiers.equals(other.supportedForgeTiers) || targetForgeTier != other.targetForgeTier
                || !resourceCosts.equals(other.resourceCosts)
                || !resourceOutputs.equals(other.resourceOutputs)
                || !sameFluid(fluidOutput, other.fluidOutput) || fluidInputs.size() != other.fluidInputs.size()
                || slots.size() != other.slots.size()) {
            return false;
        }
        for (int i = 0; i < fluidInputs.size(); i++) {
            if (!sameFluid(fluidInputs.get(i), other.fluidInputs.get(i))) return false;
        }
        for (int index = 0; index < slots.size(); index++) {
            Slot left = slots.get(index);
            Slot right = other.slots.get(index);
            if (left.logicalIndex != right.logicalIndex || left.role != right.role
                    || left.variants.size() != right.variants.size()) {
                return false;
            }
            for (int choice = 0; choice < left.variants.size(); choice++) {
                if (!ItemStack.matches(left.variants.get(choice), right.variants.get(choice))) {
                    return false;
                }
            }
        }
        return true;
    }

    public record Slot(int logicalIndex, Role role, List<ItemStack> variants) {
        public Slot {
            variants = variants.stream().map(ItemStack::copy).toList();
        }

        @Override
        public List<ItemStack> variants() {
            return variants.stream().map(ItemStack::copy).toList();
        }
    }

    public enum Role {
        CONSUMED,
        RETAINED,
        SELECTOR,
        ACTIVATION
    }
}
