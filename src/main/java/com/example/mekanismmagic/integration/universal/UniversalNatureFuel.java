package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.naturesaura.AuraFuelGeneratorBlockEntity;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraFuelCatalog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/** Keeps the old material yield while crediting Common Magic to the resource machine's local bank. */
public final class UniversalNatureFuel {
    private UniversalNatureFuel() { }

    public static int commonYield(long aura) {
        long common = aura / UniversalMagicResources.AURA_PER_MAGIC;
        return common > 0 && common <= UniversalMagicResources.MAGIC_CAPACITY ? (int) common : 0;
    }

    static boolean accepts(ItemStack item) {
        return NatureAuraFuelCatalog.lookup(item).filter(fuel -> commonYield(fuel.aura()) > 0).isPresent();
    }

    static boolean acceptsAuxiliary(ItemStack item) { return item.is(Items.ENDER_EYE); }

    static Optional<UniversalResourceContainerWork> prepare(ItemStack input, ItemStack auxiliary,
            Map<ResourceLocation, Integer> flowerFatigue, IntUnaryOperator upgradedTicks) {
        var fuel = NatureAuraFuelCatalog.lookup(input).orElse(null);
        if (fuel == null) return Optional.empty();
        var secondary = fuel.secondary();
        if (!secondary.isEmpty() && (!auxiliary.is(secondary.getItem()) || auxiliary.getCount() < secondary.getCount())) {
            return Optional.empty();
        }
        boolean flower = fuel.kind() == NatureAuraFuelCatalog.Kind.FLOWER;
        long aura = NatureAuraFuelCatalog.effectiveAura(fuel, flowerFatigue);
        int credit = commonYield(aura);
        if (credit <= 0) return Optional.empty();
        long baseDuration = Math.ceilDiv(aura, AuraFuelGeneratorBlockEntity.BASE_AURA_PER_TICK);
        int ticks = Math.clamp(upgradedTicks.applyAsInt((int) Math.min(baseDuration, NativeProcessProjection.MAX_DURATION)),
                1, NativeProcessProjection.MAX_DURATION);
        return Optional.of(new UniversalResourceContainerWork(input, fuel.remainder(), ItemStack.EMPTY,
                0, credit, 0, 1 + secondary.getCount(), credit, ticks, 0,
                auxiliary.copyWithCount(secondary.getCount()), flower ? fuel.id() : null));
    }
}
