package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.sammy.malum.common.entity.spirit.SpiritItemEntity;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.core.handlers.SoulHarvestHandler;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/** Moves already spawned spirit shards only. It never re-runs death loot or simulates a killed creature. */
public final class SpiritCollectorBlockEntity extends MalumWorldMachineBlockEntity {
    public static final int WIDTH = MalumWorldWorkLayout.COLLECTOR_WIDTH, HEIGHT = MalumWorldWorkLayout.COLLECTOR_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.RESOURCE_GATHERING;
    private boolean enabled, updating;
    private long collected;
    public SpiritCollectorBlockEntity(BlockPos pos, BlockState state) { super(MalumRegistries.SPIRIT_COLLECTOR_BLOCK.get().builtInRegistryHolder(), pos, state); }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var changed = transactionalListener(listener); productSlots = new OutputInventorySlot[9];
        for (int i = 0; i < 9; i++) productSlots[i] = registerLogicalSlot(helper, i, OutputInventorySlot.at(changed, MalumWorldWorkLayout.collectorOutputX(i), MalumWorldWorkLayout.collectorOutputY(i)));
        outputSlot = productSlots[0]; setupNativeItemIO(List.of(), List.of(productSlots), List.of());
    }
    @Override protected boolean handleWorkAction(Player player, int action) {
        if (!canUse(player) || updating) return false;
        if (action == 0) { operatorId = player.getUUID(); setChanged(); return true; }
        if (action == 1 && operatorId != null) { enabled = !enabled; setChanged(); return true; }
        return false;
    }
    private boolean visible(ServerLevel server, Entity entity) {
        var hit = server.clip(new ClipContext(new Vec3(worldPosition.getX() + .5, worldPosition.getY() + 1.1, worldPosition.getZ() + .5),
                entity.position(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS;
    }
    private boolean ownSpirit(SpiritItemEntity spirit, ServerPlayer owner) {
        if (spirit.getDestination() == null) return true;
        var location = spirit.getDestination().getTargetLocation();
        return location.right().isEmpty() && location.left().map(owner.getUUID()::equals).orElse(true);
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !beginWorldTick(server)) return changed;
            changed |= flushPending(server);
            if (!enabled) return finishWork(changed, false, Status.IDLE);
            if (!canFunction()) return finishWork(changed, false, Status.PAUSED);
            var owner = operator(server); if (owner == null) return finishWork(changed, false, Status.NO_OPERATOR);
            if (!pending.isEmpty()) return finishWork(changed, false, Status.OUTPUT_FULL);
            var nearby = server.getEntities((Entity) null, new AABB(worldPosition).inflate(6), entity -> entity instanceof SpiritItemEntity || entity instanceof ItemEntity)
                    .stream().sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(worldPosition.getCenter()))).toList();
            for (Entity entity : nearby) {
                ItemStack stack;
                if (entity instanceof SpiritItemEntity spirit && ownSpirit(spirit, owner)) stack = spirit.getItem().copy();
                else if (entity instanceof ItemEntity item && (item.getTarget() == null || item.getTarget().equals(owner.getUUID())) && !item.hasPickUpDelay()) stack = item.getItem().copy();
                else continue;
                if (!(stack.getItem() instanceof SpiritShardItem) || stack.getCount() > stack.getMaxStackSize() || !visible(server, entity)) continue;
                if (!fits(stack)) return finishWork(changed, false, Status.OUTPUT_FULL);
                if (!spendWork(server)) return finishWork(changed, false, workStatus);
                ItemStack actual = entity instanceof SpiritItemEntity spirit ? spirit.getItem() : ((ItemEntity) entity).getItem();
                if (!host(server) || !entity.isAlive() || !ItemStack.matches(stack, actual) || operator(server) == null
                        || !new AABB(worldPosition).inflate(6).intersects(entity.getBoundingBox()) || !visible(server, entity)
                        || entity instanceof SpiritItemEntity spirit && !ownSpirit(spirit, owner)
                        || entity instanceof ItemEntity item && item.getTarget() != null && !item.getTarget().equals(owner.getUUID())) {
                    refundCurrentWork(); return changed;
                }
                // Own the only copy before removal's externally observable leave-level event.
                pending.add(stack.copy()); collected += stack.getCount(); setChanged();
                if (entity instanceof SpiritItemEntity spirit) spirit.setItem(ItemStack.EMPTY); else ((ItemEntity) entity).setItem(ItemStack.EMPTY);
                entity.discard();
                if (entity instanceof SpiritItemEntity) SoulHarvestHandler.triggerSpiritCollection(owner);
                changed |= flushPending(server);
                return finishWork(true, true, Status.WORKING);
            }
            return finishWork(changed, false, Status.READY);
        } finally { updating = false; }
    }
    public long getCollected() { return collected; }
    @Override public Component getWorkValue() { return Component.literal(Long.toString(collected)); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override public void addContainerTrackers(MekanismContainer container) { super.addContainerTrackers(container); container.track(SyncableLong.create(() -> collected, v -> collected = v)); }
    @Override protected void saveWorldWork(CompoundTag data, HolderLookup.Provider registries) { data.putBoolean("enabled", enabled); data.putLong("collected", collected); }
    @Override protected void loadWorldWork(CompoundTag data, HolderLookup.Provider registries) { enabled = data.getBoolean("enabled"); collected = Math.max(0, data.getLong("collected")); }
}
