package com.example.mekanismmagic.integration.arsnouveau;

import com.example.mekanismmagic.integration.common.entity.SimulationEntitySamples;
import com.hollingsworth.arsnouveau.api.ANFakePlayer;
import com.hollingsworth.arsnouveau.common.lib.EntityTags;
import com.hollingsworth.arsnouveau.setup.config.Config;
import com.hollingsworth.arsnouveau.setup.registry.ItemsRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One paid Drygmy harvest using the same entity samples, loot context and item rules as the simulator. */
public final class DrygmyCollectorHarvest {
    private static final int MAX_SELECTION_ROLLS = 4096;

    private DrygmyCollectorHarvest() { }

    public static int duration() {
        return (int) Math.clamp((long) Config.DRYGMY_MAX_PROGRESS.get() * 20, 100, Integer.MAX_VALUE);
    }

    public static int sourceCost() {
        return Math.max(0, Config.DRYGMY_MANA_COST.get());
    }

    public static List<ItemStack> roll(ServerLevel level, BlockPos position, List<ItemStack> samples) {
        List<LivingEntity> entities = new ArrayList<>();
        Set<EntityType<?>> types = new HashSet<>();
        try {
            for (ItemStack stack : samples) {
                var captured = SimulationEntitySamples.read(stack);
                if (captured.isEmpty()) continue;
                var data = captured.get().entityData();
                data.putString("id", captured.get().entityId().toString());
                Entity created = EntityType.create(data, level).orElse(null);
                if (created instanceof LivingEntity living && !living.getType().is(EntityTags.DRYGMY_BLACKLIST)) {
                    living.setPos(position.getCenter());
                    entities.add(living);
                    types.add(living.getType());
                } else if (created != null) {
                    created.discard();
                }
            }
            if (entities.isEmpty()) return List.of();

            var fakePlayer = ANFakePlayer.getPlayer(level);
            var damage = level.damageSources().playerAttack(fakePlayer);
            List<ItemStack> candidates = new ArrayList<>();
            long experience = 0;
            for (LivingEntity entity : entities) {
                var params = new LootParams.Builder(level)
                        .withParameter(LootContextParams.THIS_ENTITY, entity)
                        .withParameter(LootContextParams.ORIGIN, entity.position())
                        .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                        .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, fakePlayer)
                        .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, damage.getDirectEntity())
                        .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, fakePlayer)
                        .withLuck(fakePlayer.getLuck())
                        .create(LootContextParamSets.ENTITY);
                var table = level.getServer().reloadableRegistries().getLootTable(entity.getLootTable());
                candidates.addAll(table.getRandomItems(params));
                experience += Math.max(0, entity.getExperienceReward(level, fakePlayer));
            }
            DrygmyLootPolicy.filterCandidates(candidates);
            List<ItemStack> drops = new ArrayList<>(DrygmyLootPolicy.extractFixedOutputs(candidates, entities, 1));
            drops.addAll(DrygmyHarvestCatalog.collect(level, entities, candidates, 1, false).items());
            appendExperience(drops, experience / 4);
            if (!candidates.isEmpty()) {
                long count = Config.DRYGMY_BASE_ITEM.get() + (long) types.size() * Config.DRYGMY_UNIQUE_BONUS.get()
                        + Math.min(Config.DRYGMY_QUANTITY_CAP.get(), entities.size());
                int target = (int) Math.clamp(count, 1, Integer.MAX_VALUE);
                int rolls = Math.min(target, MAX_SELECTION_ROLLS);
                long produced = 0;
                for (int index = 0; index < rolls && produced < target; index++) {
                    ItemStack chosen = candidates.get(level.random.nextInt(candidates.size())).copy();
                    if (chosen.isEmpty()) continue;
                    if (index + 1 == rolls && chosen.getCount() < target - produced) {
                        chosen.setCount((int) (target - produced));
                    }
                    drops.add(chosen);
                    produced += chosen.getCount();
                }
            }
            return List.copyOf(drops);
        } finally {
            entities.forEach(Entity::discard);
        }
    }

    private static void appendExperience(List<ItemStack> drops, long experience) {
        if (experience <= 3) return;
        int greater = (int) Math.min(Integer.MAX_VALUE, experience / 12);
        int normal = Math.ceilDiv((int) (experience % 12), 3);
        if (greater > 0) drops.add(new ItemStack(ItemsRegistry.GREATER_EXPERIENCE_GEM.get(), greater));
        if (normal > 0) drops.add(new ItemStack(ItemsRegistry.EXPERIENCE_GEM.get(), normal));
    }
}
