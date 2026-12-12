package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Owned recipe description; the result resolver always receives the real component-bearing primary item. */
public final class MalumInfusionRecipe {
    public record Demand(Ingredient displayIngredient, int count, Predicate<ItemStack> predicate) {
        public Demand {
            if (displayIngredient == null || predicate == null || count <= 0) throw new IllegalArgumentException("Invalid Malum demand");
        }
        public boolean accepts(ItemStack stack) { return !stack.isEmpty() && predicate.test(stack); }
        public List<ItemStack> examples() {
            return Arrays.stream(displayIngredient.getItems()).filter(stack -> !stack.isEmpty()).map(stack -> stack.copyWithCount(count)).toList();
        }
    }

    @FunctionalInterface
    public interface OutputResolver {
        ItemStack resolve(ServerLevel level, ItemStack actualPrimary);
    }

    private final ResourceLocation id;
    private final String signature;
    private final Demand primary;
    private final List<Demand> extras;
    private final List<Demand> spirits;
    private final ItemStack displayOutput;
    private final boolean carriesComponents;
    private final OutputResolver resolver;

    public MalumInfusionRecipe(ResourceLocation id, String signature, Demand primary, List<Demand> extras,
                              List<Demand> spirits, ItemStack displayOutput, boolean carriesComponents, OutputResolver resolver) {
        this.id = id;
        this.signature = signature;
        this.primary = primary;
        this.extras = List.copyOf(extras);
        this.spirits = List.copyOf(spirits);
        this.displayOutput = displayOutput.copy();
        this.carriesComponents = carriesComponents;
        this.resolver = resolver;
        if (this.extras.size() + this.spirits.size() > 15 || displayOutput.isEmpty()) throw new IllegalArgumentException("Unsupported infusion layout: " + id);
    }

    public ResourceLocation id() { return id; }
    public String signature() { return signature; }
    public Demand primary() { return primary; }
    public List<Demand> extras() { return extras; }
    public List<Demand> spirits() { return spirits; }
    public ItemStack displayOutput() { return displayOutput.copy(); }
    public boolean carriesComponents() { return carriesComponents; }
    public int duration() { return MalumInfusionTiming.cycleTicks(extras.size()); }

    public boolean acceptsAuxiliary(ItemStack stack) {
        return extras.stream().anyMatch(demand -> demand.accepts(stack)) || spirits.stream().anyMatch(demand -> demand.accepts(stack));
    }

    public Optional<List<InputUse>> allocate(ItemStackHandler inventory) {
        ItemStack input = inventory.getStackInSlot(0);
        if (!primary.accepts(input) || input.getCount() < primary.count()) return Optional.empty();
        List<Demand> demands = new ArrayList<>(extras);
        demands.addAll(spirits);
        int[] capacities = new int[15];
        boolean[][] matches = new boolean[demands.size()][15];
        int[] amounts = new int[demands.size()];
        for (int slot = 0; slot < capacities.length; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot + 1);
            capacities[slot] = stack.getCount();
            for (int demand = 0; demand < demands.size(); demand++) matches[demand][slot] = demands.get(demand).accepts(stack);
        }
        for (int demand = 0; demand < demands.size(); demand++) amounts[demand] = demands.get(demand).count();
        return MalumInputAllocator.allocate(capacities, amounts, matches).map(allocated -> {
            List<InputUse> uses = new ArrayList<>();
            uses.add(new InputUse(0, primary.count()));
            for (int slot = 0; slot < allocated.length; slot++) if (allocated[slot] > 0) uses.add(new InputUse(slot + 1, allocated[slot]));
            return List.copyOf(uses);
        });
    }

    public ItemStack resolveOutput(ServerLevel level, ItemStack actualPrimary) {
        return resolver.resolve(level, actualPrimary);
    }

    public Optional<MachineRecipeResult> prepare(ServerLevel level, ItemStackHandler inventory) {
        return allocate(inventory).flatMap(uses -> {
            // Never resolve against a JEI example or a result cached in the global catalog.
            ItemStack output = resolveOutput(level, inventory.getStackInSlot(0).copy());
            if (output.isEmpty() || output.getCount() > output.getMaxStackSize()) return Optional.empty();
            return Optional.of(new MachineRecipeResult(id, output, duration(), uses, -1));
        });
    }
}
