package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.arsnouveau.DrygmyCollectorHarvest;
import com.example.mekanismmagic.integration.common.entity.SimulationEntitySamples;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.SaplingBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/**
 * A sample-driven harvest; preparation runs once and its loot is saved until the paid cycle settles.
 */
public record CollectorProgram(ResourceLocation id, String caption, boolean singleSample, Predicate<ItemStack> accepts,
                               IntSupplier magic, HarvestResolver harvest, ProgressStep progress) {
    public record Harvest(List<ItemStack> outputs, int duration) {
    }

    public interface HarvestResolver {
        Harvest prepare(ServerLevel level, BlockPos pos, List<ItemStack> samples);
    }

    public interface ProgressStep {
        int advance(ServerLevel level, ItemStack sample);
    }

    static final CollectorProgram MINING = new CollectorProgram(ResourceLocation.parse("occultism:mining"),
            "gui.mekanism_magic.collector.mode_short.mining", true, stack -> OccultismRecipeBridge.isMinerItem(stack), () -> 0,
            CollectorProgram::mine, (level, sample) -> 1 + bonus(level, enchantment(level, sample, Enchantments.EFFICIENCY), 2));
    static final CollectorProgram DRYGMY = new CollectorProgram(ResourceLocation.parse("ars_nouveau:drygmy"),
            "gui.mekanism_magic.collector.mode_short.drygmy", false, stack -> SimulationEntitySamples.isSample(stack),
            () -> DrygmyCollectorHarvest.sourceCost(), (level, pos, samples) ->
            new Harvest(DrygmyCollectorHarvest.roll(level, pos, samples), DrygmyCollectorHarvest.duration()), (level, sample) -> 1);
    static final CollectorProgram TREE = new CollectorProgram(ResourceLocation.parse("astralsorcery:tree"),
            "gui.mekanism_magic.collector.mode_short.tree", false, stack -> stack.is(Items.BONE_MEAL)
            || stack.getItem() instanceof BlockItem item && item.getBlock().getClass() == SaplingBlock.class, () -> 0,
            (level, pos, samples) -> {
                throw new IllegalStateException("Tree harvest requires a planted crop");
            }, (level, sample) -> 1);

    private static Harvest mine(ServerLevel level, BlockPos pos, List<ItemStack> samples) {
        var miner = samples.stream().filter(s -> !s.isEmpty()).findFirst().orElseThrow();
        int rolls = OccultismRecipeBridge.minerRollsPerOperation(miner) + bonus(level, enchantment(level, miner, Enchantments.FORTUNE), 3);
        int silk = enchantment(level, miner, Enchantments.SILK_TOUCH);
        var drops = new ArrayList<ItemStack>();
        for (var roll : OccultismRecipeBridge.rollMinerOutputs(level, miner, rolls)) {
            var item = roll.output().copy();
            if (silk > 0)
                item.setCount((int) Math.min(Integer.MAX_VALUE, (long) item.getCount() * (1 + level.random.nextIntBetweenInclusive(0, silk))));
            if (!item.isEmpty()) drops.add(item);
        }
        return new Harvest(drops, OccultismRecipeBridge.minerDuration(miner));
    }

    private static int enchantment(ServerLevel level, ItemStack item, ResourceKey<Enchantment> key) {
        return Math.clamp(item.getEnchantmentLevel(level.holderOrThrow(key)), 0, 255);
    }

    private static int bonus(ServerLevel level, int maximum, int rolls) {
        int value = maximum;
        for (int i = 0; i < rolls && maximum > 0; i++)
            value = Math.min(value, level.random.nextIntBetweenInclusive(0, maximum));
        return value;
    }
}
