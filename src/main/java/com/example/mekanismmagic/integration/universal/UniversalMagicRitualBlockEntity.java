package com.example.mekanismmagic.integration.universal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class UniversalMagicRitualBlockEntity extends UniversalMagicMachineBlockEntity {
    public UniversalMagicRitualBlockEntity(BlockPos position, BlockState state) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_BLOCK.get()
                .builtInRegistryHolder(), position, state);
    }

    @Override
    public UniversalMachineProfile getProfile() {
        return UniversalMachineProfile.RITUAL;
    }
}
