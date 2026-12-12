package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Four single-item lanes. No player soul ledger, external spawner, or shared single-output recipe loop. */
public final class GrimInfusionChamberBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_LANE = MagicMachineEnergyProfiles.MATERIAL_PROCESSING;
    public static final long ENERGY_CAPACITY = 8_000_000L;
    public static final String LANES_TAG = "goety_grim_infusion_lanes";
    // Slot construction happens during super(); field initializers would erase these actual slots.
    private InputInventorySlot[] laneInputs;
    private OutputInventorySlot[] laneOutputs;
    private Lane[] lanes;
    private int nextLane;
    private int workingMask;
    private long lastWorkTick = Long.MIN_VALUE;
    private boolean updating;

    public GrimInfusionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }

    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        laneInputs = new InputInventorySlot[GrimInfusionLayout.LANES];
        laneOutputs = new OutputInventorySlot[GrimInfusionLayout.LANES];
        lanes = new Lane[GrimInfusionLayout.LANES];
        List<IInventorySlot> inputs = new ArrayList<>(), outputs = new ArrayList<>();
        for (int lane = 0; lane < GrimInfusionLayout.LANES; lane++) {
            final int index = lane;
            lanes[lane] = new Lane();
            IContentsListener inputListener = () -> {
                lanes[index].inputRevision++;
                // This catches pull-and-replace even when an identical stack returns before the next tick.
                if (!lanes[index].restoring) lanes[index].clearPrepared();
                listener.onContentsChanged();
            };
            laneInputs[lane] = registerLogicalSlot(helper, lane, new SingleItemInputSlot(inputListener,
                    GrimInfusionLayout.inputX(lane), GrimInfusionLayout.slotY(lane)));
            laneOutputs[lane] = registerLogicalSlot(helper, GrimInfusionLayout.outputLogicalIndex(lane),
                    OutputInventorySlot.at(listener, GrimInfusionLayout.outputX(lane), GrimInfusionLayout.slotY(lane)));
            inputs.add(laneInputs[lane]); outputs.add(laneOutputs[lane]);
        }
        inputSlot = laneInputs[0];
        outputSlot = laneOutputs[0]; // Legacy convenience getter only; all IO uses the complete four-output declaration.
        setupNativeItemIO(inputs, outputs, List.of());
    }

    @Override protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate();
            clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server)) return finishServerUpdate(changed, false);
            if (!server.getServer().isSameThread()) throw new IllegalStateException("Grim infusion must run on the server thread");
            if (!isCurrentHost(server)) return changed;
            for (int lane = 0; lane < lanes.length; lane++) {
                Lane state = lanes[lane];
                if (state.restoring) {
                    // Mek item placement restores custom NBT and inventory components separately.
                    // Attach a restored job only to its exact final physical input, then arm mutation guards.
                    if (state.hasPrepared() && !ItemStack.matches(state.preparedInput, laneInputs[lane].getStack())) state.clearPrepared();
                    state.restoring = false;
                }
                changed |= flushPending(lane, server);
                // A paid-delivery listener may replace the block. Never finish or touch another
                // old-host lane after ownership has moved to a different block entity.
                if (!isCurrentHost(server)) return changed;
            }
            if (!mayWork(server)) { workingMask = 0; return finishServerUpdate(changed, false); }
            if (lastWorkTick == server.getGameTime()) return changed;
            lastWorkTick = server.getGameTime();
            workingMask = 0;
            boolean starved = false;
            long revision = GrimInfusionRecipeBridge.revision(server.getRecipeManager());
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_LANE);
            for (int offset = 0; offset < lanes.length; offset++) {
                if (!mayWork(server)) break;
                int lane = GrimInfusionLayout.laneAt(nextLane, offset);
                Lane state = lanes[lane];
                state.invalidInput = false;
                if (!state.pendingOutput.isEmpty()) continue;
                ItemStack current = laneInputs[lane].getStack();
                if (current.isEmpty() || current.getCount() != 1) {
                    changed |= state.hasPrepared();
                    state.clearPrepared();
                    state.invalidInput = !current.isEmpty();
                    continue;
                }
                if (!state.hasPrepared() || state.validatedRevision != revision || !ItemStack.matches(state.preparedInput, current)) {
                    long sourceRevision = state.inputRevision;
                    ItemStack source = current.copy();
                    var selected = GrimInfusionRecipeBridge.find(server, current);
                    if (!mayWork(server)) break;
                    if (selected.isEmpty()) {
                        changed |= state.hasPrepared(); state.clearPrepared(); state.invalidInput = true; continue;
                    }
                    var recipe = selected.get();
                    String signature = GrimInfusionRecipeBridge.signature(recipe, server);
                    if (!mayWork(server)) break;
                    if (!state.hasPrepared() || !state.recipeId.equals(recipe.id().toString()) || !state.signature.equals(signature)
                            || !ItemStack.matches(state.preparedInput, current)) {
                        ItemStack prepared = recipe.source().assemble(new SingleRecipeInput(current.copyWithCount(1)), server.registryAccess());
                        if (!mayWork(server)) break;
                        if (!isCurrentHost(server) || state.inputRevision != sourceRevision
                                || !ItemStack.matches(source, laneInputs[lane].getStack())) continue;
                        state.clearPrepared();
                        if (prepared.isEmpty() || prepared.getCount() > prepared.getMaxStackSize()) { state.invalidInput = true; continue; }
                        state.recipeId = recipe.id().toString(); state.signature = signature;
                        state.preparedInput = source; state.preparedOutput = prepared.copy(); state.nativeDuration = recipe.duration();
                        changed = true;
                    }
                    state.validatedRevision = revision;
                }
                state.required = Math.max(1, MekanismUtils.getTicks(this, state.nativeDuration));
                // A full or incompatible result blocks this lane, never another lane's work/fees.
                ItemStack rejected = laneOutputs[lane].insertItem(state.preparedOutput, Action.SIMULATE, AutomationType.INTERNAL);
                if (!mayWork(server)) break;
                if (!rejected.isEmpty()) continue;
                ItemStack source = state.preparedInput.copy(), result = state.preparedOutput.copy();
                String sourceSignature = state.signature;
                long sourceRevision = state.inputRevision;
                long available = energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL);
                if (!mayWork(server)) break;
                if (available != usage) { starved = true; continue; }
                long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
                if (!mayWork(server)) { refundProcessingEnergy(paid); break; }
                if (paid != usage) { refundProcessingEnergy(paid); starved = true; continue; }
                // Native storage listeners run synchronously. A callback must not attach paid work
                // to a replacement stack (including pull-and-replace of an identical stack).
                if (!isCurrentHost(server) || state.inputRevision != sourceRevision || !state.hasPrepared()
                        || !state.signature.equals(sourceSignature) || !ItemStack.matches(source, laneInputs[lane].getStack())
                        || !ItemStack.matches(source, state.preparedInput) || !ItemStack.matches(result, state.preparedOutput)) {
                    refundProcessingEnergy(paid);
                    continue;
                }
                state.ticks++;
                workingMask |= 1 << lane;
                changed = true;
                if (state.ticks >= state.required) {
                    // Queue before the input's post-mutation listener: any observer sees an empty
                    // consumed input and exactly one paid output, never an unowned local result.
                    state.pendingOutput = result;
                    if (laneInputs[lane].shrinkStack(1, Action.EXECUTE) != 1) {
                        state.pendingOutput = ItemStack.EMPTY;
                        state.clearPrepared(); state.invalidInput = true;
                        workingMask &= ~(1 << lane);
                        refundProcessingEnergy(paid);
                    }
                }
            }
            if (workingMask != 0) nextLane = (nextLane + 1) % lanes.length;
            boolean working = workingMask != 0 && mayWork(server);
            setNotEnoughEnergyWarning(starved && !working);
            setReducedEnergyWarning(starved && working);
            setInputDoesntProduceOutputWarning(java.util.Arrays.stream(lanes).anyMatch(lane -> lane.invalidInput));
            if (changed) setChanged();
            if (!isCurrentHost(server)) return changed;
            return finishServerUpdate(changed, working);
        } finally { updating = false; }
    }

    private boolean isCurrentHost(ServerLevel server) {
        return !isRemoved() && server.getBlockEntity(worldPosition) == this;
    }

    private boolean mayWork(ServerLevel server) { return isCurrentHost(server) && canFunction(); }

    private boolean flushPending(int lane, ServerLevel server) {
        Lane state = lanes[lane];
        if (state.pendingOutput.isEmpty()) return false;
        ItemStack offered = state.pendingOutput;
        int amount = offered.getCount() - laneOutputs[lane].insertItem(offered, Action.SIMULATE, AutomationType.INTERNAL).getCount();
        if (!isCurrentHost(server)) return false;
        if (amount <= 0) return false;
        ItemStack reserved = offered.copyWithCount(amount);
        state.pendingOutput = offered.copyWithCount(offered.getCount() - amount);
        ItemStack rejected = laneOutputs[lane].insertItem(reserved, Action.EXECUTE, AutomationType.INTERNAL);
        if (!rejected.isEmpty()) state.pendingOutput = offered.copyWithCount(state.pendingOutput.getCount() + rejected.getCount());
        setChanged();
        return amount != rejected.getCount();
    }

    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_LANE; }
    @Override protected int energySlotX() { return GrimInfusionLayout.ENERGY_X; }
    @Override protected int energySlotY() { return GrimInfusionLayout.ENERGY_Y; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs,
                                                         List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicGroupParallelItemInputs() { return true; }
    @Override public boolean mekanismMagicIsBusy() {
        for (int lane = 0; lane < lanes.length; lane++) if (!laneInputs[lane].isEmpty() || !lanes[lane].pendingOutput.isEmpty()) return true;
        return false;
    }

    public IInventorySlot getLaneInput(int lane) { GrimInfusionLayout.checkLane(lane); return laneInputs[lane]; }
    public IInventorySlot getLaneOutput(int lane) { GrimInfusionLayout.checkLane(lane); return laneOutputs[lane]; }
    public ItemStack getLanePendingOutput(int lane) { GrimInfusionLayout.checkLane(lane); return lanes[lane].pendingOutput.copy(); }
    public ItemStack getLanePreparedOutput(int lane) { GrimInfusionLayout.checkLane(lane); return lanes[lane].preparedOutput.copy(); }
    public int getLaneTicks(int lane) { GrimInfusionLayout.checkLane(lane); return lanes[lane].ticks; }
    public int getLaneRequired(int lane) { GrimInfusionLayout.checkLane(lane); return lanes[lane].required; }
    public boolean hasLaneInvalidInput(int lane) { GrimInfusionLayout.checkLane(lane); return lanes[lane].invalidInput; }
    public double getLaneProgress(int lane) {
        GrimInfusionLayout.checkLane(lane);
        Lane state = lanes[lane];
        boolean pending = level != null && level.isClientSide ? state.syncedPending : !state.pendingOutput.isEmpty();
        return pending ? 1 : state.ticks / (double) Math.max(1, state.required);
    }

    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> workingMask, value -> workingMask = value));
        for (Lane state : lanes) {
            container.track(SyncableInt.create(() -> state.ticks, value -> state.ticks = Math.max(0, value)));
            container.track(SyncableInt.create(() -> state.required, value -> state.required = Math.max(1, value)));
            container.track(SyncableBoolean.create(() -> state.invalidInput, value -> state.invalidInput = value));
            container.track(SyncableBoolean.create(() -> !state.pendingOutput.isEmpty(), value -> state.syncedPending = value));
        }
    }

    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag saved = new ListTag();
        for (int lane = 0; lane < lanes.length; lane++) {
            Lane state = lanes[lane];
            CompoundTag entry = new CompoundTag();
            entry.putInt("lane", lane); entry.putString("recipe", state.recipeId); entry.putString("signature", state.signature);
            entry.putInt("ticks", state.ticks); entry.putInt("required", state.required); entry.putInt("native_duration", state.nativeDuration);
            entry.put("input", saveCountedItemStack(state.preparedInput, registries));
            entry.put("expected_output", saveCountedItemStack(state.preparedOutput, registries));
            entry.put("paid_output", saveCountedItemStack(state.pendingOutput, registries));
            saved.add(entry);
        }
        tag.put(LANES_TAG, saved);
        tag.putInt("goety_grim_next_lane", nextLane);
        tag.putLong("goety_grim_last_work_tick", lastWorkTick);
    }

    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        for (Lane state : lanes) { state.clearPrepared(); state.pendingOutput = ItemStack.EMPTY; state.restoring = true; }
        boolean[] seen = new boolean[lanes.length];
        ListTag saved = tag.getList(LANES_TAG, Tag.TAG_COMPOUND);
        for (int index = 0; index < saved.size(); index++) {
            CompoundTag entry = saved.getCompound(index);
            int lane = entry.getInt("lane");
            if (lane < 0 || lane >= lanes.length || seen[lane]) continue;
            seen[lane] = true;
            Lane state = lanes[lane];
            state.pendingOutput = loadCountedItemStack(entry.getCompound("paid_output"), registries);
            ItemStack input = loadCountedItemStack(entry.getCompound("input"), registries);
            ItemStack expected = loadCountedItemStack(entry.getCompound("expected_output"), registries);
            int duration = entry.getInt("native_duration");
            if (!input.isEmpty() && input.getCount() == 1 && !expected.isEmpty() && expected.getCount() <= expected.getMaxStackSize()
                    && duration > 0 && !entry.getString("recipe").isEmpty() && !entry.getString("signature").isEmpty()) {
                state.preparedInput = input; state.preparedOutput = expected; state.nativeDuration = duration;
                state.recipeId = entry.getString("recipe"); state.signature = entry.getString("signature");
                state.ticks = Math.clamp(entry.getInt("ticks"), 0, duration - 1);
                state.required = Math.max(1, entry.getInt("required"));
            }
        }
        nextLane = Math.floorMod(tag.getInt("goety_grim_next_lane"), lanes.length);
        lastWorkTick = tag.contains("goety_grim_last_work_tick") ? tag.getLong("goety_grim_last_work_tick") : Long.MIN_VALUE;
    }

    private final class SingleItemInputSlot extends InputInventorySlot {
        private SingleItemInputSlot(IContentsListener listener, int x, int y) {
            super(stack -> GrimInfusionRecipeBridge.isInput(level, stack), stack -> true, listener, x, y);
        }
        @Override public int getLimit(ItemStack stack) { return 1; }
    }

    private static final class Lane {
        private ItemStack preparedInput = ItemStack.EMPTY, preparedOutput = ItemStack.EMPTY, pendingOutput = ItemStack.EMPTY;
        private String recipeId = "", signature = "";
        private int ticks, required = 1, nativeDuration = 1;
        private long validatedRevision = Long.MIN_VALUE;
        private long inputRevision;
        private boolean invalidInput, restoring, syncedPending;
        private boolean hasPrepared() { return !preparedInput.isEmpty() && !preparedOutput.isEmpty() && !signature.isEmpty(); }
        private void clearPrepared() {
            preparedInput = preparedOutput = ItemStack.EMPTY;
            recipeId = signature = ""; ticks = 0; required = nativeDuration = 1;
            validatedRevision = Long.MIN_VALUE; invalidInput = false;
        }
    }
}
