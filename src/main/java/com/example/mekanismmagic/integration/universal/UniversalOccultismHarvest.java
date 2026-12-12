package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Inventory-only harvests using the native Foliot jobs and real planting samples. */
public final class UniversalOccultismHarvest {
    static final int FARM_TICKS = 200;
    static final int TREE_TICKS = 300;
    private static final int LOGS_PER_HARVEST = 4;
    private static final String FARMER_JOB = "occultism:farmer";
    private static final String LUMBERJACK_JOB = "occultism:lumberjack";
    private static final List<Crop> CROPS = List.of(new Crop(Items.WHEAT_SEEDS, Items.WHEAT),
            new Crop(Items.BEETROOT_SEEDS, Items.BEETROOT), new Crop(Items.CARROT, Items.CARROT),
            new Crop(Items.POTATO, Items.POTATO));
    private static final List<Wood> WOODS = List.of(new Wood(Items.OAK_SAPLING, Items.OAK_LOG),
            new Wood(Items.SPRUCE_SAPLING, Items.SPRUCE_LOG), new Wood(Items.BIRCH_SAPLING, Items.BIRCH_LOG),
            new Wood(Items.JUNGLE_SAPLING, Items.JUNGLE_LOG), new Wood(Items.ACACIA_SAPLING, Items.ACACIA_LOG),
            new Wood(Items.DARK_OAK_SAPLING, Items.DARK_OAK_LOG), new Wood(Items.CHERRY_SAPLING, Items.CHERRY_LOG),
            new Wood(Items.MANGROVE_PROPAGULE, Items.MANGROVE_LOG));

    static final CollectorProgram FARMER = new CollectorProgram(ResourceLocation.parse(FARMER_JOB),
            "gui.mekanism_magic.collector.mode_short.occultism_farmer", false,
            stack -> worker(stack, FARMER_JOB) || crop(stack) != null, () -> 0,
            (server, position, samples) -> farm(server.random, samples), (server, sample) -> 1);
    static final CollectorProgram LUMBERJACK = new CollectorProgram(ResourceLocation.parse(LUMBERJACK_JOB),
            "gui.mekanism_magic.collector.mode_short.occultism_lumberjack", false,
            stack -> worker(stack, LUMBERJACK_JOB) || wood(stack) != null, () -> 0,
            (server, position, samples) -> log(samples), (server, sample) -> 1);

    private UniversalOccultismHarvest() { }

    static CollectorProgram programFor(ItemStack stack, Predicate<String> installed) {
        if (worker(stack, FARMER_JOB) || crop(stack) != null && installed.test(FARMER_JOB)) return FARMER;
        if (worker(stack, LUMBERJACK_JOB) || wood(stack) != null && installed.test(LUMBERJACK_JOB)) return LUMBERJACK;
        return null;
    }

    static boolean ready(CollectorProgram job, List<ItemStack> samples) {
        if (job == FARMER) return samples.stream().anyMatch(stack -> worker(stack, FARMER_JOB))
                && samples.stream().anyMatch(stack -> crop(stack) != null);
        if (job == LUMBERJACK) return samples.stream().anyMatch(stack -> worker(stack, LUMBERJACK_JOB))
                && samples.stream().anyMatch(stack -> wood(stack) != null);
        return true;
    }

    static boolean worker(ItemStack stack, String job) {
        return OccultismRecipeBridge.isSpiritSource(stack) && OccultismRecipeBridge.spiritTier(stack) == 1
                && job.equals(OccultismRecipeBridge.spiritJobId(stack));
    }

    private static CollectorProgram.Harvest farm(RandomSource random, List<ItemStack> samples) {
        if (!ready(FARMER, samples)) return new CollectorProgram.Harvest(List.of(), FARM_TICKS);
        var crop = samples.stream().map(UniversalOccultismHarvest::crop).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        int extra = 1;
        // Mature vanilla crops use the same no-Fortune binomial bonus.
        for (int i = 0; i < 3; i++) if (random.nextFloat() < .5714286F) extra++;
        var products = new ArrayList<ItemStack>(3);
        if (crop.planting() == crop.product()) products.add(new ItemStack(crop.product(), 1 + extra));
        else {
            products.add(new ItemStack(crop.product()));
            products.add(new ItemStack(crop.planting(), extra));
        }
        if (crop.product() == Items.POTATO && random.nextFloat() < .02F) products.add(new ItemStack(Items.POISONOUS_POTATO));
        return new CollectorProgram.Harvest(products, FARM_TICKS);
    }

    private static CollectorProgram.Harvest log(List<ItemStack> samples) {
        if (!ready(LUMBERJACK, samples)) return new CollectorProgram.Harvest(List.of(), TREE_TICKS);
        var wood = samples.stream().map(UniversalOccultismHarvest::wood).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        return new CollectorProgram.Harvest(List.of(new ItemStack(wood.logs(), LOGS_PER_HARVEST)), TREE_TICKS);
    }

    private static Crop crop(ItemStack stack) {
        return CROPS.stream().filter(crop -> stack.is(crop.planting())).findFirst().orElse(null);
    }

    private static Wood wood(ItemStack stack) {
        return WOODS.stream().filter(tree -> stack.is(tree.sapling())).findFirst().orElse(null);
    }

    private static ItemStack previewWorker(String job) { return OccultismRecipeBridge.spiritJobExample(job); }

    public record Display(ItemStack sample, ItemStack worker, List<ItemStack> products, int ticks, boolean variable) { }

    public static List<Display> examples() {
        var recipes = new ArrayList<Display>();
        for (var crop : CROPS) {
            var products = new ArrayList<ItemStack>();
            products.add(new ItemStack(crop.product()));
            if (crop.planting() != crop.product()) products.add(new ItemStack(crop.planting()));
            if (crop.product() == Items.POTATO) products.add(new ItemStack(Items.POISONOUS_POTATO));
            recipes.add(new Display(new ItemStack(crop.planting()), previewWorker(FARMER_JOB), products, FARM_TICKS, true));
        }
        for (var wood : WOODS) recipes.add(new Display(new ItemStack(wood.sapling()), previewWorker(LUMBERJACK_JOB),
                List.of(new ItemStack(wood.logs(), LOGS_PER_HARVEST)), TREE_TICKS, false));
        return List.copyOf(recipes);
    }

    private record Crop(Item planting, Item product) { }
    private record Wood(Item sapling, Item logs) { }
}
