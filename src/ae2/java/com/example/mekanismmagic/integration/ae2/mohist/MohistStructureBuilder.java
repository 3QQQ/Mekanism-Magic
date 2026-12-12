package com.example.mekanismmagic.integration.ae2.mohist;

import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.List;

final class MohistStructureBuilder {
    enum Status { NONE, COMPLETE, BUILT, MISSING, OBSTRUCTED, UNLOADED, PROTECTED, FAILED }

    record Result(Status status, int detail, int amount) {
        Result(Status status) { this(status, 0, 0); }
    }

    private record Placement(BlockPos pos, BlockState state) { }

    private MohistStructureBuilder() { }

    static Result build(ServerPlayer player, MohistCoreBlockEntity core) {
        var level = player.serverLevel();
        var origin = core.getBlockPos();
        var front = core.front();
        if (!player.getAbilities().mayBuild || player.isSpectator() || !level.mayInteract(player, origin)) {
            return new Result(Status.PROTECTED);
        }
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots) return new Result(Status.FAILED);

        var parts = MohistStructure.Part.values();
        int[] required = new int[parts.length];
        var plan = new ArrayList<Placement>();
        var cells = MohistStructure.cells();
        for (int index = 0; index < cells.size(); index++) {
            var cell = cells.get(index);
            var pos = MohistStructure.worldPos(origin, front, cell);
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) return new Result(Status.UNLOADED, index, 0);
            var block = MohistStructure.blockFor(cell.part());
            var current = level.getBlockState(pos);
            if (current.is(block)) continue;
            var state = block.defaultBlockState();
            if (!current.isAir() || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
                return new Result(Status.OBSTRUCTED, index, 0);
            }
            if (!level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(block))) {
                return new Result(Status.PROTECTED);
            }
            plan.add(new Placement(pos, state));
            required[cell.part().ordinal()]++;
        }
        if (plan.isEmpty()) return new Result(Status.COMPLETE);

        var stock = player.getInventory().items;
        boolean survival = !player.getAbilities().instabuild;
        if (survival) {
            var failure = shortage(stock, parts, required);
            if (failure != null) return failure;
        }

        var applied = new ArrayList<BlockSnapshot>(plan.size());
        boolean committed = false;
        try {
            // Delay neighbor updates until the placement event and inventory checks succeed.
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (var placement : plan) {
                var pos = placement.pos();
                if (!level.getBlockState(pos).isAir()) return new Result(Status.FAILED);
                applied.add(BlockSnapshot.create(level.dimension(), level, pos, flags));
                if (!level.setBlock(pos, placement.state(), flags)) return new Result(Status.FAILED);
            }

            var against = level.getBlockState(origin.below());
            var event = applied.size() == 1 ? new BlockEvent.EntityPlaceEvent(applied.getFirst(), against, player)
                    : new BlockEvent.EntityMultiPlaceEvent(List.copyOf(applied), against, player);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) return new Result(Status.PROTECTED);
            if (core.isRemoved() || level.getBlockEntity(origin) != core || core.front() != front
                    || MohistStructure.missing(level, origin, front) != 0) return new Result(Status.FAILED);

            if (survival) {
                var failure = shortage(stock, parts, required);
                if (failure != null) return failure;
                for (var part : parts) {
                    var item = MohistStructure.blockFor(part).asItem();
                    int remaining = required[part.ordinal()];
                    for (var stack : stock) {
                        if (remaining == 0) break;
                        if (!stack.is(item)) continue;
                        int used = Math.min(stack.getCount(), remaining);
                        stack.shrink(used);
                        remaining -= used;
                    }
                }
                player.getInventory().setChanged();
            }
            committed = true;
        } catch (RuntimeException failure) {
            MekanismMagic.LOGGER.error("Failed to assemble Mohist structure at {}", origin, failure);
            return new Result(Status.FAILED);
        } finally {
            if (!committed) restore(level, applied);
        }

        for (var placement : plan) level.updateNeighborsAt(placement.pos(), placement.state().getBlock());
        return new Result(Status.BUILT, 0, plan.size());
    }

    private static Result shortage(List<ItemStack> stock, MohistStructure.Part[] parts, int[] required) {
        for (var part : parts) {
            int remaining = required[part.ordinal()];
            if (remaining == 0) continue;
            var item = MohistStructure.blockFor(part).asItem();
            for (var stack : stock) if (stack.is(item)) remaining -= stack.getCount();
            if (remaining > 0) return new Result(Status.MISSING, part.ordinal(), remaining);
        }
        return null;
    }

    private static void restore(ServerLevel level, List<BlockSnapshot> snapshots) {
        level.restoringBlockSnapshots = true;
        try {
            for (var snapshot : snapshots.reversed()) {
                try {
                    if (!snapshot.restore(Block.UPDATE_ALL)) {
                        MekanismMagic.LOGGER.error("Could not restore Mohist construction position {}", snapshot.getPos());
                    }
                } catch (RuntimeException failure) {
                    MekanismMagic.LOGGER.error("Could not restore Mohist construction position {}", snapshot.getPos(), failure);
                }
            }
        } finally {
            level.restoringBlockSnapshots = false;
        }
    }
}
