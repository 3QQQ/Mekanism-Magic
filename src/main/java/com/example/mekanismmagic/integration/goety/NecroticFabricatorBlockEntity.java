package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.MekanismMagic;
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
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** A single real candle/cage source internalized with the brazier; no FE-to-soul conversion. */
public final class NecroticFabricatorBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 4_000_000L;
    private InputInventorySlot[] materials;
    private InputInventorySlot soulSource;
    private List<ItemStack> pending = new ArrayList<>();
    private List<ItemStack> boundInputs = List.of(), settlement = List.of();
    private ItemStack preparedOutput = ItemStack.EMPTY;
    private String recipeId = "", signature = "";
    private boolean updating, fault;
    private long lastWorkTick = Long.MIN_VALUE, contentsRevision;
    private int syncedStatus;
    private enum Status { IDLE, RUNNING, PAUSED, WRONG_BIOME, NO_SOULS, NO_ENERGY, OUTPUT_FULL, RECIPE_CHANGED, FAULT }

    public NecroticFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        materials = new InputInventorySlot[5];
        IContentsListener watched = () -> { contentsRevision++; listener.onContentsChanged(); };
        List<IInventorySlot> inputs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            materials[i] = registerLogicalSlot(helper, i, new SingleInput(false, watched,
                    NecroticFabricationLayout.inputX(i), NecroticFabricationLayout.inputY(i)));
            inputs.add(materials[i]);
        }
        soulSource = registerLogicalSlot(helper, 8, new SingleInput(true, watched, 8, 60));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, 148, 39));
        inputSlot = materials[0];
        var config = setupNativeItemIO(inputs, List.of(outputSlot), List.of(soulSource));
        addNativeItemSlotInfo(config, DataType.EXTRA, true, false, List.of(soulSource));
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !live(server)) return changed;
            if (!settlement.isEmpty()) applySettlement(server);
            if (!live(server)) return changed;
            changed |= flush(server);
            if (!live(server)) return changed;
            if (!canFunction()) return finish(changed, false, Status.PAUSED);
            if (fault) return finish(changed, false, Status.FAULT);
            if (!pending.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            if (!server.getBiome(worldPosition).is(Biomes.DEEP_DARK)) {
                if (hasMaterials()) returnInputs(server);
                return finish(true, false, Status.WRONG_BIOME);
            }
            if (!hasMaterials()) { clearPrepared(); return finish(changed, false, Status.IDLE); }
            List<ItemStack> before = materialState(); long beforeRevision = contentsRevision;
            var selected = NecroticFabricationRecipeBridge.find(server, before);
            if (!mayWork(server) || beforeRevision != contentsRevision || !matches(before)) return changed;
            if (selected.isEmpty()) {
                if (!recipeId.isEmpty()) { returnInputs(server); return finish(true, false, Status.RECIPE_CHANGED); }
                return finish(changed, false, Status.IDLE);
            }
            var recipe = selected.get();
            String currentSignature = NecroticFabricationRecipeBridge.signature(recipe, server);
            if (!mayWork(server) || beforeRevision != contentsRevision || !matches(before)) return changed;
            if (!recipeId.isEmpty() && (!recipeId.equals(recipe.id().toString()) || !signature.equals(currentSignature)
                    || !matches(boundInputs))) {
                returnInputs(server); return finish(true, false, Status.RECIPE_CHANGED);
            }
            if (recipeId.isEmpty()) {
                ItemStack result = recipe.recipe().assemble(NecroticFabricationRecipeBridge.input(before), server.registryAccess());
                if (!mayWork(server) || beforeRevision != contentsRevision || !matches(before)) return changed;
                if (result.isEmpty() || result.getCount() > result.getMaxStackSize()) return finish(changed, false, Status.FAULT);
                boundInputs = before; preparedOutput = result.copy(); recipeId = recipe.id().toString();
                signature = currentSignature; progress = 0; progressRequired = recipe.recipe().getSoulCost(); changed = true;
            }
            var debit = GoetyMachineSoulSource.plan(server, soulSource.getStack(), 1, true);
            if (debit.isEmpty()) {
                // Native brazier interruption returns unconsumed materials but never refunds spent souls.
                if (progress > 0) returnInputs(server);
                return finish(true, false, Status.NO_SOULS);
            }
            if (!outputSlot.insertItem(preparedOutput, Action.SIMULATE, AutomationType.INTERNAL).isEmpty())
                return finish(changed, false, Status.OUTPUT_FULL);
            if (!mayWork(server) || !matches(boundInputs) || !debit.get().matches(soulSource.getStack())) return changed;
            if (lastWorkTick == server.getGameTime()) return changed;
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage)
                return finish(changed, false, Status.NO_ENERGY);
            if (!mayWork(server) || !matches(boundInputs) || !debit.get().matches(soulSource.getStack())) return changed;
            lastWorkTick = server.getGameTime();
            long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
            if (paid != usage) { refundProcessingEnergy(paid); return finish(true, false, Status.NO_ENERGY); }
            if (!mayWork(server) || !matches(boundInputs) || !debit.get().matches(soulSource.getStack())) return changed;
            progress++;
            List<ItemStack> after = new ArrayList<>();
            if (progress >= progressRequired) {
                pending.add(preparedOutput.copy());
                for (int i = 0; i < 5; i++) after.add(ItemStack.EMPTY);
                clearPrepared();
            } else after.addAll(materialState());
            after.add(debit.get().replacement().copy());
            settlement = List.copyOf(after); setChanged(); applySettlement(server);
            // A Loss event returns no receipt. The local step is committed before notifying it,
            // and is never retried because an event changed or cancelled the owner's balance loss.
            try { debit.get().notifyOwner(); }
            catch (RuntimeException failure) {
                fault = true; MekanismMagic.LOGGER.error("Necrotic fabrication owner settlement failed at {}; replay disabled", worldPosition, failure);
            }
            return finish(true, !fault, fault ? Status.FAULT : Status.RUNNING);
        } finally { updating = false; }
    }
    private boolean live(ServerLevel server) { return !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    private boolean mayWork(ServerLevel server) { return live(server) && canFunction() && !fault; }
    private List<ItemStack> materialState() { return java.util.Arrays.stream(materials).map(slot -> slot.getStack().copy()).toList(); }
    private boolean matches(List<ItemStack> expected) {
        if (expected.size() != materials.length) return false;
        for (int i = 0; i < materials.length; i++) if (!ItemStack.matches(expected.get(i), materials[i].getStack())) return false;
        return true;
    }
    private boolean hasMaterials() { return java.util.Arrays.stream(materials).anyMatch(slot -> !slot.isEmpty()); }
    private void clearPrepared() { recipeId = signature = ""; boundInputs = List.of(); preparedOutput = ItemStack.EMPTY; progress = 0; progressRequired = 1; }
    private void returnInputs(ServerLevel server) {
        List<ItemStack> after = new ArrayList<>();
        for (var material : materials) { if (!material.isEmpty()) pending.add(material.getStack().copy()); after.add(ItemStack.EMPTY); }
        after.add(soulSource.getStack().copy()); settlement = List.copyOf(after); clearPrepared(); setChanged(); applySettlement(server);
    }
    private void applySettlement(ServerLevel server) {
        if (settlement.size() != 6) { fault = true; return; }
        var after = settlement;
        for (int i = 0; i < 5; i++) { materials[i].setStackUnchecked(after.get(i).copy()); if (!live(server)) return; }
        soulSource.setStackUnchecked(after.get(5).copy()); if (live(server)) settlement = List.of();
    }
    private boolean flush(ServerLevel server) {
        boolean changed = false;
        while (!pending.isEmpty() && live(server)) {
            ItemStack queued = pending.getFirst(), rejected = outputSlot.insertItem(queued, Action.SIMULATE, AutomationType.INTERNAL);
            int accepted = queued.getCount() - rejected.getCount();
            if (accepted <= 0 || !live(server)) break;
            // Reserve before an output listener can save/re-enter the machine.
            ItemStack delivered = queued.copyWithCount(accepted);
            if (accepted == queued.getCount()) pending.removeFirst(); else pending.set(0, queued.copyWithCount(queued.getCount() - accepted));
            var remaining = outputSlot.insertItem(delivered, Action.EXECUTE, AutomationType.INTERNAL);
            if (!remaining.isEmpty()) pending.addFirst(remaining.copy());
            changed = true;
        }
        return changed;
    }
    private boolean finish(boolean changed, boolean active, Status next) {
        if (syncedStatus != next.ordinal()) { syncedStatus = next.ordinal(); changed = true; }
        if (changed) setChanged(); return finishServerUpdate(changed, active);
    }
    public IInventorySlot getMaterialSlot(int index) { return materials[index]; }
    public IInventorySlot getSoulSourceSlot() { return soulSource; }
    public List<ItemStack> getPendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    public String getStatusKey() { return "gui.mekanism_magic.necrotic.status." + Status.values()[Math.clamp(syncedStatus, 0, Status.values().length - 1)].name().toLowerCase(Locale.ROOT); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container); container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag state = new CompoundTag(); state.putString("recipe", recipeId); state.putString("signature", signature);
        state.put("prepared", saveCountedItemStack(preparedOutput, registries)); state.putBoolean("fault", fault);
        state.putLong("last_work_tick", lastWorkTick); state.putInt("progress", progress); state.putInt("required", progressRequired);
        state.put("bound_inputs", saveItems(boundInputs, registries)); state.put("settlement", saveItems(settlement, registries));
        state.put("pending", saveItems(pending, registries)); tag.put("goety_necrotic_fabrication", state);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        var state = tag.getCompound("goety_necrotic_fabrication"); recipeId = state.getString("recipe"); signature = state.getString("signature");
        preparedOutput = loadCountedItemStack(state.getCompound("prepared"), registries); fault = state.getBoolean("fault");
        lastWorkTick = state.contains("last_work_tick") ? state.getLong("last_work_tick") : Long.MIN_VALUE;
        progress = Math.max(0, state.getInt("progress")); progressRequired = Math.max(1, state.getInt("required"));
        boundInputs = readItems(state.getList("bound_inputs", Tag.TAG_COMPOUND), registries); settlement = readItems(state.getList("settlement", Tag.TAG_COMPOUND), registries);
        pending = new ArrayList<>(readItems(state.getList("pending", Tag.TAG_COMPOUND), registries));
        if (!settlement.isEmpty() && settlement.size() != 6 || !recipeId.isEmpty() && (boundInputs.size() != 5 || preparedOutput.isEmpty() || progress >= progressRequired)) fault = true;
    }
    private static ListTag saveItems(List<ItemStack> items, HolderLookup.Provider registries) {
        ListTag tag = new ListTag(); for (var stack : items) tag.add(saveCountedItemStack(stack, registries)); return tag;
    }
    private static List<ItemStack> readItems(ListTag tags, HolderLookup.Provider registries) {
        List<ItemStack> items = new ArrayList<>(); for (var tag : tags) items.add(loadCountedItemStack((CompoundTag)tag, registries)); return List.copyOf(items);
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return 28; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return !recipeId.isEmpty() || !pending.isEmpty() || hasMaterials(); }
    private static final class SingleInput extends InputInventorySlot {
        SingleInput(boolean soul, IContentsListener listener, int x, int y) { super(stack -> !soul || GoetyMachineSoulSource.accepts(stack), stack -> true, listener, x, y); }
        @Override public int getLimit(ItemStack stack) { return 1; }
    }
}
