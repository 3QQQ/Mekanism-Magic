package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineNetworkLifecycleHooks;
import hellfirepvp.astralsorcery.common.lib.DataAS;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkLevelHelper;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHelper;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import net.minecraft.server.level.ServerLevel;

/** Uses the real native forwarding receiver; retains no tile references and owns no AE node. */
public final class AstralImmersionStarlightReceiver implements MachineNetworkLifecycleHooks.Handler {
    private AstralImmersionStarlightReceiver() { }
    public static void register() { MachineNetworkLifecycleHooks.register(new AstralImmersionStarlightReceiver()); }
    public static void ensure(StarlightImmersionVatBlockEntity tile, ServerLevel level) {
        if (tile.isRemoved() || level.getBlockEntity(tile.getBlockPos()) != tile) return;
        var helper = StarlightNetworkLevelHelper.get(level);
        if (!helper.hasNode(tile.getBlockPos())) {
            DataAS.DOMAIN_AS.getData(level, DataAS.KEY_STARLIGHT_NETWORK_DATA).addTransmissionNode(new ForwardingStarlightReceiverNode(tile.getBlockPos()));
        }
    }
    @Override public void onBlockRemoved(NativeMagicMachineBlockEntity tile) {
        if (!(tile instanceof StarlightImmersionVatBlockEntity) || !(tile.getLevel() instanceof ServerLevel level)) return;
        var helper = StarlightNetworkLevelHelper.get(level);
        helper.getNode(tile.getBlockPos()).filter(ForwardingStarlightReceiverNode.class::isInstance).ifPresent(node -> {
            DataAS.DOMAIN_AS.getData(level, DataAS.KEY_STARLIGHT_NETWORK_DATA).removeTransmissionNode(tile.getBlockPos());
            StarlightTransmissionLevelHelper.getInstance().getHandler(level).ifPresent(handler -> handler.notifyNodeChange(node));
        });
    }
}
