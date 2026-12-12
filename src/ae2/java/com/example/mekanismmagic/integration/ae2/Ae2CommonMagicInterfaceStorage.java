package com.example.mekanismmagic.integration.ae2;

import appeng.api.AECapabilities;
import appeng.api.behaviors.GenericInternalInventory;
import appeng.api.config.Actionable;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.universal.CommonMagicTransport;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

/** Pipe view of the actual configured common-point slots in a native ME Interface. */
final class Ae2CommonMagicInterfaceStorage implements CommonMagicTransport.Port {
    private final GenericInternalInventory inventory;

    private Ae2CommonMagicInterfaceStorage(GenericInternalInventory inventory) {
        this.inventory = inventory;
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (id == null || MekanismMagic.MOD_ID.equals(id.getNamespace())
                    || !event.isBlockRegistered(AECapabilities.GENERIC_INTERNAL_INV, block)) continue;
            event.registerBlock(CommonMagicTransport.CAPABILITY, Ae2CommonMagicInterfaceStorage::create, block);
        }
    }

    private static @Nullable CommonMagicTransport.Port create(Level level, BlockPos position,
            BlockState state, @Nullable BlockEntity tile, @Nullable Direction side) {
        if (level.isClientSide()) return null;
        var inventory = level.getCapability(AECapabilities.GENERIC_INTERNAL_INV, position, state, tile, side);
        return inventory == null ? null : new Ae2CommonMagicInterfaceStorage(inventory);
    }

    @Override public boolean canReceive() { return true; }
    @Override public boolean canExtract() { return true; }

    @Override
    public int receive(int requested, boolean simulate) {
        return transfer(requested, simulate, true);
    }

    @Override
    public int extract(int requested, boolean simulate) {
        return transfer(requested, simulate, false);
    }

    private int transfer(int requested, boolean simulate, boolean insert) {
        if (requested <= 0) return 0;
        var key = MagicResourceKeys.key(UniversalMagicResources.COMMON);
        if (key == null) return 0;
        var mode = simulate ? Actionable.SIMULATE : Actionable.MODULATE;
        if (!simulate) inventory.beginBatch();
        try {
            int remaining = requested;
            for (int slot = 0; slot < inventory.size() && remaining > 0; slot++) {
                long transferred = insert
                        ? inventory.insert(slot, key, remaining, mode)
                        : inventory.extract(slot, key, remaining, mode);
                remaining -= (int) Math.clamp(transferred, 0L, remaining);
            }
            return requested - remaining;
        } finally {
            if (!simulate) inventory.endBatch();
        }
    }
}
