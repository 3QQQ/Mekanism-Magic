package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.integration.common.resource.LumenResourceCapabilities;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.lumen.capability.LumenHandlerView;
import hellfirepvp.astralsorcery.common.tile.base.TileEntitySynchronized;
import mekanism.api.Action;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import java.lang.ref.WeakReference;

/** Explicit native endpoints only. The common resource layer never links the optional API. */
public final class AstralLumenCapabilities {
    private AstralLumenCapabilities() { }
    public static void register(RegisterCapabilitiesEvent event) {
        for (var kind : AstralAdvancedMachineKind.values()) {
            event.registerBlockEntity(ILumenHandler.BLOCK, AstralAdvancedRegistries.tile(kind).get(),
                    (tile, side) -> tile.nativeLumenHandler(side));
            event.registerBlockEntity(LumenResourceCapabilities.LUMEN, AstralAdvancedRegistries.tile(kind).get(),
                    (tile, side) -> tile);
        }
        event.registerBlock(LumenResourceCapabilities.LUMEN, (level, pos, state, tile, side) -> {
            if (!(level instanceof ServerLevel) || tile == null) return null;
            var nativeHandler = level.getCapability(ILumenHandler.BLOCK, pos, state, tile, side);
            return nativeHandler == null ? null : new NativePort(tile, side);
        }, BlocksAS.LUMEN_ARRAY.get(), BlocksAS.LUMEN_ALCHEMY_ARRAY.get(), BlocksAS.LUMEN_CRYSTALLIZER.get(),
                BlocksAS.LUMEN_FILAMENT.get(), BlocksAS.TREE_BEACON.get());
    }
    private static int bound(long amount) { return (int)Math.clamp(amount, 0, Integer.MAX_VALUE); }
    private static ILumenHandler.Action nativeAction(Action action) {
        return action == Action.EXECUTE ? ILumenHandler.Action.EXECUTE : ILumenHandler.Action.SIMULATE;
    }
    private static final class NativePort implements LumenResourceHost {
        private final WeakReference<BlockEntity> host;
        private final Direction side;
        private final WeakReference<Object> sourceData;
        private ResourceLocation refundType;
        private int refundable;
        NativePort(BlockEntity tile, Direction side) {
            this.host = new WeakReference<>(tile); this.side = side;
            this.sourceData = new WeakReference<>(tile instanceof TileEntitySynchronized<?> nativeTile ? nativeTile.getTileData() : tile);
        }
        private boolean live() {
            var tile = host.get();
            if (tile == null || tile.isRemoved() || !(tile.getLevel() instanceof ServerLevel level)
                    || !level.getServer().isSameThread()) return false;
            var chunk = level.getChunkSource().getChunkNow(tile.getBlockPos().getX() >> 4, tile.getBlockPos().getZ() >> 4);
            return chunk != null && chunk.getBlockEntities().get(tile.getBlockPos()) == tile
                    && (tile instanceof TileEntitySynchronized<?> nativeTile ? nativeTile.getTileData() : tile) == sourceData.get();
        }
        private ILumenHandler inventory() {
            var tile = host.get();
            return !live() || tile == null ? null : tile.getLevel().getCapability(ILumenHandler.BLOCK, tile.getBlockPos(), side);
        }
        @Override public long getStoredLumen(ResourceLocation id) {
            Lumen lumen = AstralLumenBuffer.resolve(id);
            var inventory = inventory();
            return lumen == null || inventory == null ? 0 : inventory.getContainedLumen(lumen).map(LumenStack::getAmount).orElse(0);
        }
        @Override public long getLumenCapacity(ResourceLocation id) {
            Lumen lumen = AstralLumenBuffer.resolve(id);
            var inventory = inventory();
            return lumen == null || inventory == null ? 0 : Math.max(0, inventory.getCapacity(lumen));
        }
        @Override public long insertLumen(ResourceLocation id, long requested, Action action) {
            Lumen lumen = AstralLumenBuffer.resolve(id); int amount = bound(requested);
            var inventory = inventory();
            if (lumen == null || amount == 0 || inventory == null) return 0;
            return Math.clamp(inventory.fill(lumen.stack(amount), nativeAction(action)), 0, amount);
        }
        @Override public long extractLumen(ResourceLocation id, long requested, Action action) {
            Lumen lumen = AstralLumenBuffer.resolve(id); int amount = bound(requested);
            var inventory = inventory();
            if (lumen == null || amount == 0 || inventory == null) return 0;
            int extracted = Math.clamp(inventory.drain(lumen, amount, nativeAction(action)).getAmount(), 0, amount);
            if (action == Action.EXECUTE) { refundType = id; refundable = extracted; }
            return extracted;
        }
        @Override public long refundExtractedLumen(ResourceLocation id, long requested, Action action) {
            Lumen lumen = AstralLumenBuffer.resolve(id);
            int amount = Math.min(bound(requested), id != null && id.equals(refundType) ? refundable : 0);
            if (lumen == null || amount <= 0 || !live()) return 0;
            // Original arrays are output-only. This is a return of our extraction, not a public input permission.
            if (!(inventory() instanceof LumenHandlerView view)) return 0;
            int[] result = {0};
            if (action == Action.EXECUTE) { refundable = 0; refundType = null; }
            view.bypassFilters(handler -> result[0] = Math.clamp(handler.fill(lumen.stack(amount), nativeAction(action)), 0, amount));
            return result[0];
        }
        @Override public boolean canInputLumen(ResourceLocation id, Direction requestedSide) {
            Lumen lumen = AstralLumenBuffer.resolve(id);
            var inventory = inventory();
            return lumen != null && (side == null || requestedSide == null || side == requestedSide) && inventory != null
                    && inventory.fill(lumen.stack(1), ILumenHandler.Action.SIMULATE) > 0;
        }
        @Override public boolean canOutputLumen(ResourceLocation id, Direction requestedSide) {
            Lumen lumen = AstralLumenBuffer.resolve(id);
            var inventory = inventory();
            return lumen != null && (side == null || requestedSide == null || side == requestedSide) && inventory != null
                    && !inventory.drain(lumen, 1, ILumenHandler.Action.SIMULATE).isEmpty();
        }
    }
}
