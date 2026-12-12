package com.example.mekanismmagic.integration.jade;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import mekanism.common.lib.security.BlockSecurityUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Adds only magic-specific status; Jade's native capability provider owns FE. */
public enum MagicMachineJadeProvider
        implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "machine");

    @Override
    public boolean shouldRequestData(BlockAccessor accessor) {
        return accessor.getBlockEntity() instanceof IMekanismMagicAutomation;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        data.remove(MachineJadeData.KEY);
        var tile = accessor.getBlockEntity();
        if (!(tile instanceof IMekanismMagicAutomation)
                || accessor.getPlayer() == null
                || !BlockSecurityUtils.get().canAccess(accessor.getPlayer(),
                accessor.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile)) {
            return;
        }
        CompoundTag status = MachineJadeData.capture(tile);
        if (!status.isEmpty()) {
            data.put(MachineJadeData.KEY, status);
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor,
                              IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof IMekanismMagicAutomation)
                || !accessor.getServerData().contains(MachineJadeData.KEY, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag data = accessor.getServerData().getCompound(MachineJadeData.KEY);
        tooltip.add(Component.translatable("jade.mekanism_magic.state",
                data.contains("workStatus", Tag.TAG_STRING) ? universalStatus(data.getString("workStatus"))
                        : Component.translatable(data.getBoolean("active")
                                ? "jade.mekanism_magic.state.active" : "jade.mekanism_magic.state.idle")));
        if (data.contains("lanes", Tag.TAG_INT)) {
            tooltip.add(Component.translatable("jade.mekanism_magic.lanes",
                    data.getInt("workingLanes"), data.getInt("lanes"), data.getInt("progress")));
        } else if (data.getInt("progress") > 0) {
            tooltip.add(Component.translatable("jade.mekanism_magic.progress", data.getInt("progress")));
        }
        appendUniversalTooltip(tooltip, data, accessor.showDetails());
        if (data.contains("source", Tag.TAG_INT)) {
            tooltip.add(Component.translatable("jade.mekanism_magic.source",
                    data.getInt("source"), data.getInt("sourceCapacity")));
        }
        if (data.contains("aura", Tag.TAG_INT)) {
            tooltip.add(data.getBoolean("creativeAura")
                    ? Component.translatable("jade.mekanism_magic.aura_creative")
                    : Component.translatable("jade.mekanism_magic.aura",
                            data.getInt("aura"), data.getInt("auraCapacity")));
        }
        String[] essenceNames = {"aureal", "souls", "blood", "experience"};
        for (int channel = 0; channel < essenceNames.length; channel++) {
            if (data.contains("essence" + channel, Tag.TAG_INT)) {
                tooltip.add(Component.translatable("gui.mekanism_magic.essence_condenser.bank." + essenceNames[channel])
                        .append(": ").append(Component.translatable("gui.mekanism_magic.essence_condenser.balance",
                                data.getInt("essence" + channel), data.getInt("essenceCapacity" + channel))));
            }
        }
        if (data.getBoolean("ae")) {
            // Same status words as the machine's original AE popover.
            String state = data.getBoolean("online") ? "online"
                    : data.getBoolean("connected") ? "offline" : "disconnected";
            tooltip.add(Component.translatable("jade.mekanism_magic.ae",
                    Component.translatable("gui.mekanism_magic.ae_resource." + state)));
            if (!data.getBoolean("supply")) {
                tooltip.add(Component.translatable("gui.mekanism_magic.ae_resource.supply",
                        Component.translatable("gui.mekanism_magic.ae_resource.disabled")));
            }
        }
    }

    static void appendUniversalTooltip(ITooltip tooltip, CompoundTag data, boolean detailed) {
        if (data.contains("magic", Tag.TAG_INT)) {
            tooltip.add(Component.translatable("gui.mekanism_magic.universal.magic_detail",
                    data.getInt("magic"), data.getInt("magicCapacity")));
        }
        var tanks = data.getList("tanks", Tag.TAG_COMPOUND);
        for (int index = 0; index < tanks.size(); index++) {
            var tank = tanks.getCompound(index);
            var fluid = ResourceLocation.tryParse(tank.getString("fluid"));
            if (fluid == null) continue;
            BuiltInRegistries.FLUID.getOptional(fluid).ifPresent(type -> {
                var label = switch (tank.getString("role")) {
                    case "input" -> Component.translatable("jade.mekanism_magic.tank.input", tank.getInt("inputIndex"));
                    case "output" -> Component.translatable("jade.mekanism_magic.tank.output");
                    default -> Component.translatable("jade.mekanism_magic.tank.storage");
                };
                var contents = new FluidStack(type, tank.getInt("amount"));
                tooltip.add(Component.translatable("jade.mekanism_magic.tank", label, contents.getHoverName(),
                        contents.getAmount(), tank.getInt("capacity")));
            });
        }
        var lanes = data.getList("laneStatus", Tag.TAG_COMPOUND);
        if (!detailed && !lanes.isEmpty()) {
            tooltip.add(Component.translatable("jade.mekanism_magic.lane_details"));
        }
        if (!detailed) return;
        for (int index = 0; index < lanes.size(); index++) {
            var lane = lanes.getCompound(index);
            tooltip.add(Component.translatable("jade.mekanism_magic.lane", index + 1,
                    universalStatus(lane.getString("status")), lane.getInt("progress")));
        }
    }

    private static Component universalStatus(String status) {
        return Component.translatable("gui.mekanism_magic.universal.state." + status);
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
