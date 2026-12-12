package com.example.mekanismmagic.integration.universal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class UniversalMagicAssemblyBlockEntity extends UniversalMagicMachineBlockEntity {
    public UniversalMagicAssemblyBlockEntity(BlockPos position, BlockState state) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get()
                .builtInRegistryHolder(), position, state);
    }

    @Override
    public UniversalMachineProfile getProfile() {
        return UniversalMachineProfile.ASSEMBLY;
    }
}
