package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/** One real target per operation; the native repair resolver, including data-map item replacement, is authoritative. */
public final class MalumRepairRecipe {
    public static final int DURATION = 640;
    public record Example(ItemStack input, ItemStack output) {
        public Example { input = input.copy(); output = output.copy(); }
        @Override public ItemStack input() { return input.copy(); }
        @Override public ItemStack output() { return output.copy(); }
    }

    private final ResourceLocation id;
    private final String signature;
    private final MalumInfusionRecipe.Demand material;
    private final List<MalumInfusionRecipe.Demand> spirits;
    private final Predicate<ItemStack> target;
    private final Function<ItemStack, ItemStack> resolver;
    private final List<Example> examples;

    public MalumRepairRecipe(ResourceLocation id, String signature, MalumInfusionRecipe.Demand material,
                             List<MalumInfusionRecipe.Demand> spirits, Predicate<ItemStack> target,
                             Function<ItemStack, ItemStack> resolver, List<ItemStack> nativeTargets) {
        this.id = id;
        this.signature = signature;
        this.material = material;
        this.spirits = List.copyOf(spirits);
        this.target = target;
        this.resolver = resolver;
        List<Example> previews = new ArrayList<>();
        for (ItemStack candidate : nativeTargets) {
            ItemStack damaged = candidate.copyWithCount(1);
            if (damaged.isDamageableItem()) damaged.setDamageValue(Math.max(1, damaged.getMaxDamage() - 1));
            result(damaged).ifPresent(repaired -> previews.add(new Example(damaged, repaired)));
        }
        examples = List.copyOf(previews);
    }

    public ResourceLocation id() { return id; }
    public String signature() { return signature; }
    public MalumInfusionRecipe.Demand material() { return material; }
    public List<MalumInfusionRecipe.Demand> spirits() { return spirits; }
    public List<Example> examples() { return examples; }
    public boolean acceptsTarget(ItemStack stack) { return !stack.isEmpty() && target.test(stack); }
    public boolean acceptsAuxiliary(ItemStack stack) {
        return material.accepts(stack) || spirits.stream().anyMatch(spirit -> spirit.accepts(stack));
    }

    public Optional<ItemStack> result(ItemStack actualTarget) {
        if (!acceptsTarget(actualTarget)) return Optional.empty();
        ItemStack single = actualTarget.copyWithCount(1);
        // Native pylons reject undamaged ordinary tools; fractured non-damageable catalysts remain eligible.
        if (single.isRepairable() && !single.isDamaged()) return Optional.empty();
        ItemStack repaired = resolver.apply(single.copy());
        // An absent data-map entry, zero rounded durability gain or a malformed recipe must never waste resources in a loop.
        if (repaired.isEmpty() || repaired.getCount() != 1 || ItemStack.matches(single, repaired)) return Optional.empty();
        // setDamageValue(0) can introduce an explicit zero DAMAGE component on an
        // otherwise non-damageable fractured item. That bookkeeping difference
        // is not repair progress when its native restoration data-map is absent.
        if (repaired.is(single.getItem()) && repaired.getDamageValue() >= single.getDamageValue()) return Optional.empty();
        return Optional.of(repaired.copy());
    }

    public Optional<MachineRecipeResult> prepare(ItemStackHandler inventory) {
        return result(inventory.getStackInSlot(0)).flatMap(repaired -> {
            List<MalumInfusionRecipe.Demand> demands = new ArrayList<>();
            demands.add(material);
            demands.addAll(spirits);
            return MalumItemAllocation.allocate(inventory, 1, demands)
                    .map(uses -> new MachineRecipeResult(id, repaired, DURATION, uses, -1));
        });
    }
}
