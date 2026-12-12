package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.security.BlockSecurityUtils;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Only the new world-facing Malum machines use this transactional enclosure. */
public abstract class MalumWorldMachineBlockEntity extends NativeMagicMachineBlockEntity {
    public static final long ENERGY_CAPACITY = 4_000_000L;
    public enum Status { IDLE, READY, WORKING, PAUSED, NO_ENERGY, NO_OPERATOR, MISSING_INPUT, OUTPUT_FULL, CHANGED, INVALID }
    protected Status workStatus = Status.IDLE;
    protected OutputInventorySlot[] productSlots;
    protected final List<ItemStack> pending = new ArrayList<>();
    protected UUID operatorId;
    protected long revision;
    private int editDepth;
    private boolean deferredChange;
    private IContentsListener inventoryListener;
    private long workTick = Long.MIN_VALUE;
    private long currentWorkCharge;
    private boolean handlingControl;

    protected MalumWorldMachineBlockEntity(Holder<Block> block, BlockPos pos, BlockState state) { super(block, pos, state); }
    protected final IContentsListener transactionalListener(IContentsListener listener) {
        inventoryListener = listener;
        return () -> { revision++; if (editDepth > 0) deferredChange = true; else listener.onContentsChanged(); };
    }
    /** Our slot listeners are published once, only after every physical debit and paid outcome is owned. */
    protected final void editSlots(Runnable edit) {
        editDepth++;
        try { edit.run(); }
        finally {
            if (--editDepth == 0 && deferredChange) {
                deferredChange = false;
                if (inventoryListener != null) inventoryListener.onContentsChanged();
            }
        }
    }
    protected final List<ItemStack> inventorySnapshot() {
        return logicalSlots().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> entry.getValue().getStack().copy()).toList();
    }
    protected final boolean sameInventory(List<ItemStack> snapshot) {
        var current = inventorySnapshot();
        if (snapshot.size() != current.size()) return false;
        for (int i = 0; i < current.size(); i++) if (!ItemStack.matches(current.get(i), snapshot.get(i))) return false;
        return true;
    }
    protected final boolean host(ServerLevel server) { return !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    protected final boolean beginWorldTick(ServerLevel server) {
        if (handlingControl || !host(server) || workTick == server.getGameTime()) return false;
        workTick = server.getGameTime();
        for (IInventorySlot slot : logicalSlots().values()) if (slot.getCount() > slot.getLimit(slot.getStack())) {
            workStatus = Status.INVALID; setActive(false); return false;
        }
        return true;
    }
    protected final boolean spendWork(ServerLevel server) {
        currentWorkCharge = 0;
        var before = inventorySnapshot(); long beforeRevision = revision;
        long usage = MekanismUtils.getEnergyPerTick(this, baseEnergyPerTick());
        if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            setNotEnoughEnergyWarning(true); workStatus = Status.NO_ENERGY; return false;
        }
        if (!host(server) || !canFunction() || beforeRevision != revision || !sameInventory(before)) return false;
        long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid != usage || !host(server) || !canFunction() || beforeRevision != revision || !sameInventory(before)) {
            refundProcessingEnergy(paid); return false;
        }
        currentWorkCharge = paid; return true;
    }
    protected final void refundCurrentWork() { refundProcessingEnergy(currentWorkCharge); currentWorkCharge = 0; }
    protected final boolean finishWork(boolean changed, boolean active, Status status) {
        if (level instanceof ServerLevel server && !host(server)) return changed;
        workStatus = status; setActive(active); if (changed) setChanged(); return changed;
    }
    public final boolean canUse(Player player) {
        return player != null && player.level() == level && player.isAlive() && !player.isSpectator()
                && player.distanceToSqr(worldPosition.getCenter()) <= 64
                && BlockSecurityUtils.get().canAccess(player, level, worldPosition, getBlockState(), this);
    }
    protected final ServerPlayer operator(ServerLevel server) {
        ServerPlayer player = operatorId == null ? null : server.getServer().getPlayerList().getPlayer(operatorId);
        return player != null && player.isAlive() && !player.isSpectator() && player.level() == server
                && BlockSecurityUtils.get().canAccess(player, server, worldPosition, getBlockState(), this) ? player : null;
    }
    protected final boolean permitted(ServerPlayer player, BlockPos target) {
        return player != null && level instanceof ServerLevel server && server.hasChunkAt(target)
                && !server.isOutsideBuildHeight(target) && server.getWorldBorder().isWithinBounds(target)
                && server.mayInteract(player, target)
                && BlockSecurityUtils.get().canAccess(player, server, target, server.getBlockState(target), server.getBlockEntity(target));
    }
    public final boolean workAction(Player player, int action) {
        if (handlingControl || !(level instanceof ServerLevel)) return false;
        handlingControl = true;
        try { return canUse(player) && handleWorkAction(player, action); }
        finally { handlingControl = false; }
    }
    protected abstract boolean handleWorkAction(Player player, int action);
    public Component getWorkStatusText() { return Component.translatable("gui.mekanism_magic.malum_work." + workStatus.name().toLowerCase(java.util.Locale.ROOT)); }
    public Component getWorkValue() { return Component.literal(progress + " / " + Math.max(1, progressRequired)); }
    public double getWorkFraction() { return Math.clamp((double) progress / Math.max(1, progressRequired), 0, 1); }
    public Status getWorkStatus() { return workStatus; }
    public List<ItemStack> getPendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    protected final boolean fits(ItemStack stack) {
        if (stack.isEmpty()) return true;
        ItemStack rest = stack;
        if (productSlots != null) for (var output : productSlots) {
            rest = output.insertItem(rest, Action.SIMULATE, AutomationType.INTERNAL);
            if (rest.isEmpty()) return true;
        }
        return false;
    }
    protected final boolean flushPending(ServerLevel server) {
        boolean changed = false;
        while (host(server) && !pending.isEmpty()) {
            ItemStack stack = pending.getFirst();
            if (stack.isEmpty()) { pending.removeFirst(); continue; }
            int before = stack.getCount();
            if (productSlots != null) for (var output : productSlots) {
                int accepted = stack.getCount() - output.insertItem(stack, Action.SIMULATE, AutomationType.INTERNAL).getCount();
                if (accepted <= 0 || !host(server)) continue;
                ItemStack moving = stack.copyWithCount(accepted);
                ItemStack remainder = stack.copy(); remainder.shrink(accepted);
                boolean exhausted = remainder.isEmpty();
                if (exhausted) pending.removeFirst(); else pending.set(0, remainder);
                final ItemStack[] rejected = {ItemStack.EMPTY};
                editSlots(() -> rejected[0] = output.insertItem(moving, Action.EXECUTE, AutomationType.INTERNAL));
                if (!rejected[0].isEmpty()) {
                    if (exhausted) { remainder = rejected[0].copy(); pending.addFirst(remainder); }
                    else { remainder.grow(rejected[0].getCount()); pending.set(0, remainder); }
                }
                stack = remainder; changed = true;
                if (stack.isEmpty() || !host(server)) break;
            }
            if (!stack.isEmpty() && stack.getCount() == before) break;
        }
        return changed;
    }
    @Override protected final int energySlotX() { return 8; }
    @Override protected final int energySlotY() { return 28; }
    @Override protected final Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public final boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public final boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public final Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> workStatus.ordinal(), value -> workStatus = Status.values()[Math.clamp(value, 0, Status.values().length - 1)]));
    }
    @Override protected final void saveNativeMachineData(CompoundTag root, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        if (operatorId != null) data.putUUID("operator", operatorId);
        ListTag outputs = new ListTag(); for (var stack : pending) if (!stack.isEmpty()) outputs.add(stack.save(registries));
        data.put("pending", outputs); saveWorldWork(data, registries); root.put("malum_world_work", data);
    }
    @Override protected final void loadNativeMachineData(CompoundTag root, HolderLookup.Provider registries) {
        CompoundTag data = root.getCompound("malum_world_work");
        operatorId = data.hasUUID("operator") ? data.getUUID("operator") : null;
        pending.clear(); for (Tag entry : data.getList("pending", Tag.TAG_COMPOUND)) {
            ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) entry); if (!stack.isEmpty()) pending.add(stack);
        }
        loadWorldWork(data, registries); workTick = Long.MIN_VALUE;
    }
    protected abstract void saveWorldWork(CompoundTag data, HolderLookup.Provider registries);
    protected abstract void loadWorldWork(CompoundTag data, HolderLookup.Provider registries);
}
