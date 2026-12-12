package com.example.mekanismmagic.integration.ae2.mohist;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** North-up plan of the real multiblock. Hovering a missing column points to the actual block to place. */
final class MohistStructurePlan {
    static final int X = 40, Y = 32, WIDTH = 131, HEIGHT = 128;
    private static final int PITCH = 5;
    private static final List<Column> FOOTPRINT = footprint();

    private enum Mark { BASE, BRACE, RAIL, CONTROLLER, INSTALLED_VAULT, OPTIONAL, MISSING, UNKNOWN }

    private record Column(BlockPos local, List<MohistStructure.Cell> parts, int bank) { }
    private record Spot(BlockPos position, Mark mark, MohistStructure.Part part, int bank) { }

    private List<Spot> spots = List.of();
    private int minX, minZ, gridX, gridY;
    private int missing = Integer.MIN_VALUE;
    private long nextScan;

    private static List<Column> footprint() {
        var columns = new LinkedHashMap<BlockPos, List<MohistStructure.Cell>>();
        for (var cell : MohistStructure.cells()) {
            columns.computeIfAbsent(new BlockPos(cell.x(), 0, cell.z()), ignored -> new ArrayList<>()).add(cell);
        }
        var banks = new LinkedHashMap<BlockPos, Integer>();
        var sockets = MohistStructure.vaultSockets();
        for (int bank = 0; bank < sockets.size(); bank++) {
            var socket = sockets.get(bank);
            var key = new BlockPos(socket.x(), 0, socket.z());
            banks.put(key, bank);
            columns.computeIfAbsent(key, ignored -> new ArrayList<>());
        }
        columns.computeIfAbsent(BlockPos.ZERO, ignored -> new ArrayList<>());
        var result = new ArrayList<Column>();
        columns.forEach((pos, cells) -> {
            cells.sort(Comparator.comparingInt(MohistStructure.Cell::y).reversed());
            result.add(new Column(pos, List.copyOf(cells), banks.getOrDefault(pos, -1)));
        });
        return List.copyOf(result);
    }

    void update(@Nullable Level level, BlockPos controller, int reportedMissing) {
        if (level == null || (!spots.isEmpty() && level.getGameTime() < nextScan && reportedMissing == missing)) return;
        nextScan = level.getGameTime() + 10;
        missing = reportedMissing;
        var facing = level.getBlockState(controller).getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(Direction.NORTH);
        var next = new ArrayList<Spot>(FOOTPRINT.size());
        int lowX = Integer.MAX_VALUE, highX = Integer.MIN_VALUE, lowZ = Integer.MAX_VALUE, highZ = Integer.MIN_VALUE;
        for (var column : FOOTPRINT) {
            var spot = inspect(level, controller, facing, column);
            var pos = spot.position();
            next.add(spot);
            lowX = Math.min(lowX, pos.getX());
            highX = Math.max(highX, pos.getX());
            lowZ = Math.min(lowZ, pos.getZ());
            highZ = Math.max(highZ, pos.getZ());
        }
        spots = next;
        minX = lowX;
        minZ = lowZ;
        gridX = X + (WIDTH - (highX - lowX + 1) * PITCH) / 2;
        gridY = Y + 16 + (HEIGHT - 22 - (highZ - lowZ + 1) * PITCH) / 2;
    }

    private static Spot inspect(Level level, BlockPos origin, Direction front, Column column) {
        for (var cell : column.parts()) {
            var pos = MohistStructure.worldPos(origin, front, cell);
            if (!level.hasChunkAt(pos)) return new Spot(pos, Mark.UNKNOWN, cell.part(), column.bank());
            if (!level.getBlockState(pos).is(MohistStructure.blockFor(cell.part()))) {
                return new Spot(pos, Mark.MISSING, cell.part(), column.bank());
            }
        }
        if (column.local().equals(BlockPos.ZERO)) {
            return new Spot(origin, Mark.CONTROLLER, null, -1);
        }
        if (column.bank() >= 0) {
            var socket = MohistStructure.vaultSockets().get(column.bank());
            var pos = MohistStructure.worldPos(origin, front, socket);
            if (!level.hasChunkAt(pos)) return new Spot(pos, Mark.UNKNOWN, socket.part(), column.bank());
            var mark = level.getBlockState(pos).is(MohistContent.VAULT_BLOCK.get()) ? Mark.INSTALLED_VAULT : Mark.OPTIONAL;
            return new Spot(pos, mark, socket.part(), column.bank());
        }
        var top = column.parts().getFirst();
        var mark = switch (top.part()) {
            case BASE -> Mark.BASE;
            case AXIS -> Mark.BRACE;
            case ARC -> Mark.RAIL;
            case VAULT -> Mark.INSTALLED_VAULT;
        };
        return new Spot(MohistStructure.worldPos(origin, front, top), mark, top.part(), column.bank());
    }

    void draw(GuiGraphics g, Font font, int mouseX, int mouseY) {
        MohistConsoleSkin.well(g, X, Y, WIDTH, HEIGHT);
        g.drawString(font, MohistScreen.label("plan_view"), X + 7, Y + 5, MohistConsoleSkin.MUTED, false);
        int compass = X + WIDTH - 17;
        g.fill(compass, Y + 6, compass + 1, Y + 12, MohistConsoleSkin.JADE);
        g.fill(compass - 1, Y + 7, compass + 2, Y + 8, MohistConsoleSkin.JADE);
        g.drawString(font, "N", compass + 4, Y + 5, MohistConsoleSkin.MUTED, false);
        for (int x = gridX - PITCH; x < X + WIDTH - 4; x += PITCH * 2) {
            for (int y = gridY - PITCH; y < Y + HEIGHT - 3; y += PITCH * 2) {
                g.fill(x, y, x + 1, y + 1, 0xff3b504a);
            }
        }
        int targetX = -1, targetY = -1;
        for (var spot : spots) {
            int x = gridX + (spot.position().getX() - minX) * PITCH;
            int y = gridY + (spot.position().getZ() - minZ) * PITCH;
            if (mouseX >= x && mouseX < x + PITCH && mouseY >= y && mouseY < y + PITCH) {
                g.fill(x - 1, y - 1, x + PITCH, y + PITCH, MohistConsoleSkin.PAPER);
            }
            symbol(g, x, y, spot.mark());
            if (missing == 1 && spot.mark() == Mark.MISSING) {
                targetX = x;
                targetY = y;
            }
        }
        if (targetX >= 0) {
            g.hLine(targetX - 2, targetX, targetY - 2, MohistConsoleSkin.ALERT);
            g.vLine(targetX - 2, targetY - 2, targetY, MohistConsoleSkin.ALERT);
            g.hLine(targetX + 3, targetX + 5, targetY + 5, MohistConsoleSkin.ALERT);
            g.vLine(targetX + 5, targetY + 3, targetY + 5, MohistConsoleSkin.ALERT);
        }
    }

    private static void symbol(GuiGraphics g, int x, int y, Mark mark) {
        int color = switch (mark) {
            case BASE -> 0xff3b5953;
            case BRACE -> 0xff879f89;
            case RAIL -> 0xff79998d;
            case CONTROLLER -> MohistConsoleSkin.PAPER;
            case INSTALLED_VAULT -> MohistConsoleSkin.JADE;
            case OPTIONAL -> MohistConsoleSkin.GOLD;
            case MISSING -> MohistConsoleSkin.ALERT;
            case UNKNOWN -> 0xff49504e;
        };
        g.fill(x, y, x + 4, y + 4, color);
        if (mark == Mark.OPTIONAL) g.fill(x + 1, y + 1, x + 3, y + 3, 0xff20302a);
        if (mark == Mark.MISSING) {
            g.fill(x + 1, y + 1, x + 2, y + 2, 0xff793e35);
            g.fill(x + 2, y + 2, x + 3, y + 3, 0xff793e35);
        }
        if (mark == Mark.INSTALLED_VAULT || mark == Mark.CONTROLLER) {
            g.hLine(x + 1, x + 2, y + 2, 0xff345549);
        }
    }

    List<Component> tooltip(int mouseX, int mouseY) {
        int dx = mouseX - gridX, dz = mouseY - gridY;
        if (dx < 0 || dz < 0 || mouseX >= X + WIDTH || mouseY >= Y + HEIGHT) return List.of();
        for (var spot : spots) {
            var pos = spot.position();
            if (pos.getX() - minX != dx / PITCH || pos.getZ() - minZ != dz / PITCH) continue;
            var text = switch (spot.mark()) {
                case CONTROLLER -> MohistContent.CORE_BLOCK.get().getName();
                case OPTIONAL -> MohistScreen.label("optional_vault", spot.bank() + 1);
                case INSTALLED_VAULT -> MohistScreen.label("vault_number", spot.bank() + 1);
                case MISSING -> MohistScreen.label("missing_part", MohistStructure.blockFor(spot.part()).getName());
                case UNKNOWN -> MohistScreen.label("unloaded_short");
                default -> MohistStructure.blockFor(spot.part()).getName();
            };
            return List.of(text, Component.literal(pos.toShortString()).withStyle(ChatFormatting.GRAY));
        }
        return List.of();
    }

    static void legend(GuiGraphics g, Font font, int x, int y) {
        int cursor = legendEntry(g, font, x, y, Mark.RAIL, "plan_installed");
        cursor = legendEntry(g, font, cursor, y, Mark.MISSING, "plan_missing");
        legendEntry(g, font, cursor, y, Mark.OPTIONAL, "plan_optional");
    }

    private static int legendEntry(GuiGraphics g, Font font, int x, int y, Mark mark, String name) {
        var label = MohistScreen.label(name);
        symbol(g, x, y + 2, mark);
        g.drawString(font, label, x + 7, y, MohistConsoleSkin.MUTED, false);
        return x + font.width(label) + 18;
    }
}
