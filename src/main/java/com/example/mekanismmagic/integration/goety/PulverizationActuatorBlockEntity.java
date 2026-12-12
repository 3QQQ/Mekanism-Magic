package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import mekanism.api.SerializationConstants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Independent internal processing, or a permission-checked real world cast. No surrogate player/block. */
public final class PulverizationActuatorBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.RESOURCE_GATHERING;
    public static final long ENERGY_CAPACITY = 4_000_000L;
    private InputInventorySlot focus, soulSource, material;
    private OutputInventorySlot blockOutput;
    private ItemStack pending = ItemStack.EMPTY, pendingBlock = ItemStack.EMPTY, sourceSettlement = ItemStack.EMPTY;
    private CompoundTag itemSettlement = new CompoundTag();
    private long loadEpoch;
    private boolean restoringItems, expectedWriteObserved;
    private int expectedWriteRole = -1;
    private ItemStack expectedWriteImage = ItemStack.EMPTY;
    private boolean internalMode = true;
    private UUID operator;
    private boolean enabled, updating, fault, paidWorldJob;
    private BlockPos jobTarget;
    private BlockState jobBefore, jobAfter;
    private ItemStack jobProduct = ItemStack.EMPTY;
    private long lastWorkTick = Long.MIN_VALUE, nextCastTick, permissionTick=Long.MIN_VALUE;
    private int syncedStatus, displayedSoulCost;
    private String preparedIdentity = "";
    private enum Status { IDLE, RUNNING, PAUSED, OFFLINE_OPERATOR, NO_FOCUS, NO_SOULS, NO_ENERGY, NO_TARGET, DENIED, OUTPUT_FULL, COOLDOWN, FAULT, UNSUPPORTED_INPUT }

    public PulverizationActuatorBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        focus = registerLogicalSlot(helper, 0, new SingleInput(false, settlementListener(0, listener), 44, 36));
        soulSource = registerLogicalSlot(helper, 1, new SingleInput(true, settlementListener(1, listener), 44, 64));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, 126, 36));
        // Append after the legacy energy/focus/source/byproduct prefix; never renumber old native storage.
        material = registerLogicalSlot(helper, 2, InputInventorySlot.at(settlementListener(2, listener), 64, 64));
        blockOutput = registerLogicalSlot(helper, 17, OutputInventorySlot.at(listener, 126, 64));
        inputSlot = material;
        var config = setupNativeItemIO(List.of(material), List.of(outputSlot, blockOutput), List.of(focus, soulSource));
        addNativeItemSlotInfo(config, DataType.EXTRA, true, false, List.of(focus, soulSource));
    }
    private IContentsListener settlementListener(int role, IContentsListener listener) {
        return () -> {
            if (!restoringItems && itemSettlement != null && !itemSettlement.isEmpty()) {
                IInventorySlot slot = role == 0 ? focus : role == 1 ? soulSource : material;
                if (role == expectedWriteRole && !expectedWriteObserved
                        && ItemStack.matches(slot.getStack(), expectedWriteImage)) expectedWriteObserved = true;
                else { itemSettlement.putBoolean("blocked", true); fault = true; }
            }
            listener.onContentsChanged();
        };
    }
    public boolean canUse(Player player) {
        return level != null && player != null && !(player instanceof FakePlayer) && player.level() == level && !player.isRemoved()
                && player.distanceToSqr(worldPosition.getCenter()) <= 64 && IBlockSecurityUtils.INSTANCE.canAccess(player, level, worldPosition, this);
    }
    public boolean toggle(Player player) {
        if (updating || !canUse(player)) return false;
        operator = player.getUUID(); enabled = !enabled; setChanged(); return true;
    }
    public boolean toggleMode(Player player) {
        if (updating || !canUse(player) || mekanismMagicIsBusy()) return false;
        internalMode = !internalMode; progress = 0; preparedIdentity = ""; setChanged(); return true;
    }
    private boolean canOperate(ServerPlayer player) {
        return player != null && operator != null && operator.equals(player.getUUID())
                && level instanceof ServerLevel server && server.getServer().getPlayerList().getPlayer(operator) == player
                && !(player instanceof FakePlayer) && !player.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.level() == server && IBlockSecurityUtils.INSTANCE.canAccess(player, server, worldPosition, this);
    }
    private ServerPlayer operator(ServerLevel server) {
        var player = operator == null ? null : server.getServer().getPlayerList().getPlayer(operator);
        return canOperate(player) ? player : null;
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !live(server)) return changed;
            if (!itemSettlement.isEmpty()) {
                applyItemSettlement(server);
                if (!live(server)) return changed;
                if (!itemSettlement.isEmpty()) return finish(true, false, Status.FAULT);
                changed = true;
            }
            if (!sourceSettlement.isEmpty()) { soulSource.setStackUnchecked(sourceSettlement.copy()); if (!live(server)) return changed; sourceSettlement = ItemStack.EMPTY; changed = true; }
            changed |= flush(server);
            if (!live(server)) return changed;
            if (!canFunction() || !enabled) return finish(changed, false, Status.PAUSED);
            if (fault) return finish(changed, false, Status.FAULT);
            if (paidWorldJob) {
                var actor = operator(server);
                if (actor == null) return finish(changed, false, Status.OFFLINE_OPERATOR);
                applyWorldJob(server, actor); return finish(true, false, fault ? Status.FAULT : Status.RUNNING);
            }
            if (!pending.isEmpty() || !pendingBlock.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            if (focus.getCount() != 1 || !focus.getStack().is(ModItems.PULVERIZE_FOCUS.get())) return finish(changed, false, Status.NO_FOCUS);
            if (internalMode) return tickInternal(server, changed);
            var actor = operator(server);
            if (actor == null) return finish(changed, false, Status.OFFLINE_OPERATOR);
            BlockPos target = worldPosition.relative(getDirection());
            if (!server.hasChunkAt(target)) return finish(changed, false, Status.NO_TARGET);
            BlockState before = server.getBlockState(target);
            if (before.hasBlockEntity() || before.getDestroySpeed(server, target) < 0) return finish(changed, false, Status.DENIED);
            var recipe = PulverizationRecipeBridge.find(server, before);
            if (!mayWork(server, actor) || !server.getBlockState(target).equals(before)) return changed;
            if (recipe.isEmpty()) { progress = 0; preparedIdentity = ""; return finish(changed, false, Status.NO_TARGET); }
            var spell = new PulverizeSpell();
            displayedSoulCost = Math.max(0, spell.soulCost(actor, focus.getStack()));
            var debit = GoetyMachineSoulSource.plan(server, soulSource.getStack(), displayedSoulCost, false);
            if (debit.isEmpty()) return finish(changed, false, Status.NO_SOULS);
            ItemStack result = recipe.get().product(server);
            if (!result.isEmpty() && !outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            String identity = recipe.get().id() + "|" + before + "|" + recipe.get().targetState(before) + "|" + result;
            if (!preparedIdentity.equals(identity)) { preparedIdentity = identity; progress = 0; }
            progressRequired = Math.max(1, spell.castDuration(actor, focus.getStack()));
            if (server.getGameTime() < nextCastTick) return finish(changed, false, Status.COOLDOWN);
            if (lastWorkTick == server.getGameTime()) return changed;
            long energy = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(energy, Action.SIMULATE, AutomationType.INTERNAL) != energy) return finish(changed, false, Status.NO_ENERGY);
            if (!mayWork(server, actor) || !server.getBlockState(target).equals(before) || !debit.get().matches(soulSource.getStack())) return changed;
            lastWorkTick = server.getGameTime();
            if (progress + 1 >= progressRequired) {
                if(!allowed(server, actor, target, before))return finish(changed,false,Status.DENIED);
                permissionTick=server.getGameTime();
            }
            if (!mayWork(server, actor) || !server.getBlockState(target).equals(before) || !debit.get().matches(soulSource.getStack())) return changed;
            long paid = energyContainer.extract(energy, Action.EXECUTE, AutomationType.INTERNAL);
            if (paid != energy) { refundProcessingEnergy(paid); return finish(true, false, Status.NO_ENERGY); }
            if (!mayWork(server, actor) || !server.getBlockState(target).equals(before) || !debit.get().matches(soulSource.getStack())) return changed;
            if (++progress < progressRequired) return finish(true, true, Status.RUNNING);
            // Save the paid action and exact world transition before the first foreign callback.
            paidWorldJob = true; jobTarget = target; jobBefore = before; jobAfter = recipe.get().targetState(before); jobProduct = result.copy();
            sourceSettlement = debit.get().replacement().copy(); progress = 0; preparedIdentity = "";
            nextCastTick = server.getGameTime() + Math.max(0, spell.spellCooldown(actor)); setChanged();
            soulSource.setStackUnchecked(sourceSettlement.copy()); if (live(server)) sourceSettlement = ItemStack.EMPTY;
            try { debit.get().notifyOwner(); }
            catch (RuntimeException failure) { fault = true; MekanismMagic.LOGGER.error("Pulverization soul settlement failed at {}; replay disabled", worldPosition, failure); }
            if (mayWork(server, actor)) applyWorldJob(server, actor);
            return finish(true, !fault, fault ? Status.FAULT : Status.RUNNING);
        } finally { updating = false; }
    }
    /** Only an ordinary default-state block item is equivalent to a native world recipe input/output. */
    private BlockState ordinaryBlock(ServerLevel server, ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()
                || stack.getItem().getClass() != BlockItem.class
                || !ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()))) return null;
        var item = (BlockItem)stack.getItem(); var state = item.getBlock().defaultBlockState();
        return state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(server, worldPosition) < 0 || item.getBlock().asItem() != item ? null : state;
    }
    private boolean itemInputsMatch(ServerLevel server, long epoch, ItemStack input, ItemStack core, ItemStack source) {
        return loadEpoch == epoch && live(server) && internalMode && enabled && canFunction() && !fault
                && !paidWorldJob && itemSettlement.isEmpty() && pending.isEmpty() && pendingBlock.isEmpty()
                && ItemStack.matches(input, material.getStack())
                && ItemStack.matches(core, focus.getStack()) && ItemStack.matches(source, soulSource.getStack());
    }
    private boolean tickInternal(ServerLevel server, boolean changed) {
        long epoch = loadEpoch;
        ItemStack input = material.getStack().copy(), core = focus.getStack().copy(), source = soulSource.getStack().copy();
        if (input.isEmpty()) { progress = 0; preparedIdentity = ""; return finish(changed, false, Status.IDLE); }
        var before = ordinaryBlock(server, input);
        if (before == null) { progress = 0; preparedIdentity = ""; return finish(changed, false, Status.UNSUPPORTED_INPUT); }
        var selected = PulverizationRecipeBridge.find(server, before);
        if (!itemInputsMatch(server, epoch, input, core, source)) return changed;
        if (selected.isEmpty()) { progress = 0; preparedIdentity = ""; return finish(changed, false, Status.NO_TARGET); }
        var view = selected.get(); var after = view.targetState(before);
        ItemStack transformed = after.isAir() ? ItemStack.EMPTY : new ItemStack(after.getBlock());
        if (!after.isAir() && (!after.equals(ordinaryBlock(server, transformed)) || after.hasBlockEntity()))
            return finish(changed, false, Status.UNSUPPORTED_INPUT);
        ItemStack byproduct = view.product(server);
        if (!itemInputsMatch(server, epoch, input, core, source)) return changed;
        if (!byproduct.isEmpty() && byproduct.getCount() > byproduct.getMaxStackSize()) return finish(changed, false, Status.UNSUPPORTED_INPUT);
        if (!outputSlot.insertItem(byproduct, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || !blockOutput.insertItem(transformed, Action.SIMULATE, AutomationType.INTERNAL).isEmpty())
            return finish(changed, false, Status.OUTPUT_FULL);
        var spell = new PulverizeSpell();
        displayedSoulCost = Math.max(0, spell.defaultSoulCost());
        progressRequired = Math.max(1, spell.defaultCastDuration());
        int cooldown = Math.max(0, spell.defaultSpellCooldown());
        // A new mechanical contract invalidates only unpaid progress from the old player-derived
        // parameters. Paid journals and an already incurred cooldown are not discarded on upgrade.
        String identity = "internal-machine-v2|" + displayedSoulCost + "|" + progressRequired + "|" + cooldown
                + "|" + view.id() + "|" + before + "|" + after + "|" + byproduct;
        if (!preparedIdentity.equals(identity)) { preparedIdentity = identity; progress = 0; }
        var debit = GoetyMachineSoulSource.plan(server, source, displayedSoulCost, false);
        if (debit.isEmpty()) return finish(changed, false, Status.NO_SOULS);
        if (server.getGameTime() < nextCastTick) return finish(changed, false, Status.COOLDOWN);
        if (lastWorkTick == server.getGameTime()) return changed;
        long fee = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (energyContainer.extract(fee, Action.SIMULATE, AutomationType.INTERNAL) != fee) return finish(changed, false, Status.NO_ENERGY);
        if (!itemInputsMatch(server, epoch, input, core, source)) return changed;
        lastWorkTick = server.getGameTime();
        long paid = energyContainer.extract(fee, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid != fee) { refundProcessingEnergy(paid); return finish(true, false, Status.NO_ENERGY); }
        if (!itemInputsMatch(server, epoch, input, core, source)) return changed;
        if (++progress < progressRequired) return finish(true, true, Status.RUNNING);
        // Soul-transfer links remain genuine live native accounts, even though the machine has
        // no acting player. A callback cannot substitute a newly logged-in account for this plan.
        var confirmed = GoetyMachineSoulSource.plan(server, source, displayedSoulCost, false);
        if (confirmed.isEmpty() || confirmed.get().owner() != debit.get().owner()
                || !ItemStack.matches(confirmed.get().replacement(), debit.get().replacement()))
            return finish(true, false, Status.NO_SOULS);
        ItemStack inputAfter = input.copy(); inputAfter.shrink(1);
        var settlement = new CompoundTag();
        settlement.put("input_before", saveCountedItemStack(input, server.registryAccess()));
        settlement.put("source_before", saveCountedItemStack(source, server.registryAccess()));
        settlement.put("input_after", saveCountedItemStack(inputAfter, server.registryAccess()));
        settlement.put("source_after", saveCountedItemStack(debit.get().replacement(), server.registryAccess()));
        itemSettlement = settlement; pending = byproduct.copy(); pendingBlock = transformed.copy();
        progress = 0; preparedIdentity = ""; nextCastTick = server.getGameTime() + cooldown;
        // The accepted physical journal owns this one request before any opaque native Loss callback.
        // A restored journal must settle its slots without requesting the player's account again.
        settlement.putBoolean("owner_notified", true); setChanged();
        try { debit.get().notifyOwner(); }
        catch (RuntimeException failure) { fault = true; settlement.putBoolean("blocked", true); MekanismMagic.LOGGER.error("Internal pulverization soul settlement failed at {}; replay disabled", worldPosition, failure); }
        if (!live(server) || epoch != loadEpoch || itemSettlement != settlement) return true;
        if (!fault && !settlement.getBoolean("blocked")) applyItemSettlement(server);
        return finish(true, !fault, fault ? Status.FAULT : Status.RUNNING);
    }
    private void applyItemSettlement(ServerLevel server) {
        var receipt = itemSettlement; long epoch = loadEpoch;
        if (receipt.getBoolean("blocked") || !receipt.getBoolean("owner_notified")
                || !receipt.contains("input_before", Tag.TAG_COMPOUND) || !receipt.contains("source_before", Tag.TAG_COMPOUND)
                || !receipt.contains("input_after", Tag.TAG_COMPOUND) || !receipt.contains("source_after", Tag.TAG_COMPOUND)) {
            receipt.putBoolean("blocked", true); fault = true; setChanged(); return;
        }
        ItemStack inputBefore = loadCountedItemStack(receipt.getCompound("input_before"), server.registryAccess());
        ItemStack sourceBefore = loadCountedItemStack(receipt.getCompound("source_before"), server.registryAccess());
        ItemStack inputAfter = loadCountedItemStack(receipt.getCompound("input_after"), server.registryAccess());
        ItemStack sourceAfter = loadCountedItemStack(receipt.getCompound("source_after"), server.registryAccess());
        if (inputBefore.isEmpty() || inputBefore.getCount() != inputAfter.getCount() + 1
                || !inputAfter.isEmpty() && !ItemStack.isSameItemSameComponents(inputBefore, inputAfter)
                || !sameImage(material.getStack(), inputBefore, inputAfter)
                || !sameImage(soulSource.getStack(), sourceBefore, sourceAfter)) {
            receipt.putBoolean("blocked", true); fault = true; setChanged(); return;
        }
        if (!ItemStack.matches(material.getStack(), inputAfter)) writeSettlementSlot(2, material, inputAfter);
        if (!live(server) || epoch != loadEpoch || itemSettlement != receipt) return;
        if (receipt.getBoolean("blocked") || !ItemStack.matches(material.getStack(), inputAfter)
                || !sameImage(soulSource.getStack(), sourceBefore, sourceAfter)) {
            receipt.putBoolean("blocked", true); fault = true; setChanged(); return;
        }
        if (!ItemStack.matches(soulSource.getStack(), sourceAfter)) writeSettlementSlot(1, soulSource, sourceAfter);
        if (!live(server) || epoch != loadEpoch || itemSettlement != receipt) return;
        if (receipt.getBoolean("blocked") || !ItemStack.matches(material.getStack(), inputAfter)
                || !ItemStack.matches(soulSource.getStack(), sourceAfter)) {
            receipt.putBoolean("blocked", true); fault = true; setChanged(); return;
        }
        itemSettlement = new CompoundTag(); setChanged();
    }
    private static boolean sameImage(ItemStack actual, ItemStack before, ItemStack after) {
        return ItemStack.matches(actual, before) || ItemStack.matches(actual, after);
    }
    private void writeSettlementSlot(int role, BasicInventorySlot slot, ItemStack after) {
        expectedWriteRole = role; expectedWriteImage = after.copy(); expectedWriteObserved = false;
        try { slot.setStackUnchecked(after.copy()); }
        finally { expectedWriteRole = -1; expectedWriteImage = ItemStack.EMPTY; }
    }
    private boolean allowed(ServerLevel server, ServerPlayer actor, BlockPos pos, BlockState state) {
        if (!server.mayInteract(actor, pos) || !actor.mayBuild()) return false;
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(server, pos, state, actor)).isCanceled();
    }
    private void applyWorldJob(ServerLevel server, ServerPlayer actor) {
        if (!paidWorldJob || !mayWork(server, actor) || jobTarget == null || !server.hasChunkAt(jobTarget)) return;
        if(!jobTarget.equals(worldPosition.relative(getDirection()))){fault=true;setChanged();return;}
        BlockState current = server.getBlockState(jobTarget);
        if (current.equals(jobAfter) && !current.equals(jobBefore)) { finishWorldJob(); return; }
        if (!current.equals(jobBefore)) { fault = true; setChanged(); return; }
        if ((permissionTick!=server.getGameTime()&&!allowed(server, actor, jobTarget, current)) || !server.mayInteract(actor,jobTarget)
                || !mayWork(server, actor) || !server.getBlockState(jobTarget).equals(current)) return;
        server.levelEvent(2001, jobTarget, Block.getId(current));
        boolean changed = server.setBlockAndUpdate(jobTarget, jobAfter);
        if ((changed || jobBefore.equals(jobAfter)) && server.getBlockState(jobTarget).equals(jobAfter)) finishWorldJob();
    }
    private void finishWorldJob() {
        pending = jobProduct.copy(); paidWorldJob = false; jobProduct = ItemStack.EMPTY; jobTarget = null; jobBefore = jobAfter = null; setChanged();
    }
    private boolean flush(ServerLevel server) {
        boolean changed = false;
        if (!pending.isEmpty()) {
            ItemStack result = pending.copy(), rejected = outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL);
            int accepted = result.getCount() - rejected.getCount();
            if (accepted > 0 && live(server)) {
                pending.shrink(accepted);
                var remaining = outputSlot.insertItem(result.copyWithCount(accepted), Action.EXECUTE, AutomationType.INTERNAL);
                if (!remaining.isEmpty()) { if (pending.isEmpty()) pending = remaining.copy(); else pending.grow(remaining.getCount()); }
                changed = true;
            }
        }
        if (!pendingBlock.isEmpty() && live(server)) {
            ItemStack result = pendingBlock.copy(), rejected = blockOutput.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL);
            int accepted = result.getCount() - rejected.getCount();
            if (accepted > 0 && live(server)) {
                pendingBlock.shrink(accepted);
                var remaining = blockOutput.insertItem(result.copyWithCount(accepted), Action.EXECUTE, AutomationType.INTERNAL);
                if (!remaining.isEmpty()) { if (pendingBlock.isEmpty()) pendingBlock = remaining.copy(); else pendingBlock.grow(remaining.getCount()); }
                changed = true;
            }
        }
        return changed;
    }
    private boolean live(ServerLevel server) { return !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    private boolean mayWork(ServerLevel server, ServerPlayer actor) { return live(server) && enabled && canFunction() && !fault && canOperate(actor); }
    private boolean finish(boolean changed, boolean active, Status next) { if (syncedStatus != next.ordinal()) { syncedStatus = next.ordinal(); changed = true; } if (changed) setChanged(); return finishServerUpdate(changed, active); }
    public IInventorySlot getFocusSlot() { return focus; }
    public IInventorySlot getSoulSourceSlot() { return soulSource; }
    public IInventorySlot getBlockInputSlot() { return material; }
    public IInventorySlot getBlockOutputSlot() { return blockOutput; }
    public boolean isInternalMode() { return internalMode; }
    public boolean isEnabled() { return enabled; }
    public int getSoulCost() { return displayedSoulCost; }
    public ItemStack getPendingOutput() { return pending.copy(); }
    public ItemStack getPendingBlockOutput() { return pendingBlock.copy(); }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        boolean previous = restoringItems; restoringItems = true;
        try {
            var original = input.get(DataComponents.BLOCK_ENTITY_DATA);
            boolean legacy = original != null && original.copyTag().contains("goety_pulverization")
                    && !original.copyTag().getCompound("goety_pulverization").contains("internal_mode");
            super.applyImplicitComponents(input);
            if (legacy) {
                internalMode = false; material.setStackUnchecked(ItemStack.EMPTY); blockOutput.setStackUnchecked(ItemStack.EMPTY);
                itemSettlement = new CompoundTag(); pendingBlock = ItemStack.EMPTY;
            }
        } finally { restoringItems = previous; }
    }
    @Override public void applyInventorySlots(DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        boolean previous = restoringItems; restoringItems = true;
        try { if (slots.size() == 6 && attached.containers().size() == 4) {
            for (int i = 0; i < slots.size(); i++) {
                ItemStack restored = i < 4 ? attached.containers().get(i).copy() : ItemStack.EMPTY;
                if (slots.get(i) instanceof BasicInventorySlot nativeSlot) nativeSlot.setStackUnchecked(restored);
                else slots.get(i).setStack(restored);
            }
            internalMode = false;
            itemSettlement = new CompoundTag(); pendingBlock = ItemStack.EMPTY;
        } else super.applyInventorySlots(input, slots, attached);
        } finally { restoringItems = previous; }
    }
    public String getStatusKey() { return "gui.mekanism_magic.pulverization.status." + Status.values()[Math.clamp(syncedStatus, 0, Status.values().length-1)].name().toLowerCase(Locale.ROOT); }
    @Override public void addContainerTrackers(MekanismContainer container) { super.addContainerTrackers(container); container.track(SyncableBoolean.create(() -> enabled, value -> enabled = value)); container.track(SyncableBoolean.create(() -> internalMode, value -> internalMode = value)); container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value)); container.track(SyncableInt.create(() -> displayedSoulCost, value -> displayedSoulCost = value)); }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag state = new CompoundTag(); if (operator != null) state.putUUID("operator", operator); state.putBoolean("enabled", enabled); state.putBoolean("fault", fault);
        state.putLong("last_tick", lastWorkTick); state.putLong("next_cast", nextCastTick); state.putInt("progress", progress); state.putString("identity", preparedIdentity);
        state.putBoolean("internal_mode", internalMode); state.put("item_settlement", itemSettlement.copy()); state.put("pending_block", saveCountedItemStack(pendingBlock, registries));
        state.put("pending", saveCountedItemStack(pending, registries)); state.put("source_settlement", saveCountedItemStack(sourceSettlement, registries)); state.putBoolean("paid_world_job", paidWorldJob);
        if (paidWorldJob && jobTarget != null) { state.putLong("target", jobTarget.asLong()); state.put("before", NbtUtils.writeBlockState(jobBefore)); state.put("after", NbtUtils.writeBlockState(jobAfter)); state.put("product", saveCountedItemStack(jobProduct, registries)); }
        tag.put("goety_pulverization", state);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        loadEpoch++;
        var state = tag.getCompound("goety_pulverization"); operator = state.hasUUID("operator") ? state.getUUID("operator") : null; enabled = state.getBoolean("enabled"); fault = state.getBoolean("fault");
        internalMode = state.contains("internal_mode") && state.getBoolean("internal_mode");
        itemSettlement = state.getCompound("item_settlement").copy(); pendingBlock = loadCountedItemStack(state.getCompound("pending_block"), registries);
        boolean[] newSlots = new boolean[2];
        for (var value : tag.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
            int index = Byte.toUnsignedInt(((CompoundTag)value).getByte(SerializationConstants.SLOT));
            if (index == 4 || index == 5) newSlots[index - 4] = true;
        }
        if (!newSlots[0]) material.setStackUnchecked(ItemStack.EMPTY);
        if (!newSlots[1]) blockOutput.setStackUnchecked(ItemStack.EMPTY);
        lastWorkTick = state.contains("last_tick") ? state.getLong("last_tick") : Long.MIN_VALUE; nextCastTick = state.getLong("next_cast"); progress = Math.max(0, state.getInt("progress")); preparedIdentity = state.getString("identity");
        pending = loadCountedItemStack(state.getCompound("pending"), registries); sourceSettlement = loadCountedItemStack(state.getCompound("source_settlement"), registries); paidWorldJob = state.getBoolean("paid_world_job");
        if (paidWorldJob) { jobTarget = BlockPos.of(state.getLong("target")); jobBefore = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), state.getCompound("before")); jobAfter = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), state.getCompound("after")); jobProduct = loadCountedItemStack(state.getCompound("product"), registries); if (!state.contains("target") || !state.contains("before") || !state.contains("after")) fault = true; }
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return 36; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return paidWorldJob || !itemSettlement.isEmpty() || !pending.isEmpty() || !pendingBlock.isEmpty() || progress > 0; }
    private static final class SingleInput extends InputInventorySlot {
        SingleInput(boolean soul, IContentsListener listener, int x, int y) { super(stack -> soul ? GoetyMachineSoulSource.accepts(stack) : stack.is(ModItems.PULVERIZE_FOCUS.get()), stack -> true, listener, x, y); }
        @Override public int getLimit(ItemStack stack) { return 1; }
    }
}
