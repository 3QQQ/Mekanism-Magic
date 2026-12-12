package com.example.mekanismmagic.integration.goety;

import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.Machine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.gameevent.GameEventListener;
import org.jetbrains.annotations.Nullable;

/** The actual machine is the death-event listener. No hidden original altar is constructed. */
public final class DarkRitualMatrixBlock extends BlockTile<DarkRitualMatrixBlockEntity, Machine<DarkRitualMatrixBlockEntity>> {
    public DarkRitualMatrixBlock(Machine<DarkRitualMatrixBlockEntity> type, BlockBehaviour.Properties properties) { super(type, properties.noOcclusion()); }
    @Override public @Nullable GameEventListener getListener(ServerLevel level, BlockEntity tile) {
        return tile instanceof DarkRitualMatrixBlockEntity machine ? machine : null;
    }
}
