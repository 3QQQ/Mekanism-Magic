package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineNetworkLifecycleHooks;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.tile.TileTreeBeacon;
import hellfirepvp.astralsorcery.common.util.FlagExecutor;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.TreeUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.common.util.BlockSnapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Captures real sapling growth, never a stored sample. Captured trees remain real world blocks instead
 * of native translucent tiles (which require a native beacon owner). Every harvest rechecks the block.
 */
public final class AstralTreeExecution {
    public static final int MAX_COMPONENTS = 4096, MAX_CYCLES_PER_TICK = 64;
    private static boolean registered;
    private AstralTreeExecution() { }

    public static synchronized void register() {
        if (registered) return;
        // Existing native beacons and earlier protection listeners have priority. Never capture canceled growth.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockGrowFeatureEvent.class, AstralTreeExecution::onGrow);
        // Vanilla destroyBlock builds drops before the block-removed lifecycle callback.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, BlockDropsEvent.class, AstralTreeExecution::onDrops);
        MachineNetworkLifecycleHooks.register(new Lifecycle()); registered = true;
    }
    private static void onDrops(BlockDropsEvent event) {
        if (event.getBlockEntity() instanceof AstralAdvancedMachineBlockEntity machine
                && machine.kind().family == AstralAdvancedMachineKind.Family.TREE) releaseClaims(machine);
    }
    private static void releaseClaims(AstralAdvancedMachineBlockEntity machine) {
        var state = machine.process().copy();
        state.remove("tree_components"); state.remove("tree_cycles");
        state.remove("tree_claim_machine"); state.remove("tree_claim_dimension"); machine.state(state);
    }
    private static boolean claimsAtMachine(AstralAdvancedMachineBlockEntity machine, CompoundTag state) {
        return state.contains("tree_claim_machine") && state.getLong("tree_claim_machine") == machine.getBlockPos().asLong()
                && state.getString("tree_claim_dimension").equals(machine.server().dimension().location().toString());
    }
    private static void onGrow(BlockGrowFeatureEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos candidate = event.getPos().relative(side);
            if (!level.hasChunkAt(candidate)) continue;
            if (level.getBlockEntity(candidate) instanceof AstralAdvancedMachineBlockEntity machine
                    && machine.kind().family == AstralAdvancedMachineKind.Family.TREE
                    && !machine.isInternalMode()
                    && machine.target().equals(event.getPos()) && machine.mayWork() && !machine.hasPending()
                    && machine.process().getBoolean("armed") && machine.operator() != null) {
                FlagExecutor.run(FlagExecutor.Flag.TREE_GROWTH, () -> capture(machine, event)); return;
            }
        }
    }
    private static void capture(AstralAdvancedMachineBlockEntity machine, BlockGrowFeatureEvent event) {
        var level = machine.server(); var actor = machine.operator(); var state = machine.process().copy();
        if (actor == null || state.contains("tree_apply") || state.contains("tree_cut")) return;
        if (!state.getList("tree_components", Tag.TAG_COMPOUND).isEmpty() && !claimsAtMachine(machine, state)) {
            releaseClaims(machine); state = machine.process().copy();
        }
        BlockPos root = event.getPos(); BlockState seed = level.getBlockState(root);
        // Require the normal canopy region loaded; native third-party feature code is not a sandbox.
        if (!level.hasChunksAt(root.offset(-32, 0, -32), root.offset(32, 0, 32))) return;
        var tree = TreeUtil.wrapTree(level, root).orElse(null); if (tree == null) return;
        if (!machine.allowStart(ResourceLocation.parse("mekanism_magic:tree_capture"))
                || !level.getBlockState(root).equals(seed)) return;
        long revision = machine.inputRevision();
        var snapshots = simulateTreeSafely(machine, tree, event.getRandom());
        if (!machine.mayWork() || machine.hasPending() || machine.inputRevision() != revision
                || !level.getBlockState(root).equals(seed) || snapshots.isEmpty()) return;
        ListTag existing = state.getList("tree_components", Tag.TAG_COMPOUND).copy();
        Set<BlockPos> claimed = new HashSet<>();
        for (Tag value : existing) claimed.add(BlockPos.of(((CompoundTag)value).getLong("pos")));
        ListTag changes = new ListTag(), components = new ListTag(); boolean consumesSeed = false;
        for (var snapshot : snapshots) {
            BlockPos pos = snapshot.getPos(); BlockState after = snapshot.getState();
            if (!level.hasChunkAt(pos) || Math.abs(pos.getX() - root.getX()) > 32 || Math.abs(pos.getZ() - root.getZ()) > 32
                    || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.mayInteract(actor, pos) || level.getBlockEntity(pos) != null) return;
            BlockState before = level.getBlockState(pos);
            if (pos.equals(root) && !before.equals(after)) consumesSeed = true;
            if (after.is(TagsAS.Blocks.VALID_TREE_BEACON_BLOCK) && !after.hasBlockEntity()) {
                if (claimed.contains(pos) || existing.size() + components.size() >= MAX_COMPONENTS) return;
                CompoundTag entry = new CompoundTag(); entry.putLong("pos", pos.asLong());
                entry.put("state", NbtUtils.writeBlockState(after));
                entry.putInt("weight", after.is(BlockTags.LOGS) ? TileTreeBeacon.CONFIG.logWeight.getAsInt() : 1);
                components.add(entry);
            }
            if (!before.equals(after)) changes.add(change(pos, before, after));
        }
        if (!consumesSeed || components.isEmpty() || changes.isEmpty() || !machine.payWork()) return;
        if (machine.hasPending() || machine.inputRevision() != revision || !level.getBlockState(root).equals(seed)
                || machine.process().contains("tree_apply") || machine.process().contains("tree_cut")) {
            machine.refundWork(); return;
        }
        CompoundTag ticket = new CompoundTag(); ticket.putString("dimension", level.dimension().location().toString());
        ticket.putLong("machine", machine.getBlockPos().asLong()); ticket.put("changes", changes); ticket.put("components", components);
        state = machine.process().copy(); state.put("tree_apply", ticket); machine.state(state);
        event.setCanceled(true); finishWorldSteps(machine);
    }
    /**
     * Real growth with native before snapshots, but reverse rollback. The upstream helper restores
     * repeated positions in forward order (sapling -> air -> log may leave air behind).
     * This is not a fake level or a sandbox for arbitrary third-party configured features.
     */
    private static List<BlockSnapshot> simulateTreeSafely(AstralAdvancedMachineBlockEntity machine, TreeUtil.Tree tree, RandomSource random) {
        ServerLevel level = machine.server(); BlockPos root = tree.getPos();
        if (!machine.live() || !level.hasChunksAt(root.offset(-32, 0, -32), root.offset(32, 0, 32))) return List.of();
        boolean previousCapture = level.captureBlockSnapshots, previousRestoring = level.restoringBlockSnapshots;
        List<BlockSnapshot> previousSnapshots = new ArrayList<>(level.capturedBlockSnapshots);
        List<BlockSnapshot> preview = new ArrayList<>();
        level.capturedBlockSnapshots.clear(); level.captureBlockSnapshots = true; level.restoringBlockSnapshots = false;
        try {
            tree.growTree(level, random);
            Set<BlockPos> positions = new HashSet<>();
            for (var before : level.capturedBlockSnapshots) positions.add(before.getPos().immutable());
            for (BlockPos pos : positions) {
                // Never call getChunk or create a read snapshot for an unavailable position.
                if (!level.hasChunkAt(pos)) { preview.clear(); return preview; }
                preview.add(BlockSnapshot.create(level.dimension(), level, pos));
            }
        } catch (RuntimeException failure) {
            preview.clear();
            com.example.mekanismmagic.MekanismMagic.LOGGER.warn("Astral tree growth preview failed at {}; rolling back its real snapshots", root, failure);
        } finally {
            List<BlockSnapshot> mutations = new ArrayList<>(level.capturedBlockSnapshots);
            level.captureBlockSnapshots = false; level.restoringBlockSnapshots = true;
            try {
                for (int index = mutations.size() - 1; index >= 0; index--) {
                    var before = mutations.get(index);
                    try {
                        if (!level.hasChunkAt(before.getPos()) || !before.restore(3)) {
                            preview.clear();
                            com.example.mekanismmagic.MekanismMagic.LOGGER.warn("Astral tree preview could not restore loaded before-image at {}", before.getPos());
                        }
                    } catch (RuntimeException failure) {
                        preview.clear();
                        com.example.mekanismmagic.MekanismMagic.LOGGER.warn("Astral tree preview rollback failed at {}; continuing remaining before-images", before.getPos(), failure);
                    }
                }
            } finally {
                level.capturedBlockSnapshots.clear(); level.capturedBlockSnapshots.addAll(previousSnapshots);
                level.captureBlockSnapshots = previousCapture; level.restoringBlockSnapshots = previousRestoring;
            }
        }
        return List.copyOf(preview);
    }
    private static CompoundTag change(BlockPos pos, BlockState before, BlockState after) {
        CompoundTag result = new CompoundTag(); result.putLong("pos", pos.asLong());
        result.put("before", NbtUtils.writeBlockState(before)); result.put("after", NbtUtils.writeBlockState(after)); return result;
    }
    private static BlockState block(ServerLevel level, CompoundTag tag) {
        return NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK), tag);
    }
    private static boolean ticketAtMachine(AstralAdvancedMachineBlockEntity machine, CompoundTag ticket) {
        return ticket.contains("machine") && ticket.getLong("machine") == machine.getBlockPos().asLong()
                && ticket.getString("dimension").equals(machine.server().dimension().location().toString());
    }
    /** Already-paid world tickets are maintenance, separate from starting another powered operation. */
    public static void finishWorldSteps(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.live() || machine.hasUnsettledJournal() || machine.kind().family != AstralAdvancedMachineKind.Family.TREE) return;
        for (String key : List.of("tree_apply", "tree_cut")) {
            if (!machine.process().contains(key)) continue;
            var state = machine.process().copy(); var ticket = state.getCompound(key); var actor = machine.operator();
            if (actor == null || !ticketAtMachine(machine, ticket)) { machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return; }
            for (Tag value : ticket.getList("changes", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag)value; if (entry.getBoolean("done")) continue;
                BlockPos pos = BlockPos.of(entry.getLong("pos")); var level = machine.server();
                if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                        || !level.mayInteract(actor, pos) || level.getBlockEntity(pos) != null) return;
                BlockState before = block(level, entry.getCompound("before")), after = block(level, entry.getCompound("after"));
                BlockState current = level.getBlockState(pos);
                if (!current.equals(after)) {
                    if (!current.equals(before)) { machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return; }
                    if (!level.setBlock(pos, after, 3) || !machine.live()) return;
                    if (!level.getBlockState(pos).equals(after)) { machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return; }
                }
                // An item saved during setBlock's callbacks still holds before/after, so it can infer this settled step.
                entry.putBoolean("done", true); machine.state(state);
            }
            if (key.equals("tree_apply")) {
                ListTag components = state.getList("tree_components", Tag.TAG_COMPOUND).copy();
                components.addAll(ticket.getList("components", Tag.TAG_COMPOUND).copy()); state.put("tree_components", components);
                state.putLong("tree_claim_machine", machine.getBlockPos().asLong());
                state.putString("tree_claim_dimension", machine.server().dimension().location().toString());
            }
            state.remove(key); machine.state(state);
        }
    }
    private static boolean sameLivingBlock(BlockState expected, BlockState actual) {
        if (expected.getBlock() != actual.getBlock()) return false;
        // Vanilla leaves update distance after real growth; this is not another paid tree or another block type.
        if (actual.hasProperty(BlockStateProperties.DISTANCE) && expected.hasProperty(BlockStateProperties.DISTANCE))
            return expected.setValue(BlockStateProperties.DISTANCE, actual.getValue(BlockStateProperties.DISTANCE)).equals(actual);
        return expected.equals(actual);
    }

    public static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.mayWork() || machine.hasPending()) return false;
        finishWorldSteps(machine);
        if (!machine.mayWork() || machine.process().contains("tree_apply") || machine.process().contains("tree_cut")) return false;
        var actor = machine.operator(); if (actor == null) { machine.status(AstralAdvancedMachineBlockEntity.Status.NO_PLAYER); return false; }
        var level = machine.server(); var state = machine.process().copy();
        ListTag components = state.getList("tree_components", Tag.TAG_COMPOUND).copy();
        if (!components.isEmpty() && !claimsAtMachine(machine, state)) {
            releaseClaims(machine); machine.status(AstralAdvancedMachineBlockEntity.Status.INPUT_CHANGED); return false;
        }
        if (components.isEmpty()) { machine.status(AstralAdvancedMachineBlockEntity.Status.IDLE); return false; }
        for (int i = components.size() - 1; i >= 0; i--) {
            var entry = components.getCompound(i); BlockPos pos = BlockPos.of(entry.getLong("pos"));
            if (level.hasChunkAt(pos) && !sameLivingBlock(block(level, entry.getCompound("state")), level.getBlockState(pos))) components.remove(i);
        }
        state.put("tree_components", components); machine.state(state);
        if (components.isEmpty()) return false;
        if (!machine.hasOutputSpace()) { machine.status(AstralAdvancedMachineBlockEntity.Status.OUTPUT_FULL); return false; }
        RandomSource random = machine.random(); double starlight = 0;
        // Native receiveStarlight rounds every packet before adding it to integer stored starlight.
        // Aggregating fractions first would change the distribution for several small packets.
        for (var packet : machine.receivedPackets()) starlight += MiscUtil.roundChanced(packet.amount(), random);
        if (level.canSeeSky(machine.getBlockPos().above()) && DayTimeHelper.isNight(level))
            starlight += MiscUtil.roundChanced(DayTimeHelper.getCurrentDaytimeDistribution(level) * .4F, random);
        int generatedCycles = Math.max(1, MiscUtil.roundChanced((float)Math.min(Integer.MAX_VALUE, starlight * .75D), random));
        long carried = Math.max(0L, state.getLong("tree_cycles"));
        long cycles = carried > Long.MAX_VALUE - generatedCycles ? Long.MAX_VALUE : carried + generatedCycles;
        state.putLong("tree_cycles", cycles); machine.state(state);
        boolean worked = false;
        for (int attempt = 0; attempt < MAX_CYCLES_PER_TICK && cycles > 0 && !components.isEmpty(); attempt++) {
            if (!machine.mayWork() || machine.hasPending() || !machine.payWork()) break;
            worked = true; cycles--;
            state = machine.process().copy(); state.putLong("tree_cycles", cycles); machine.state(state);
            float pivotChance = components.size() / (float)TileTreeBeacon.CONFIG.productionPivot.getAsInt();
            if (pivotChance > 1) pivotChance = 1 / pivotChance;
            if (random.nextFloat() >= pivotChance) continue;
            int total = 0; for (Tag entry : components) total += Math.max(1, ((CompoundTag)entry).getInt("weight"));
            int picked = random.nextInt(total), index = 0;
            for (; index + 1 < components.size(); index++) { picked -= Math.max(1, components.getCompound(index).getInt("weight")); if (picked < 0) break; }
            var component = components.getCompound(index); BlockPos pos = BlockPos.of(component.getLong("pos"));
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.mayInteract(actor, pos)) continue;
            BlockState current = level.getBlockState(pos);
            if (!sameLivingBlock(block(level, component.getCompound("state")), current) || level.getBlockEntity(pos) != null) continue;
            boolean harvest = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.harvestChance.getAsInt())) == 0;
            boolean dissipate = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.breakChance.getAsInt())) == 0;
            if (!harvest && !dissipate) continue;
            long revision = machine.inputRevision(); List<ItemStack> results = List.of();
            if (harvest) {
                ItemStack tool = new ItemStack(Items.STICK);
                EnchantmentHelper.updateEnchantments(tool, mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), 2));
                // Do not attach a future unrelated inventory BE to this tree's loot context.
                // Match native BlockUtil's failure boundary without attaching an unrelated future BE.
                try { results = Block.getDrops(current, level, pos, null, null, tool).stream().map(ItemStack::copy).toList(); }
                catch (Exception ignored) { results = List.of(); }
            }
            if (!machine.mayWork() || machine.inputRevision() != revision || !level.getBlockState(pos).equals(current)) return worked;
            CompoundTag next = machine.process().copy();
            if (dissipate) {
                components.remove(index); next.put("tree_components", components.copy());
                CompoundTag ticket = new CompoundTag(); ticket.putString("dimension", level.dimension().location().toString());
                ticket.putLong("machine", machine.getBlockPos().asLong()); ListTag changes = new ListTag();
                changes.add(change(pos, current, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()));
                ticket.put("changes", changes); next.put("tree_cut", ticket);
            }
            if (machine.commit(Map.of(), results, Map.of(), Map.of(), Map.of(), next)) finishWorldSteps(machine);
            break;
        }
        if (machine.live()) machine.status(worked ? AstralAdvancedMachineBlockEntity.Status.PROCESSING : AstralAdvancedMachineBlockEntity.Status.IDLE);
        return worked;
    }
    private static final class Lifecycle implements MachineNetworkLifecycleHooks.Handler {
        @Override public void onBlockRemoved(NativeMagicMachineBlockEntity tile) {
            if (!(tile instanceof AstralAdvancedMachineBlockEntity machine)
                    || machine.kind().family != AstralAdvancedMachineKind.Family.TREE) return;
            // Like removing a native beacon, release world trees; don't carry reusable stale world claims in an item.
            releaseClaims(machine);
        }
    }
}
