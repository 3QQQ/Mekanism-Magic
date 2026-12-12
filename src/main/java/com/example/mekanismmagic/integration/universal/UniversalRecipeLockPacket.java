package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record UniversalRecipeLockPacket(BlockPos pos, ResourceLocation recipe, ResourceLocation branch) implements CustomPacketPayload {
    public static final Type<UniversalRecipeLockPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lock_universal_recipe"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UniversalRecipeLockPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, UniversalRecipeLockPacket::pos,
            ResourceLocation.STREAM_CODEC, UniversalRecipeLockPacket::recipe,
            ResourceLocation.STREAM_CODEC, UniversalRecipeLockPacket::branch, UniversalRecipeLockPacket::new);

    @Override public Type<UniversalRecipeLockPacket> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> packet.apply(context.player())));
    }

    boolean apply(Player player) {
        // An open, accessible menu is the authority, not a packet-supplied block lookup.
        if (!(player.containerMenu instanceof MekanismTileContainer<?> menu)
                || !menu.getTileEntity().getBlockPos().equals(pos) || !UniversalProductionControls.canChangeMode(menu, player)) return false;
        return switch (menu.getTileEntity()) {
            case UniversalMagicMachineBlockEntity machine when !machine.isMatrix() -> machine.lockFromCatalog(recipe, branch);
            case UniversalFactoryBlockEntity factory -> factory.lockFromCatalog(recipe, branch);
            default -> false;
        };
    }
}
