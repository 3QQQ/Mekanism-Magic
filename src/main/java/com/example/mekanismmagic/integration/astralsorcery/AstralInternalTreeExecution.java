package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.mixin.SaplingGrowerAccess;
import com.example.mekanismmagic.mixin.TreeGrowerAccess;
import com.example.mekanismmagic.integration.common.world.InternalTreeGrowthBed;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.tile.TileTreeBeacon;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.material.FluidState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Paid nursery state in the machine. No world placement, fake Level, native beacon BE, or seed sample. */
public final class AstralInternalTreeExecution {
    public static final int SEED_SLOT = 58, BONE_MEAL_SLOT = 59;
    public static final int BASE_GROWTH_TICKS = 200, BONE_MEAL_BOOST = 40;
    public static final String CROP = "nursery_crop";
    private static final ResourceLocation RECIPE = ResourceLocation.fromNamespaceAndPath("mekanism_magic", "internal_tree_nursery");
    private AstralInternalTreeExecution() { }

    public static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.mayWork() || machine.hasPending()) return false;
        long now = machine.server().getGameTime();
        if (machine.process().contains("nursery_last_tick") && machine.process().getLong("nursery_last_tick") == now) return false;
        var state = machine.process().copy(); state.putLong("nursery_last_tick", now); machine.state(state);
        if (!state.contains(CROP)) {
            if (!state.getBoolean("armed")) { machine.status(Status.IDLE); return false; }
            if (!machine.hasOutputSpace()) { machine.status(Status.OUTPUT_FULL); return false; }
            ItemStack seed = machine.stack(SEED_SLOT);
            var plan = plan(machine, seed, machine.random());
            if (plan.isEmpty()) { machine.status(seed.isEmpty() ? Status.IDLE : Status.NO_RECIPE); return false; }
            long revision = machine.inputRevision(), epoch = machine.loadGeneration();
            if (!machine.allowStart(RECIPE) || !machine.mayWork() || machine.inputRevision() != revision
                    || !ItemStack.matches(seed, machine.stack(SEED_SLOT)) || !machine.payWork()) return false;
            if (!unchanged(machine, revision, epoch) || !ItemStack.matches(seed, machine.stack(SEED_SLOT))) {
                machine.refundWork(); return false;
            }
            var next = machine.process().copy(); next.put(CROP, plan.get().crop());
            var remaining = seed.copy(); remaining.shrink(plan.get().seeds());
            if (!machine.commit(Map.of(SEED_SLOT, remaining), List.of(), Map.of(), Map.of(), Map.of(), next)) { machine.refundWork(); return false; }
            machine.progress(0, plan.get().crop().getInt("required"));
            machine.status(Status.PROCESSING); return true;
        }
        var crop = state.getCompound(CROP).copy();
        if (crop.getInt("growth") < crop.getInt("required")) return grow(machine, crop, now);
        if (!machine.hasOutputSpace()) { machine.status(Status.OUTPUT_FULL); return false; }
        return collect(machine, crop);
    }

    private static boolean grow(AstralAdvancedMachineBlockEntity machine, CompoundTag crop, long now) {
        long revision = machine.inputRevision(), epoch = machine.loadGeneration();
        if (!machine.payWork()) return false;
        if (!unchanged(machine, revision, epoch)) { machine.refundWork(); return false; }
        int growth = Math.max(0, crop.getInt("growth")) + 1;
        Map<Integer, ItemStack> replacements = Map.of();
        ItemStack fertilizer = machine.stack(BONE_MEAL_SLOT);
        if (now % 20 == 0 && fertilizer.is(Items.BONE_MEAL)) {
            var consumedSeed = ItemStack.parseOptional(machine.server().registryAccess(), crop.getCompound("seed"));
            if (consumedSeed.getItem() instanceof BlockItem item && item.getBlock().getClass() == SaplingBlock.class) {
                // The chamber has a powered growth cycle; fertilizer retains vanilla's success chance and is really consumed.
                if (((SaplingBlock)item.getBlock()).isBonemealSuccess(machine.server(), machine.random(), machine.getBlockPos(), item.getBlock().defaultBlockState()))
                    growth += BONE_MEAL_BOOST;
                var remaining = fertilizer.copy(); remaining.shrink(1); replacements = Map.of(BONE_MEAL_SLOT, remaining);
            }
        }
        crop.putInt("growth", Math.min(growth, crop.getInt("required")));
        var next = machine.process().copy(); next.put(CROP, crop);
        if (!machine.commit(replacements, List.of(), Map.of(), Map.of(), Map.of(), next)) { machine.refundWork(); return false; }
        machine.progress(crop.getInt("growth"), crop.getInt("required")); machine.status(Status.PROCESSING); return true;
    }

    private static boolean collect(AstralAdvancedMachineBlockEntity machine, CompoundTag crop) {
        ListTag components = crop.getList("components", Tag.TAG_COMPOUND).copy();
        if (components.isEmpty()) { var next = machine.process().copy(); next.remove(CROP); machine.state(next); return true; }
        RandomSource random = machine.random(); double starlight = 0;
        for (var packet : machine.receivedPackets()) starlight += MiscUtil.roundChanced(packet.amount(), random);
        if (machine.server().canSeeSky(machine.getBlockPos().above()) && DayTimeHelper.isNight(machine.server()))
            starlight += MiscUtil.roundChanced(DayTimeHelper.getCurrentDaytimeDistribution(machine.server()) * .4F, random);
        int generated = Math.max(1, MiscUtil.roundChanced((float)Math.min(Integer.MAX_VALUE, starlight * .75D), random));
        long carried = Math.max(0, crop.getLong("cycles"));
        long cycles = carried > Long.MAX_VALUE - generated ? Long.MAX_VALUE : carried + generated;
        boolean worked = false;
        for (int attempt = 0; attempt < AstralTreeExecution.MAX_CYCLES_PER_TICK && cycles > 0 && !components.isEmpty(); attempt++) {
            long revision = machine.inputRevision(), epoch = machine.loadGeneration();
            if (!machine.mayWork() || machine.hasPending() || !machine.payWork()) break;
            if (!unchanged(machine, revision, epoch)) { machine.refundWork(); return false; }
            worked = true; cycles--;
            var roll = rollComponent(components, random);
            if (roll == null) continue;
            List<ItemStack> results = List.of();
            if (roll.harvest()) {
                try { results = componentDrops(machine.server(), machine.getBlockPos(), components.getCompound(roll.index())); }
                catch (RuntimeException failure) { machine.refundWork(); machine.status(Status.NO_RECIPE); return false; }
            }
            if (!unchanged(machine, revision, epoch)) { machine.refundWork(); return false; }
            if (roll.dissipate()) components.remove(roll.index());
            crop.put("components", components); crop.putLong("cycles", cycles);
            var next = machine.process().copy(); if (components.isEmpty()) next.remove(CROP); else next.put(CROP, crop);
            if (!machine.commit(Map.of(), results, Map.of(), Map.of(), Map.of(), next)) { machine.refundWork(); return false; }
            machine.status(Status.PROCESSING); return true;
        }
        crop.putLong("cycles", cycles); var next = machine.process().copy(); next.put(CROP, crop); machine.state(next);
        machine.status(worked ? Status.PROCESSING : Status.IDLE); return worked;
    }

    private static boolean unchanged(AstralAdvancedMachineBlockEntity machine, long revision, long epoch) {
        return machine.mayWork() && !machine.hasPending()
                && machine.isInternalMode() && machine.inputRevision() == revision && machine.loadGeneration() == epoch;
    }

    public record CollectorPlant(int seeds, CompoundTag crop) { }

    public record CollectorGrowth(int growth, boolean usedBonemeal) { }

    public record CollectorHarvest(CompoundTag crop, List<ItemStack> outputs) { }

    /** Shared native nursery planning. The caller owns seed payment and persistence. */
    public static Optional<CollectorPlant> prepareCollectorPlant(ServerLevel level, ItemStack seed, RandomSource random) {
        return plan(level, seed, random);
    }

    public static CollectorGrowth growCollectorTree(ServerLevel level, BlockPos pos, CompoundTag crop,
            boolean hasBonemeal, RandomSource random) {
        int growth = Math.max(0, crop.getInt("growth")) + 1;
        boolean usedBonemeal = false;
        if (hasBonemeal) {
            var seed = ItemStack.parseOptional(level.registryAccess(), crop.getCompound("seed"));
            if (seed.getItem() instanceof BlockItem item && item.getBlock().getClass() == SaplingBlock.class) {
                usedBonemeal = true;
                if (((SaplingBlock) item.getBlock()).isBonemealSuccess(level, random, pos, item.getBlock().defaultBlockState())) {
                    growth += BONE_MEAL_BOOST;
                }
            }
        }
        return new CollectorGrowth(Math.min(growth, crop.getInt("required")), usedBonemeal);
    }

    /** One native production opportunity, with no world edits or item payment. */
    public static Optional<CollectorHarvest> rollCollectorTree(ServerLevel level, BlockPos pos, CompoundTag crop,
            RandomSource random) {
        ListTag components = crop.getList("components", Tag.TAG_COMPOUND);
        if (components.isEmpty()) return Optional.empty();
        var roll = rollComponent(components, random);
        if (roll == null) return Optional.of(new CollectorHarvest(crop, List.of()));
        List<ItemStack> outputs;
        try {
            outputs = roll.harvest() ? componentDrops(level, pos, components.getCompound(roll.index())) : List.of();
        } catch (RuntimeException invalidDrops) {
            return Optional.empty();
        }
        if (!roll.dissipate()) return Optional.of(new CollectorHarvest(crop, outputs));
        var next = crop.copy();
        next.getList("components", Tag.TAG_COMPOUND).remove(roll.index());
        return Optional.of(new CollectorHarvest(next, outputs));
    }

    private record ComponentRoll(int index, boolean harvest, boolean dissipate) { }

    private static ComponentRoll rollComponent(ListTag components, RandomSource random) {
        float chance = components.size() / (float) TileTreeBeacon.CONFIG.productionPivot.getAsInt();
        if (chance > 1) chance = 1 / chance;
        if (random.nextFloat() >= chance) return null;
        int total = 0;
        for (var value : components) total += Math.max(1, ((CompoundTag) value).getInt("weight"));
        int picked = random.nextInt(total), index = 0;
        for (; index + 1 < components.size(); index++) {
            picked -= Math.max(1, components.getCompound(index).getInt("weight"));
            if (picked < 0) break;
        }
        boolean harvest = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.harvestChance.getAsInt())) == 0;
        boolean dissipate = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.breakChance.getAsInt())) == 0;
        return harvest || dissipate ? new ComponentRoll(index, harvest, dissipate) : null;
    }

    private static List<ItemStack> componentDrops(ServerLevel level, BlockPos position, CompoundTag component) {
        var block = NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK), component.getCompound("state"));
        var tool = new ItemStack(Items.STICK);
        EnchantmentHelper.updateEnchantments(tool,
                mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), 2));
        return Block.getDrops(block, level, position, null, null, tool).stream().map(ItemStack::copy).toList();
    }

    private static Optional<CollectorPlant> plan(AstralAdvancedMachineBlockEntity machine, ItemStack seed, RandomSource random) {
        return plan(machine.server(), seed, random);
    }

    /** Uses native trunk/foliage algorithms over a bounded, non-world growth bed. No temporary real-world blocks. */
    private static Optional<CollectorPlant> plan(ServerLevel level, ItemStack seed, RandomSource random) {
        if (!(seed.getItem() instanceof BlockItem item) || item.getBlock().getClass() != SaplingBlock.class
                || !ItemStack.isSameItemSameComponents(seed, new ItemStack(seed.getItem()))) return Optional.empty();
        var grower = ((SaplingGrowerAccess)item.getBlock()).mekanismMagic$grower();
        var access = (TreeGrowerAccess)(Object)grower;
        var featureKey = access.mekanismMagic$feature(random, false); int seeds = 1;
        if (featureKey == null) { featureKey = access.mekanismMagic$megaFeature(random); seeds = 4; }
        if (featureKey == null || seed.getCount() < seeds) return Optional.empty();
        var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(featureKey);
        if (feature == null || feature.feature() != Feature.TREE || !(feature.config() instanceof TreeConfiguration config)
                || config.rootPlacer.isPresent() || !nativeGenerator(config.trunkPlacer) || !nativeGenerator(config.foliagePlacer)
                || !nativeGenerator(config.trunkProvider) || !nativeGenerator(config.foliageProvider)) return Optional.empty();
        Chamber chamber = new Chamber(); BlockPos root = new BlockPos(0, 1, 0);
        try {
            int height = config.trunkPlacer.getTreeHeight(random);
            int foliageHeight = config.foliagePlacer.foliageHeight(random, height, config);
            int radius = config.foliagePlacer.foliageRadius(random, height - foliageHeight);
            var attachments = config.trunkPlacer.placeTrunk(chamber, chamber::set, random, height, root, config);
            var foliage = new FoliagePlacer.FoliageSetter() {
                @Override public void set(BlockPos pos, BlockState state) { chamber.set(pos, state); }
                @Override public boolean isSet(BlockPos pos) { return chamber.leaves.containsKey(pos); }
            };
            for (var attachment : attachments) config.foliagePlacer.createFoliage(chamber, foliage, random, config, height,
                    attachment, foliageHeight, radius);
        } catch (RuntimeException unsupported) { return Optional.empty(); }
        ListTag components = new ListTag();
        for (var block : chamber.blocks.values()) if (block.is(TagsAS.Blocks.VALID_TREE_BEACON_BLOCK) && !block.hasBlockEntity()) {
            CompoundTag component = new CompoundTag(); component.put("state", NbtUtils.writeBlockState(block));
            component.putInt("weight", block.is(net.minecraft.tags.BlockTags.LOGS) ? TileTreeBeacon.CONFIG.logWeight.getAsInt() : 1);
            components.add(component);
        }
        if (components.isEmpty()) return Optional.empty();
        var crop = new CompoundTag(); crop.put("seed", seed.copyWithCount(seeds).save(level.registryAccess()));
        crop.putString("feature", featureKey.location().toString()); crop.put("components", components);
        crop.putInt("growth", 0); crop.putInt("required", BASE_GROWTH_TICKS + components.size() * 2);
        return Optional.of(new CollectorPlant(seeds, crop));
    }

    private static boolean nativeGenerator(Object generator) { return generator.getClass().getName().startsWith("net.minecraft.world.level.levelgen."); }

    /** The narrow vanilla generation read interface, deliberately not a Level/WorldGenLevel and with no entities. */
    private static final class Chamber implements InternalTreeGrowthBed {
        private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>(), leaves = new LinkedHashMap<>();
        private BlockState state(BlockPos pos) { return blocks.getOrDefault(pos, pos.getY() <= 0 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState()); }
        private void set(BlockPos pos, BlockState state) {
            if (Math.abs(pos.getX()) > 32 || Math.abs(pos.getZ()) > 32 || pos.getY() < 0 || pos.getY() > 80
                    || !blocks.containsKey(pos) && blocks.size() >= AstralTreeExecution.MAX_COMPONENTS) throw new IllegalStateException("Tree exceeds chamber bounds");
            blocks.put(pos.immutable(), state);
            if (state.is(net.minecraft.tags.BlockTags.LEAVES)) leaves.put(pos.immutable(), state);
        }
        @Override public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> predicate) { return predicate.test(state(pos)); }
        @Override public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> predicate) { return predicate.test(state(pos).getFluidState()); }
        @Override public void prepareSoil(java.util.function.BiConsumer<BlockPos, BlockState> setter, RandomSource random, BlockPos pos, TreeConfiguration config) {
            // Vanilla's dirt selection, without NeoForge's world soil event: no real terrain or soil effects exist here.
            BlockState soil = state(pos);
            if (config.forceDirt || !Feature.isDirt(soil) || soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.MYCELIUM))
                setter.accept(pos, config.dirtProvider.getState(random, pos));
        }
        @Override public <T extends BlockEntity> Optional<T> getBlockEntity(BlockPos pos, BlockEntityType<T> type) { return Optional.empty(); }
        @Override public BlockPos getHeightmapPos(Heightmap.Types type, BlockPos pos) { return new BlockPos(pos.getX(), 1, pos.getZ()); }
    }
}
