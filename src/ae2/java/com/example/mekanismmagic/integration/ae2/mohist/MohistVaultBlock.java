package com.example.mekanismmagic.integration.ae2.mohist;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class MohistVaultBlock extends Block {
    public static final MapCodec<MohistVaultBlock> CODEC = simpleCodec(MohistVaultBlock::new);

    MohistVaultBlock(Properties properties) { super(properties); }

    @Override protected MapCodec<MohistVaultBlock> codec() { return CODEC; }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer server)) return InteractionResult.PASS;
        var link = MohistStructure.vaultLink(level, pos);
        if (link != null) {
            link.core().openVault(server, link.bank(), pos);
        } else {
            server.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mekanism_magic.mohist.no_controller"), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
        super.onPlace(state, level, pos, previous, moving);
        if (!level.isClientSide && !previous.is(this)) {
            var link = MohistStructure.vaultLink(level, pos);
            if (link != null) link.core().refreshVaults();
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!level.isClientSide && !replacement.is(this)) {
            var link = MohistStructure.vaultLink(level, pos);
            if (link != null) link.core().releaseVault(link.bank(), pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}
