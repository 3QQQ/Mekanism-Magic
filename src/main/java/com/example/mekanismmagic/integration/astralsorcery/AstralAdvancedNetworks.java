package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineNetworkLifecycleHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResourceCapabilities;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.DataAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNetworkHelper;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNode;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenRequestChain;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenRequestHelper;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkLevelHelper;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHelper;
import hellfirepvp.astralsorcery.common.tile.network.FocusCrystalSourceNode;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import mekanism.api.Action;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;
import java.util.Set;

/** Actual native network nodes, plus the native pure collector formula over a real retained crystal. */
public final class AstralAdvancedNetworks implements MachineNetworkLifecycleHooks.Handler {
    private AstralAdvancedNetworks() { }
    public static void register() {
        MachineNetworkLifecycleHooks.register(new AstralAdvancedNetworks());
        LumenResources.registerColors(id -> {
            var lumen = AstralLumenBuffer.resolve(id); return lumen == null ? 0x88DDFF : lumen.getColor(0).getColor();
        });
    }
    public static void ensure(AstralAdvancedMachineBlockEntity machine) {
        var level = machine.server(); if (!machine.live()) return;
        if (!StarlightNetworkLevelHelper.get(level).hasNode(machine.getBlockPos()))
            DataAS.DOMAIN_AS.getData(level, DataAS.KEY_STARLIGHT_NETWORK_DATA).addTransmissionNode(new ForwardingStarlightReceiverNode(machine.getBlockPos()));
        var node = LumenNetworkHelper.getNode(level, machine.getBlockPos()).orElseGet(() -> LumenNetworkHelper.createNode(level,
                machine.getBlockPos(), machine.getBlockPos().getCenter(), machine.kind().producesLumen()
                        ? LumenNode.ConnectionType.SOURCE : LumenNode.ConnectionType.RECEIVER).orElse(null));
        if (node != null && machine.kind().producesLumen()) {
            var type = AstralLumenBuffer.resolve(machine.selectedLumenId());
            if (type != null && !node.getProvidedLumenTypes().equals(Set.of(type))) LumenNetworkHelper.setNodeProvidedLumenTypes(level, node, Set.of(type));
        }
        if (machine.mayWork() && !machine.hasPending() && level.getGameTime() % 80 == 0) {
            for (var id : AstralAdvancedExecution.inputLumenTypes(machine)) {
                var type = AstralLumenBuffer.resolve(id); if (type == null) continue;
                int room = AstralAdvancedMachineBlockEntity.LUMEN_CAPACITY - machine.lumen().amount(type);
                if (room <= 0) continue;
                LumenStack requested = type.stack(Math.min(200, room));
                if (node == null) continue;
                // Position-based native requests collect our own registered receiver as a relay candidate;
                // their visibility helper uses Set.of(start,end), so a same-position pair throws.
                // The actual-node overload searches native linked positions, which explicitly exclude self.
                Optional<LumenRequestChain> request = machine.kind().family == AstralAdvancedMachineKind.Family.ALCHEMY
                        ? LumenRequestHelper.requestDirect(level, node, requested, candidate -> !candidate.getPos().equals(machine.getBlockPos()))
                        : LumenRequestHelper.requestRelayed(level, node, requested, candidate -> !candidate.getPos().equals(machine.getBlockPos()));
                request.ifPresent(chain -> transfer(machine, chain, requested));
                if (!machine.live()) return;
            }
        }
        if (machine.mayWork() && machine.kind().hasFocusCrystal()) {
            var crystal = machine.stack(42);
            var attributes = crystal.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
            var constellation = crystal.getOrDefault(DataComponentsAS.ATTUNED_CONSTELLATION, AttunedConstellationComponent.EMPTY).getConstellation();
            if (AstralInternalFocalExecution.crystalConstellation(machine).isPresent() && !attributes.isEmpty() && constellation.isPresent()
                    && (machine.isInternalMode() || DataAS.DOMAIN_AS.getData(level, DataAS.KEY_FOCAL_POINT_DATA).getNode(machine.getBlockPos())
                    .filter(nodeAtColumn -> nodeAtColumn.getConstellation().equals(constellation.get())).isPresent())
                    && MiscUtil.canSeeSky(level, machine.getBlockPos().above(), false, false, false)) {
                var collector = new FocusCrystalSourceNode(machine.getBlockPos());
                collector.setConstellation(constellation.get()); collector.setCrystalProperties(attributes);
                collector.produceStarlight(level).ifPresent(packet -> machine.receiveStarlight(level, packet));
            }
        }
    }
    private static void transfer(AstralAdvancedMachineBlockEntity machine, LumenRequestChain chain, LumenStack request) {
        var level = machine.server(); var sourcePos = chain.getEndNode().getPos();
        if (sourcePos.equals(machine.getBlockPos()) || !level.hasChunkAt(sourcePos) || !chain.reValidateChain(level)) return;
        var source = level.getCapability(LumenResourceCapabilities.LUMEN, sourcePos, null);
        var id = AstralLumenBuffer.id(request.getLumen());
        if (source == null || !source.canOutputLumen(id, null)) return;
        int count = (int)Math.min(request.getAmount(), source.extractLumen(id, request.getAmount(), Action.SIMULATE));
        if (count <= 0 || !machine.live()) return;
        int paid = (int)Math.min(count, source.extractLumen(id, count, Action.EXECUTE));
        if (paid <= 0) return;
        int accepted = machine.live() ? machine.lumen().fill(request.copyWithAmount(paid), hellfirepvp.astralsorcery.common.lumen.ILumenHandler.Action.EXECUTE) : 0;
        if (accepted < paid) source.refundExtractedLumen(id, paid - accepted, Action.EXECUTE);
        if (accepted > 0 && machine.live()) chain.playTransferEffect(level, request.getLumen());
    }
    @Override public void onBlockRemoved(NativeMagicMachineBlockEntity tile) {
        if (!(tile instanceof AstralAdvancedMachineBlockEntity) || !(tile.getLevel() instanceof ServerLevel level)) return;
        LumenNetworkHelper.getNode(level, tile.getBlockPos()).ifPresent(node -> LumenNetworkHelper.removeNode(level, node));
        StarlightNetworkLevelHelper.get(level).getNode(tile.getBlockPos()).filter(ForwardingStarlightReceiverNode.class::isInstance).ifPresent(node -> {
            DataAS.DOMAIN_AS.getData(level, DataAS.KEY_STARLIGHT_NETWORK_DATA).removeTransmissionNode(tile.getBlockPos());
            StarlightTransmissionLevelHelper.getInstance().getHandler(level).ifPresent(handler -> handler.notifyNodeChange(node));
        });
    }
}
