package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Map;

/** Native point identities and their exchange values in common magic. */
public final class UniversalMagicResources {
    public static final ResourceLocation COMMON = ResourceLocation.parse("mekanism_magic:common_magic");
    public static final ResourceLocation COMMON_ICON = ResourceLocation.parse("mekanism_magic:textures/item/workshop/common_magic.png");
    public static final ResourceLocation SOURCE = ResourceLocation.parse("ars_nouveau:source");
    public static final ResourceLocation STARLIGHT = ResourceLocation.parse("astralsorcery:liquid_starlight");
    public static final int STARLIGHT_CAPACITY = 16_000;
    public static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("water");
    public static final ResourceLocation LAVA = ResourceLocation.withDefaultNamespace("lava");
    public static final ResourceLocation GOETY_SOUL = ResourceLocation.parse("goety:totem_souls");
    public static final int AURA_PER_MAGIC = 10;
    public static final int MAGIC_CAPACITY = 2_000_000;
    public static final int AURA_CAPACITY = 2_000_000;
    public static final int SOURCE_CAPACITY = 200_000;
    private static final int[] ESSENCE_CAPACITIES = {100_000, 10_000, 30_000, 1_000_000};

    private UniversalMagicResources() { }

    public static boolean isAura(ResourceLocation id) {
        return id != null && !id.equals(COMMON) && !id.equals(SOURCE)
                && ModCompatibility.naturesAuraLoaded() && UniversalNatureAdapter.hasAuraType(id);
    }

    public static ResourceLocation levelAura(Level level) {
        ResourceLocation id = level != null && ModCompatibility.naturesAuraLoaded() ? UniversalNatureAdapter.auraType(level) : null;
        return isAura(id) ? id : null;
    }

    public static long commonCost(ResourceLocation resource, long amount) {
        if (amount <= 0) return 0;
        if (SOURCE.equals(resource) || COMMON.equals(resource) || LumenResources.contains(resource)
                || EssenceResources.channel(resource) >= 0) return amount;
        if (isAura(resource)) return Math.ceilDiv(amount, AURA_PER_MAGIC);
        return EarlyMagicSource.exchangeTypes().stream().filter(type -> type.id().equals(resource)).findFirst()
                .map(type -> Math.ceilDiv(amount, type.nativeUnitsPerMagic())).orElse(Long.MAX_VALUE);
    }

    public static long commonCost(Map<ResourceLocation, Integer> nativeCosts, int operations) {
        long total = 0;
        for (var cost : nativeCosts.entrySet()) {
            long points = commonCost(cost.getKey(), (long) Math.max(0, cost.getValue()) * operations);
            if (points == Long.MAX_VALUE || total > Long.MAX_VALUE - points) return Long.MAX_VALUE;
            total += points;
        }
        return total;
    }

    static boolean isLightwellWaterOrLava(ResourceLocation id) { return WATER.equals(id) || LAVA.equals(id); }

    /** Capacity for native stocks held by the resource exchanger. */
    public static int capacity(ResourceLocation resource) {
        if (COMMON.equals(resource)) return MAGIC_CAPACITY;
        if (SOURCE.equals(resource)) return SOURCE_CAPACITY;
        if (isLightwellWaterOrLava(resource)) return STARLIGHT_CAPACITY;
        if (LumenResources.contains(resource)) return 4_000;
        int essence = EssenceResources.channel(resource);
        if (essence >= 0) return ESSENCE_CAPACITIES[essence];
        if (isAura(resource)) return AURA_CAPACITY;
        return EarlyMagicSource.exchangeTypes().stream().filter(type -> type.id().equals(resource)).findFirst()
                .map(EarlyMagicSource.ExchangeType::capacity).orElse(0);
    }

    public static Component name(ResourceLocation resource) {
        if (resource.equals(COMMON)) return Component.translatable("mekanism_magic.storage.common_magic");
        if (resource.equals(SOURCE)) return Component.translatable("mekanism_magic.storage.source");
        if (isLightwellWaterOrLava(resource)) {
            return net.minecraft.core.registries.BuiltInRegistries.FLUID.get(resource).getFluidType().getDescription();
        }
        if (LumenResources.contains(resource)) {
            return Component.translatable("mekanism_magic.storage.lumen." + resource.getPath());
        }
        int essence = EssenceResources.channel(resource);
        if (essence >= 0) {
            return Component.translatable("mekanism_magic.storage.essence." + resource.getPath().substring("essence_".length()));
        }
        if (!isAura(resource)) {
            return EarlyMagicSource.exchangeTypes().stream().filter(type -> type.id().equals(resource)).findFirst()
                    .map(type -> (Component) Component.translatableWithFallback(type.translation(), resource.getPath()))
                    .orElseGet(() -> Component.literal(resource.getPath()));
        }
        Component aura = resource.getNamespace().equals("naturesaura")
                ? Component.translatableWithFallback("mekanism_magic.storage.aura." + resource.getPath(), resource.toString())
                : Component.literal(resource.toString());
        return Component.translatable("mekanism_magic.storage.aura_type", aura);
    }
}
