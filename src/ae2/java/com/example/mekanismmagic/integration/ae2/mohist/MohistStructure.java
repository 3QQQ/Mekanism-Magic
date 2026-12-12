package com.example.mekanismmagic.integration.ae2.mohist;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class MohistStructure {
    public enum Part { BASE, AXIS, ARC, VAULT }
    public record Cell(int x, int y, int z, Part part) { }

    private static final List<Cell> VAULTS = List.of(new Cell(3, 0, 1, Part.VAULT), new Cell(-3, 0, 2, Part.VAULT),
            new Cell(-6, 0, 8, Part.VAULT), new Cell(6, 0, 8, Part.VAULT));
    private static final List<Cell> CELLS = makePlan();

    private MohistStructure() { }

    public static List<Cell> cells() { return CELLS; }

    public static Block blockFor(Part part) {
        return switch (part) {
            case BASE -> MohistContent.BASE_BLOCK.get();
            case AXIS -> MohistContent.AXIS_BLOCK.get();
            case ARC -> MohistContent.ARC_BLOCK.get();
            case VAULT -> MohistContent.VAULT_BLOCK.get();
        };
    }

    public static BlockPos worldPos(BlockPos controller, Direction front, Cell cell) {
        return controller.relative(front.getClockWise(), cell.x()).above(cell.y())
                .relative(front.getOpposite(), cell.z());
    }

    static List<Cell> vaultSockets() { return VAULTS; }

    @org.jetbrains.annotations.Nullable
    static VaultLink vaultLink(Level level, BlockPos vault) {
        for (int bank = 0; bank < VAULTS.size(); bank++) {
            var offset = VAULTS.get(bank);
            for (var front : Direction.Plane.HORIZONTAL) {
                var controller = vault.relative(front.getClockWise(), -offset.x()).above(-offset.y())
                        .relative(front.getOpposite(), -offset.z());
                if (level.hasChunkAt(controller) && level.getBlockEntity(controller) instanceof MohistCoreBlockEntity core
                        && core.front() == front) return new VaultLink(core, bank);
            }
        }
        return null;
    }

    static int installedVaults(Level level, MohistCoreBlockEntity core) {
        int mask = 0;
        for (int bank = 0; bank < VAULTS.size(); bank++) {
            var position = worldPos(core.getBlockPos(), core.front(), VAULTS.get(bank));
            if (!level.hasChunkAt(position) || !level.getBlockState(position).is(MohistContent.VAULT_BLOCK.get())) continue;
            var link = vaultLink(level, position);
            if (link != null && link.core() == core && link.bank() == bank) mask |= 1 << bank;
        }
        return mask;
    }

    record VaultLink(MohistCoreBlockEntity core, int bank) { }

    private record Required(BlockPos pos, Block block) { }
    private record Region(ChunkPos chunk, List<Required> required) { }

    /** Only the geometry is reusable. A broken block or unloaded chunk must reject the very next order. */
    record Probe(Direction front, List<Region> regions) {
        int missing(ServerLevel level) {
            int missing = 0;
            for (var region : regions) {
                var pos = region.chunk();
                var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                if (chunk == null) return -1;
                for (var cell : region.required()) {
                    if (!chunk.getBlockState(cell.pos()).is(cell.block())) missing++;
                }
            }
            return missing;
        }
    }

    static Probe probe(BlockPos controller, Direction front) {
        var byChunk = new LinkedHashMap<ChunkPos, List<Required>>();
        for (var cell : CELLS) {
            var pos = worldPos(controller, front, cell);
            byChunk.computeIfAbsent(new ChunkPos(pos), ignored -> new ArrayList<>()).add(new Required(pos, blockFor(cell.part())));
        }
        return new Probe(front, byChunk.entrySet().stream().map(entry -> new Region(entry.getKey(), List.copyOf(entry.getValue()))).toList());
    }

    static int missing(Level level, BlockPos controller, Direction front) {
        int missing = 0;
        for (Cell cell : CELLS) {
            BlockPos pos = worldPos(controller, front, cell);
            if (!level.hasChunkAt(pos)) return -1;
            if (!level.getBlockState(pos).is(blockFor(cell.part()))) missing++;
        }
        return missing;
    }

    static boolean isBearing(Part part) { return part == Part.ARC || part == Part.AXIS; }

    static void fitBearings(net.minecraft.server.level.ServerLevel level, BlockPos controller, Direction facing, boolean fitted) {
        for (var cell : CELLS) {
            if (!isBearing(cell.part())) continue;
            var pos = worldPos(controller, facing, cell);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(blockFor(cell.part())) || fitted == state.getValue(MohistBearingBlock.FITTED)) continue;
            if (!fitted && hasFormedController(level, pos, cell.part(), controller)) continue;
            level.setBlock(pos, state.setValue(MohistBearingBlock.FITTED, fitted), Block.UPDATE_CLIENTS);
            if (fitted) level.scheduleTick(pos, state.getBlock(), MohistBearingBlock.checkDelay(pos));
        }
    }

    static boolean hasFormedController(Level level, BlockPos pos, Part part, @org.jetbrains.annotations.Nullable BlockPos excluded) {
        for (var cell : CELLS) {
            if (cell.part() != part) continue;
            for (var front : Direction.Plane.HORIZONTAL) {
                var controller = pos.relative(front.getClockWise(), -cell.x()).above(-cell.y())
                        .relative(front.getOpposite(), -cell.z());
                if (controller.equals(excluded) || !level.hasChunkAt(controller)) continue;
                var state = level.getBlockState(controller);
                if (state.is(MohistContent.CORE_BLOCK.get()) && state.getValue(MohistCoreBlock.FORMED)
                        && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING) == front) return true;
            }
        }
        return false;
    }

    private static List<Cell> makePlan() {
        var plan = new LinkedHashMap<BlockPos, Cell>();
        // The z offset places the control panel on the front edge of the pad.
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) {
                int diagonal = Math.abs(x) + Math.abs(z);
                if (diagonal <= 11) put(plan, x, -1, z + 8, Part.BASE);
                if (diagonal == 11 || diagonal <= 11 && (Math.abs(x) == 7 || Math.abs(z) == 7)) {
                    put(plan, x, 0, z + 8, Part.BASE);
                }
            }
        }
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{-1, 1}) {
                for (int y = 0; y < 5; y++) {
                    put(plan, x * (6 - y / 2), y, z * (6 - y / 2) + 8, Part.AXIS);
                }
            }
        }
        // Three fixed octagonal ribs follow different planes around the core.
        for (int step = 0; step < 72; step++) {
            double angle = Math.PI * 2 * step / 72;
            int x = (int) Math.round(8.6 * Math.cos(angle));
            int z = (int) Math.round(8.6 * Math.sin(angle));
            if (Math.abs(x) + Math.abs(z) > 12) {
                x -= Integer.signum(x);
                z -= Integer.signum(z);
            }
            put(plan, x, 6, z + 8, Part.ARC);
            if (step % 36 < 26) {
                put(plan, x, 6 + Math.round(z * .53F), z + 8, Part.ARC);
                put(plan, x, 6 - Math.round(x * .53F), z + 8, Part.ARC);
            }
        }
        put(plan, -1, 0, 0, Part.BASE);
        put(plan, 1, 0, 0, Part.BASE);
        var primaryVault = VAULTS.getFirst();
        put(plan, primaryVault.x(), primaryVault.y(), primaryVault.z(), primaryVault.part());
        return List.copyOf(plan.values());
    }

    private static void put(java.util.Map<BlockPos, Cell> plan, int x, int y, int z, Part part) {
        plan.put(new BlockPos(x, y, z), new Cell(x, y, z, part));
    }
}
