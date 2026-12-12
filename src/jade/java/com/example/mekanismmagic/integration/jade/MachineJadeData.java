package com.example.mekanismmagic.integration.jade;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceHost;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalFluidInventory;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.WorkStatus;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceHost;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.Locale;

/** Read-only, bounded public status; never serializes machine inventories or save data. */
public final class MachineJadeData {
    public static final String KEY = "mekanism_magic_machine";

    private MachineJadeData() {
    }

    public static CompoundTag capture(BlockEntity tile) {
        CompoundTag data = new CompoundTag();
        if (!(tile instanceof IMekanismMagicAutomation)
                || !(tile instanceof TileEntityMekanism machine)
                || tile.isRemoved()) {
            return data;
        }
        data.putBoolean("active", machine.getActive());
        if (tile instanceof UniversalFactoryBlockEntity factory) {
            appendUniversalFactory(data, factory);
        } else if (tile instanceof NativeMagicMachineBlockEntity ordinary) {
            data.putInt("progress", percent(ordinary.getProgress(),
                    ordinary.getProgressRequired()));
        } else if (tile instanceof TileEntityFactory<?> factory) {
            appendFactoryProgress(data, factory.progress, factory.getTicksRequired());
        } else if (ModCompatibility.mekanismExtrasLoaded()) {
            ExtrasReadout.append(data, tile);
        }
        if (ModCompatibility.arsNouveauLoaded()) {
            SourceReadout.append(data, tile);
        }
        if (ModCompatibility.naturesAuraLoaded()) {
            AuraReadout.append(data, tile);
        }
        if (tile instanceof EssenceResourceHost essences) {
            for (int channel = 0; channel < EssenceResources.CHANNELS; channel++) {
                int capacity = essences.getEssenceCapacity(channel);
                if (capacity > 0) {
                    data.putInt("essence" + channel, Math.max(0, essences.getStoredEssence(channel)));
                    data.putInt("essenceCapacity" + channel, capacity);
                }
            }
        }
        if (tile instanceof UniversalMagicResourceHost host) {
            appendUniversalResources(data, tile, host);
        }
        var network = MachineAeResourceHooks.snapshot(tile);
        if (network.supported()) {
            data.putBoolean("ae", true);
            data.putBoolean("connected", network.connected());
            data.putBoolean("online", network.active());
            data.putBoolean("supply", network.enabled());
        }
        return data;
    }

    private static void appendUniversalFactory(CompoundTag data, UniversalFactoryBlockEntity factory) {
        int running = 0;
        int furthest = 0;
        ListTag lanes = new ListTag();
        for (int index = 0; index < factory.laneCount(); index++) {
            WorkStatus status = factory.getLaneStatus(index);
            int progress = (int) Math.floor(100 * factory.getLaneProgress(index));
            if (status == WorkStatus.RUNNING) running++;
            furthest = Math.max(furthest, progress);
            CompoundTag lane = new CompoundTag();
            lane.putString("status", status.name().toLowerCase(Locale.ROOT));
            lane.putInt("progress", progress);
            lanes.add(lane);
        }
        data.putString("workStatus", factory.getWorkStatus().name().toLowerCase(Locale.ROOT));
        data.putInt("workingLanes", running);
        data.putInt("lanes", lanes.size());
        data.putInt("progress", furthest);
        data.put("laneStatus", lanes);
    }

    private static void appendUniversalResources(CompoundTag data, BlockEntity tile, UniversalMagicResourceHost host) {
        var common = UniversalMagicResources.COMMON;
        int capacity = host.getResourceCapacity(common);
        if (capacity > 0) {
            data.putInt("magic", Math.max(0, host.getResource(common)));
            data.putInt("magicCapacity", capacity);
        }
        ListTag tanks = new ListTag();
        if (tile instanceof UniversalMagicResourceBlockEntity) {
            for (var fluid : List.of(UniversalMagicResources.STARLIGHT, UniversalMagicResources.WATER, UniversalMagicResources.LAVA)) {
                if (BuiltInRegistries.FLUID.get(fluid) != Fluids.EMPTY) {
                    appendTank(tanks, fluid, host.getResource(fluid), host.getResourceCapacity(fluid),
                            fluid.equals(UniversalMagicResources.STARLIGHT) ? "storage" : "output", 0);
                }
            }
        } else if (tile instanceof UniversalFactoryBlockEntity factory) {
            appendProcessTanks(tanks, factory.fluids());
        } else if (tile instanceof UniversalMagicMachineBlockEntity machine) {
            data.putString("workStatus", machine.getWorkStatus().name().toLowerCase(Locale.ROOT));
            appendProcessTanks(tanks, machine.fluids());
        }
        if (!tanks.isEmpty()) data.put("tanks", tanks);
    }

    private static void appendProcessTanks(ListTag data, UniversalFluidInventory fluids) {
        for (int index = 0; index <= UniversalFluidInventory.OUTPUT; index++) {
            var stack = fluids.stack(index);
            if (stack.isEmpty()) continue;
            boolean output = index == UniversalFluidInventory.OUTPUT;
            appendTank(data, BuiltInRegistries.FLUID.getKey(stack.getFluid()), stack.getAmount(),
                    UniversalFluidInventory.CAPACITY, output ? "output" : "input", output ? 0 : index + 1);
        }
    }

    private static void appendTank(ListTag data, ResourceLocation fluid, int amount, int capacity, String role, int inputIndex) {
        if (amount <= 0 || capacity <= 0) return;
        CompoundTag tank = new CompoundTag();
        tank.putString("fluid", fluid.toString());
        tank.putInt("amount", amount);
        tank.putInt("capacity", capacity);
        tank.putString("role", role);
        if (inputIndex > 0) tank.putInt("inputIndex", inputIndex);
        data.add(tank);
    }

    private static int percent(int progress, int required) {
        return (int) Math.min(100L, Math.max(0L, progress)
                * 100L / Math.max(1, required));
    }

    private static void appendFactoryProgress(CompoundTag data,
                                               int[] progress, int required) {
        int working = 0;
        int furthest = 0;
        for (int ticks : progress) {
            if (ticks > 0) working++;
            furthest = Math.max(furthest, percent(ticks, required));
        }
        data.putInt("progress", furthest);
        data.putInt("workingLanes", working);
        data.putInt("lanes", progress.length);
    }

    private static final class ExtrasReadout {
        private static void append(CompoundTag data, BlockEntity tile) {
            // Extras is a local compile-only integration, not a public core
            // build dependency. Read its stable public progress surface
            // without linking the Jade plugin to that optional binary.
            try {
                Object progress = tile.getClass().getField("progress").get(tile);
                Object required = tile.getClass().getMethod("getTicksRequired").invoke(tile);
                if (progress instanceof int[] lanes && required instanceof Integer ticks) {
                    appendFactoryProgress(data, lanes, ticks);
                }
            } catch (ReflectiveOperationException ignored) {
                // Non-factory machines still retain their active/idle readout.
            }
        }
    }

    // Keep optional API types outside the common snapshot's verification/JIT boundary.
    private static final class SourceReadout {
        private static void append(CompoundTag data, BlockEntity tile) {
            if (tile instanceof com.hollingsworth.arsnouveau.api.source.ISourceTile source) {
                data.putInt("source", Math.max(0, source.getSource()));
                data.putInt("sourceCapacity", Math.max(0, source.getMaxSource()));
            }
        }
    }

    private static final class AuraReadout {
        private static void append(CompoundTag data, BlockEntity tile) {
            if (tile instanceof com.example.mekanismmagic.integration.naturesaura.AuraSideModeHost aura) {
                data.putInt("aura", Math.max(0, aura.getStoredAura()));
                data.putInt("auraCapacity", Math.max(0, aura.getAuraCapacity()));
                data.putBoolean("creativeAura", aura.isCreativeAuraActive());
            }
        }
    }
}
