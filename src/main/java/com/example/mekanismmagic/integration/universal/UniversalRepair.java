package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/** A repair lock describes eligible real items, including alternatives absent from the example icon. */
public record UniversalRepair(Function<ItemStack, Optional<ItemStack>> repair, Predicate<ItemStack> auxiliary) {
    public static Optional<UniversalRepair> find(Level level, UniversalMachineProfile profile, ResourceLocation id) {
        if (level == null || id == null || profile != UniversalMachineProfile.CONVERSION
                || UniversalProcessRecipe.find(level, id).isPresent()) return Optional.empty();
        if (ModCompatibility.goetyIntegrationEnabled() && UniversalGoetyRepair.MENDING.equals(id)) {
            return Optional.of(new UniversalRepair(stack -> UniversalGoetyRepair.preview(level, stack), stack -> false));
        }
        return ModCompatibility.malumIntegrationEnabled() ? UniversalMalumAdapter.repair(level, id) : Optional.empty();
    }

    public Optional<ItemStack> result(ItemStack target) {
        if (target.isEmpty() || target.getCount() != 1) return Optional.empty();
        return repair.apply(target.copy());
    }

    boolean accepts(ItemStack stack) {
        return auxiliary.test(stack) || result(stack).isPresent();
    }
}
