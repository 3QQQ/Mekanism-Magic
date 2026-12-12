package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Optional;

/**
 * One real target and one independent source. Player losses preserve native events;
 * no virtual Cage/Arca is created, and independent player/block saves are not atomic.
 */
public final class SoulMendingChamberBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int SOURCE_SLOT = 1;
    public static final int BASE_ENERGY_PER_STEP = 50;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int SCREEN_HEIGHT = GoetyCompactLayout.MENDING_HEIGHT;
    public enum Status { IDLE, NO_SOURCE, ITEM_SOURCE, GEM_SOURCE, INVALID_SOURCE, OFFLINE, OTHER_LEVEL,
        INACTIVE, INSUFFICIENT, INVALID_CONFIG, WAITING, OUTPUT_FULL, PAUSED, FAULT }
    private BasicInventorySlot targetSlot;
    private BasicInventorySlot sourceSlot;
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private long lastStepTick = Long.MIN_VALUE;
    private boolean settlementFault;
    private Status status = Status.IDLE;
    private int nominalFee;
    private int interval = 11;
    private int targetMode;

    public SoulMendingChamberBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        targetSlot = registerLogicalSlot(helper, 0, BasicInventorySlot.at(
                (stack, automation) -> automation != AutomationType.EXTERNAL,
                (stack, automation) -> targetSlot != null && targetSlot.isEmpty()
                        && stack.getCount() == 1 && SoulMendingPolicy.isTarget(stack),
                stack -> stack.getCount() == 1 && (stack.getItem() instanceof ITotem || stack.isRepairable()), listener, 64, 38));
        sourceSlot = registerLogicalSlot(helper, SOURCE_SLOT, BasicInventorySlot.at(
                (stack, automation) -> automation != AutomationType.EXTERNAL,
                (stack, automation) -> sourceSlot != null && sourceSlot.isEmpty() && stack.getCount() == 1,
                SoulMendingPolicy::isSource, listener, 100, 38));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, 136, 38));
        var config = setupNativeItemIO(List.of(targetSlot), List.of(outputSlot), List.of(sourceSlot));
        addNativeItemSlotInfo(config, DataType.EXTRA, true, false, List.of(sourceSlot));
    }
    @Override protected boolean onUpdateServer() {
        boolean changed = nativeBaseUpdate();
        clearNativeRecipeWarnings();
        if (!(level instanceof ServerLevel server)) return finishServerUpdate(changed, false);
        if (!server.getServer().isSameThread()) throw new IllegalStateException("Soul mending must settle on the server thread");
        if (!pendingOutput.isEmpty()) {
            int count = pendingOutput.getCount();
            pendingOutput = outputSlot.insertItem(pendingOutput, Action.EXECUTE, AutomationType.INTERNAL);
            changed |= count != pendingOutput.getCount();
            if (!pendingOutput.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (!canFunction()) return finish(changed, false, Status.PAUSED);
        if (settlementFault) return finish(changed, false, Status.FAULT);
        ItemStack target = targetSlot.getStack();
        ItemStack source = sourceSlot.getStack();
        if (target.isEmpty()) { nominalFee = targetMode = 0; progress = 0; return finish(changed, false, Status.IDLE); }
        if (target.getCount() != 1 || source.getCount() > 1 || target == source) return finish(changed, false, Status.INVALID_SOURCE);
        // Completed physical items can always be delivered; they do not perform another repair or debit.
        if (SoulMendingPolicy.complete(target)) {
            queueTarget(target);
            return finish(true, false, Status.OUTPUT_FULL);
        }
        if (!SoulMendingPolicy.isTarget(target)) return finish(changed, false, Status.INVALID_SOURCE);
        int threshold = SoulMendingPolicy.threshold(server, target);
        interval = SoulMendingPolicy.period();
        if (threshold < 0 || interval < 1) return finish(changed, false, Status.INVALID_CONFIG);
        targetMode = target.getItem() instanceof ITotem ? 2 : 1;
        nominalFee = targetMode == 2 ? 1 : threshold;
        var resolved = source(server, source);
        if (resolved.status() != Status.ITEM_SOURCE && resolved.status() != Status.GEM_SOURCE) {
            return finish(changed, false, resolved.status());
        }
        // The audited source uses a strict comparison, including on its totem-charge path.
        if (resolved.souls() <= threshold) return finish(changed, false, Status.INSUFFICIENT);
        progressRequired = interval;
        progress = (int) Math.floorMod(server.getGameTime(), (long) interval);
        if (progress != 0) return finish(changed, false, Status.WAITING);
        if (lastStepTick == server.getGameTime()) return changed;
        long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_STEP);
        if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            setNotEnoughEnergyWarning(true);
            return finish(changed, false, resolved.status());
        }
        ItemStack repaired = SoulMendingPolicy.applyOneStep(target);
        ItemStack debited = null;
        if (resolved.owner() == null) {
            debited = source.copy();
            ITotem.decreaseSouls(debited, nominalFee);
        }
        lastStepTick = server.getGameTime(); // Set before any foreign Loss event can re-enter the machine.
        long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid != usage) {
            refundProcessingEnergy(paid);
            setNotEnoughEnergyWarning(true);
            return finish(true, false, resolved.status());
        }
        if (debited != null) sourceSlot.setStack(debited);
        targetSlot.setStack(repaired);
        if (SoulMendingPolicy.complete(repaired)) queueTarget(repaired);
        setChanged();
        if (resolved.owner() != null) {
            try {
                // The native Loss event may legally change/cancel this amount. Never infer
                // failure from the observed balance and never retry or refund on that basis.
                SEHelper.decreaseSoulsNoDiscount(resolved.owner(), nominalFee);
            } catch (RuntimeException failure) {
                settlementFault = true;
                MekanismMagic.LOGGER.error("Soul mending settlement failed at {} for owner {}; physical step is committed, automatic replay disabled",
                        worldPosition, resolved.owner().getUUID(), failure);
            }
        }
        return finish(true, !settlementFault, settlementFault ? Status.FAULT : resolved.status());
    }
    private Source source(ServerLevel server, ItemStack stack) {
        if (stack.isEmpty()) return new Source(Status.NO_SOURCE, 0, null);
        if (stack.getCount() != 1) return new Source(Status.INVALID_SOURCE, 0, null);
        if (stack.getItem() instanceof ITotem) return new Source(Status.ITEM_SOURCE, ITotem.currentSouls(stack), null);
        if (!SoulMendingPolicy.isTransferGem(stack)) return new Source(Status.INVALID_SOURCE, 0, null);
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.getUnsafe().hasUUID("owner")) return new Source(Status.INVALID_SOURCE, 0, null);
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(data.getUnsafe().getUUID("owner"));
        if (player == null || player instanceof FakePlayer || player.isRemoved()) return new Source(Status.OFFLINE, 0, null);
        if (player.level() != server) return new Source(Status.OTHER_LEVEL, 0, null);
        if (!SEHelper.getSEActive(player)) return new Source(Status.INACTIVE, 0, null);
        return new Source(Status.GEM_SOURCE, SEHelper.getSESouls(player), player);
    }
    private void queueTarget(ItemStack target) {
        pendingOutput = target.copyWithCount(1);
        targetSlot.setStack(ItemStack.EMPTY);
        progress = 0;
        setChanged();
    }
    private boolean finish(boolean changed, boolean active, Status next) {
        if (status != next) { status = next; changed = true; }
        if (changed) setChanged();
        return finishServerUpdate(changed, active);
    }
    public IInventorySlot getSourceSlot() { return sourceSlot; }
    public IInventorySlot getTargetSlot() { return targetSlot; }
    public Status getMendingStatus() { return status; }
    public int getNominalFee() { return nominalFee; }
    public int getInterval() { return interval; }
    public int getTargetMode() { return targetMode; }
    public ItemStack getPendingOutput() { return pendingOutput.copy(); }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_STEP; }
    @Override protected int energySlotX() { return 28; }
    @Override protected int energySlotY() { return 38; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs,
                                                         List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return !pendingOutput.isEmpty() || targetSlot != null && !targetSlot.isEmpty(); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> status.ordinal(), value -> status = Status.values()[Math.clamp(value, 0, Status.values().length - 1)]));
        container.track(SyncableInt.create(() -> nominalFee, value -> nominalFee = value));
        container.track(SyncableInt.create(() -> interval, value -> interval = value));
        container.track(SyncableInt.create(() -> targetMode, value -> targetMode = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("goety_mending_pending_output", saveCountedItemStack(pendingOutput, registries));
        tag.putLong("goety_mending_last_step", lastStepTick);
        tag.putBoolean("goety_mending_settlement_fault", settlementFault);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        pendingOutput = loadCountedItemStack(tag.getCompound("goety_mending_pending_output"), registries);
        lastStepTick = tag.contains("goety_mending_last_step") ? tag.getLong("goety_mending_last_step") : Long.MIN_VALUE;
        settlementFault = tag.getBoolean("goety_mending_settlement_fault");
    }
    private record Source(Status status, int souls, ServerPlayer owner) { }

}
