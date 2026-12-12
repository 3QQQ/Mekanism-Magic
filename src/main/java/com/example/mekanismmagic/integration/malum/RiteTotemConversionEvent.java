package com.example.mekanismmagic.integration.malum;

import com.sammy.malum.common.worldevent.UnchainedTotemConversionWorldEvent;
import com.sammy.malum.common.worldgen.blight.BlightFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import team.lodestar.lodestone.handlers.WorldEventHandler;

import java.util.List;
import java.util.UUID;

/** Native blight waves; their totem conversion edits the paid internal poles, never replaces the machine. */
public final class RiteTotemConversionEvent extends UnchainedTotemConversionWorldEvent {
    private UUID token;
    private int part;
    public RiteTotemConversionEvent() { type = MalumRegistries.RITE_TOTEM_CONVERSION.get(); }
    @Override public void tick(net.minecraft.world.level.Level level) {
        if (level instanceof ServerLevel server) {
            if (position == null || !server.hasChunkAt(position)) return;
            if (!(server.getBlockEntity(position) instanceof SpiritRiteEngineBlockEntity machine)) { end(level); return; }
            var actor = machine.operator(server); if (actor == null) return;
            // Native radius is at most 8, covering extends radius + 3, and its surface walk
            // can inspect Y -13..Y +10. Check every touched column before the native builder.
            for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                BlockPos column = position.offset(x, 0, z);
                if (!machine.permitted(actor, column)) return;
            }
        }
        super.tick(level);
    }
    @Override public void createBlight(ServerLevel level, int intensity) {
        if (!(level.getBlockEntity(position) instanceof SpiritRiteEngineBlockEntity machine) || token == null) { end(level); return; }
        // A resumed machine can meet an older persisted event. Its shared part ledger permits one
        // real blight wave per stage, instead of duplicating side effects when normal unloads overlap.
        if (machine.conversionStep(token, part) && !machine.isRemoved() && level.getBlockEntity(position) == machine) {
            // Calling super.createBlight would overwrite this enclosure with the old totem base.
            // Preserve the genuine native blight generator and per-pole 40% side-spike behavior;
            // the five paid poles occupy this compressed machine, not five invisible world blocks.
            BlightFeature.generateBlight(level, position, false, intensity).place(level);
            if (part > 0) maybePlaceBlightedGunk(level, position, machine.getDirection());
        }
        part++;
    }
    @Override public void placeBlock(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (level.getBlockEntity(position) instanceof SpiritRiteEngineBlockEntity machine
                && machine.permitted(machine.operator(level), pos) && level.getBlockEntity(pos) == null) super.placeBlock(level, pos, state);
    }
    @Override protected void addAdditionalSaveData(CompoundTag data) { super.addAdditionalSaveData(data); if (token != null) data.putUUID("machineToken", token); data.putInt("machinePart", part); }
    @Override protected void readAdditionalSaveData(CompoundTag data) { super.readAdditionalSaveData(data); token = data.hasUUID("machineToken") ? data.getUUID("machineToken") : null; part = Math.clamp(data.getInt("machinePart"), 0, 6); }
    static void arm(ServerLevel level, BlockPos pos, UUID token, int part) {
        if (part >= 6) return;
        RiteTotemConversionEvent event = new RiteTotemConversionEvent(); event.token = token; event.part = part;
        WorldEventHandler.addWorldEvent(level, event.setPosition(pos).setData(List.of(1, 3, 5, 6, 7, 8).subList(part, 6), 4, 0));
    }
}
