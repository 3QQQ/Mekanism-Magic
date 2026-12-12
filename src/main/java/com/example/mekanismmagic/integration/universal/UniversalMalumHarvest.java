package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.entity.SimulationEntitySamples;
import com.sammy.malum.common.item.curiosities.weapons.scythe.MalumScytheItem;
import com.sammy.malum.config.CommonConfig;
import com.sammy.malum.core.listeners.SpiritDataReloadListener;
import com.sammy.malum.core.systems.spirit.EntitySpiritDropData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Resolves Malum's live type data from a real specimen without creating or killing an entity. */
final class UniversalMalumHarvest {
    static final CollectorProgram PROGRAM = new CollectorProgram(ResourceLocation.parse("malum:spirit_collection"),
            "gui.mekanism_magic.collector.mode_short.malum", false, UniversalMalumHarvest::scythe, () -> 100,
            (level, pos, samples) -> harvest(samples), (level, sample) -> 1);

    private UniversalMalumHarvest() { }

    private static boolean scythe(ItemStack stack) { return stack.getItem() instanceof MalumScytheItem; }

    private static CollectorProgram.Harvest harvest(List<ItemStack> samples) {
        if (samples.stream().noneMatch(UniversalMalumHarvest::scythe)) return new CollectorProgram.Harvest(List.of(), 200);
        for (var stack : samples) {
            var results = dropsFromSample(stack);
            if (!results.isEmpty()) return new CollectorProgram.Harvest(results, 200);
        }
        return new CollectorProgram.Harvest(List.of(), 200);
    }

    static List<ItemStack> dropsFromSample(ItemStack stack) {
        var sample = SimulationEntitySamples.read(stack);
        if (sample.isEmpty()) return List.of();
        var data = drops(sample.get().entityId());
        return data == null ? List.of() : data.getSpiritStacks().stream()
                .filter(item -> !item.isEmpty()).map(ItemStack::copy).toList();
    }

    private static EntitySpiritDropData drops(ResourceLocation id) {
        if (SpiritDataReloadListener.HAS_NO_DATA.contains(id)) return null;
        var nativeData = SpiritDataReloadListener.SPIRIT_DATA.get(id);
        if (nativeData != null) return nativeData;
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !DefaultAttributes.hasSupplier(type)) return null;
        @SuppressWarnings("unchecked")
        var attributes = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
        if (attributes != null && attributes.getValue(Attributes.MAX_HEALTH) >= 60) return SpiritDataReloadListener.DEFAULT_BOSS_SPIRIT_DATA;
        if (!CommonConfig.USE_DEFAULT_SPIRIT_VALUES.getConfigValue()) return null;
        return switch (type.getCategory()) {
            case MONSTER -> SpiritDataReloadListener.DEFAULT_MONSTER_SPIRIT_DATA;
            case CREATURE -> SpiritDataReloadListener.DEFAULT_CREATURE_SPIRIT_DATA;
            case AMBIENT -> SpiritDataReloadListener.DEFAULT_AMBIENT_SPIRIT_DATA;
            case AXOLOTLS -> SpiritDataReloadListener.DEFAULT_AXOLOTL_SPIRIT_DATA;
            case UNDERGROUND_WATER_CREATURE -> SpiritDataReloadListener.DEFAULT_UNDERGROUND_WATER_CREATURE_SPIRIT_DATA;
            case WATER_CREATURE -> SpiritDataReloadListener.DEFAULT_WATER_CREATURE_SPIRIT_DATA;
            case WATER_AMBIENT -> SpiritDataReloadListener.DEFAULT_WATER_AMBIENT_SPIRIT_DATA;
            default -> null;
        };
    }
}
