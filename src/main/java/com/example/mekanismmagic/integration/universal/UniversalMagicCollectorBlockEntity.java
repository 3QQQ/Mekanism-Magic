package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralInternalTreeExecution;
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
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Collection modes share a paid output queue; their inputs and native costs stay distinct. */
public final class UniversalMagicCollectorBlockEntity extends NativeMagicMachineBlockEntity
        implements UniversalMagicResourceHost {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.RESOURCE_GATHERING;
    public static final long ENERGY_CAPACITY = 4_000_000L;
    private static final int SLOT_COUNT = 9;
    private static final int SOURCE_CAPACITY = 200_000;
    private static final String STATE_TAG = "universal_collector";

    /** Compatibility aliases for the three original programs. Saves now store their namespaced IDs. */
    public static final class Mode {
        public static final CollectorProgram MINING = CollectorProgram.MINING;
        public static final CollectorProgram DRYGMY = CollectorProgram.DRYGMY;
        public static final CollectorProgram TREE = CollectorProgram.TREE;
        private Mode() {}
    }
    private int nextFamily;
    private final java.util.Map<CollectorProgram, Long> retryFamilyAt = new java.util.HashMap<>();

    public enum WorkStatus { IDLE, RUNNING, NEEDS_POWER, NEEDS_SOURCE, OUTPUT_BLOCKED, INVALID_SAMPLE }

    private List<IInventorySlot> samples;
    private List<IInventorySlot> outputs;
    private CollectorProgram mode = Mode.MINING;
    private boolean modeSet;
    private WorkStatus status = WorkStatus.IDLE;
    private final List<ItemStack> pendingOutputs = new ArrayList<>();
    private List<ItemStack> preparedOutputs = List.of();
    private List<ItemStack> preparedSamples = List.of();
    private int preparedSource;
    private int source;
    private int commonMagic;
    private int clientPending;
    private boolean clientHarvestCancelable;
    private long retryAt;
    private long loadGeneration;
    private CompoundTag crop = new CompoundTag();
    private CompoundTag deferredDropState;

    public UniversalMagicCollectorBlockEntity(BlockPos position, BlockState state) {
        super(UniversalProductionRegistries.COLLECTOR_BLOCK.get().builtInRegistryHolder(), position, state);
    }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        samples = new ArrayList<>(SLOT_COUNT);
        outputs = new ArrayList<>(SLOT_COUNT);
        for (int index = 0; index < SLOT_COUNT; index++) {
            var panel = UniversalPanelLayout.A1;
            var area = index < 4 ? panel.input(index) : panel.medium(Math.min(index - 4, 3));
            int x = index == 8 ? 25 : area.x() + 1;
            int y = area.y() + 1;
            final int sample = index;
            InputInventorySlot input = registerLogicalSlot(helper, index, new UniversalMediaSlot(stack -> sampleMode(stack) != null,
                    () -> !preparedOutputs.isEmpty() && sample < preparedSamples.size() && !preparedSamples.get(sample).isEmpty() ? 1 : 0,
                    listener, x, y));
            samples.add(input);
            if (index == 0) inputSlot = input;
            outputs.add(registerLogicalSlot(helper, OUTPUT_SLOT + index,
                    OutputInventorySlot.at(listener,
                            index < 4 ? panel.output(index).x() + 1 : 118 + (index - 4) % 3 * 18,
                            index < 4 ? panel.output(index).y() + 1 : 83 + (index - 4) / 3 * 18)));
        }
        outputSlot = outputs.getFirst();
        setupNativeItemIO(samples.subList(0, 4), outputs, samples.subList(4, 8));
    }

    @Override protected int energySlotX() { return UniversalPanelLayout.A1.charger(UniversalMachineProfile.CONVERSION).x() + 1; }
    @Override protected int energySlotY() { return UniversalPanelLayout.A1.charger(UniversalMachineProfile.CONVERSION).y() + 1; }
    @Override
    protected int baseEnergyPerTick() {
        return mode == Mode.TREE ? MagicMachineEnergyProfiles.MAGIC_REACTION : BASE_ENERGY_PER_TICK;
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public List<IInventorySlot> mekanismMagicPatternInputs() { return List.of(); }
    @Override public List<IInventorySlot> mekanismMagicPersistentInputs() {
        return samples.stream().filter(slot -> {
            CollectorProgram family = sampleMode(slot.getStack());
            return family != null && family != Mode.TREE;
        }).toList();
    }

    public CollectorProgram getMode() { return mode; }
    public WorkStatus getWorkStatus() { return status; }
    public int getSourceStored() { return source; }
    public int getSourceCapacity() { return SOURCE_CAPACITY; }
    public int getCommonMagicStored() { return commonMagic; }
    public int getPendingOutputCount() {
        if (level != null && level.isClientSide()) return clientPending;
        return (int) Math.min(Integer.MAX_VALUE, pendingOutputs.stream().mapToLong(ItemStack::getCount).sum());
    }

    public static boolean available(CollectorProgram program) { return EarlyMagicSource.collectorPrograms().contains(program); }

    private void selectMode(CollectorProgram candidate) {
        mode = candidate;
        modeSet = true;
        clearPrepared();
        retryAt = retryFamilyAt.getOrDefault(candidate, 0L);
        level.invalidateCapabilities(worldPosition);
        setChanged();
    }

    private CollectorProgram sampleMode(ItemStack stack) {
        if (!stack.isEmpty() && samples != null && ModCompatibility.occultismLoaded()) {
            var program = UniversalOccultismHarvest.programFor(stack,
                    job -> samples.stream().anyMatch(slot -> UniversalOccultismHarvest.worker(slot.getStack(), job)));
            if (program != null) return program;
        }
        if (!stack.isEmpty() && samples != null && ModCompatibility.malumIntegrationEnabled()) {
            var program = UniversalMalumHarvest.PROGRAM;
            if (com.example.mekanismmagic.integration.common.entity.SimulationEntitySamples.isSample(stack)
                    && samples.stream().anyMatch(slot -> program.accepts().test(slot.getStack()))) return program;
        }
        if (!stack.isEmpty()) for (var program : EarlyMagicSource.collectorPrograms()) {
            if (ModCompatibility.occultismLoaded()
                    && (program == UniversalOccultismHarvest.FARMER || program == UniversalOccultismHarvest.LUMBERJACK)) {
                continue;
            }
            if (program.accepts().test(stack)) return program;
        }
        return null;
    }

    private int firstInput(CollectorProgram family, boolean fertilizer) {
        for (int i = 0; i < samples.size(); i++) {
            ItemStack stack = samples.get(i).getStack();
            if (sampleMode(stack) == family && stack.is(Items.BONE_MEAL) == fertilizer) return i;
        }
        return -1;
    }

    private CollectorProgram detectMode() {
        if (!preparedOutputs.isEmpty() && samplesMatch()) return mode;
        var programs = EarlyMagicSource.collectorPrograms();
        CollectorProgram fallback = null;
        for (int offset = 0; offset < programs.size(); offset++) {
            var job = programs.get((nextFamily + offset) % programs.size());
            if (ModCompatibility.occultismLoaded()
                    && (job == UniversalOccultismHarvest.FARMER || job == UniversalOccultismHarvest.LUMBERJACK)
                    && !UniversalOccultismHarvest.ready(job, samples.stream().map(IInventorySlot::getStack).toList())) continue;
            boolean planted = job == Mode.TREE && !crop.isEmpty();
            if (!planted && firstInput(job, false) < 0) continue;
            if (fallback == null) fallback = job;
            if (level.getGameTime() < retryFamilyAt.getOrDefault(job, 0L)) continue;
            if (commonMagic < job.magic().getAsInt()) continue;
            return job;
        }
        return fallback;
    }

    private void advanceFamily() {
        var programs = EarlyMagicSource.collectorPrograms();
        nextFamily = (programs.indexOf(mode) + 1) % programs.size();
    }

    @Override
    protected boolean onUpdateServer() {
        clearNativeRecipeWarnings();
        boolean changed = nativeBaseUpdate();
        if (!(level instanceof ServerLevel server)) return finishServerUpdate(changed, false);
        if (preparedOutputs.isEmpty()) changed |= arrangeSampleMedia();
        changed |= flushOutputs();
        if (!pendingOutputs.isEmpty()) return finish(WorkStatus.OUTPUT_BLOCKED, changed, false);
        CollectorProgram detected = detectMode();
        if (detected == null) {
            if (!preparedOutputs.isEmpty()) { clearPrepared(); changed = true; }
            return finish(samples.stream().allMatch(IInventorySlot::isEmpty) ? WorkStatus.IDLE : WorkStatus.INVALID_SAMPLE, changed, false);
        }
        if (!modeSet || detected != mode) selectMode(detected);
        if (!available(mode) || !canFunction()) return finish(WorkStatus.IDLE, changed, false);

        if (mode == Mode.TREE) return tickTree(server, changed);
        if (!preparedOutputs.isEmpty() && !samplesMatch()) {
            clearPrepared();
            retryAt = 0;
            changed = true;
        }
        if (preparedOutputs.isEmpty()) {
            if (isOccultismHarvest() && !hasEnergy(BASE_ENERGY_PER_TICK)) return finish(WorkStatus.NEEDS_POWER, changed, false);
            if (server.getGameTime() < retryAt) return finish(status, changed, false);
            if (!prepareHarvest(server)) {
                boolean hasInput = samples.stream().anyMatch(slot -> !slot.isEmpty());
                retryAt = server.getGameTime() + (hasInput ? 80 : 5);
                retryFamilyAt.put(mode, retryAt);
                advanceFamily();
                if (hasInput) setInputDoesntProduceOutputWarning(true);
                return finish(hasInput ? WorkStatus.INVALID_SAMPLE : WorkStatus.IDLE, changed, false);
            }
            changed = true;
        }
        int magicCost = preparedSource;
        if (commonMagic < magicCost) return finish(WorkStatus.NEEDS_SOURCE, changed, false);
        CollectorProgram workingMode = mode;
        long generation = loadGeneration;
        long paid = payEnergy(BASE_ENERGY_PER_TICK);
        if (paid <= 0) return finish(WorkStatus.NEEDS_POWER, changed, false);
        if (!stillWorking(server, workingMode, generation) || !samplesMatch()
                || commonMagic < magicCost) {
            refundEnergy(paid, generation);
            return finish(WorkStatus.IDLE, changed, false);
        }

        int slot = mode.singleSample() ? firstInput(mode, false) : -1;
        int step = mode.progress().advance(server, slot < 0 ? ItemStack.EMPTY : samples.get(slot).getStack());
        progress = (int) Math.min((long) progress + step, Integer.MAX_VALUE);
        if (progress >= progressRequired) {
            commonMagic -= magicCost;
            pendingOutputs.addAll(preparedOutputs);
            advanceFamily();
            clearPrepared();
            setChanged();
            flushOutputs();
        }
        return finish(WorkStatus.RUNNING, true, true);
    }

    private boolean prepareHarvest(ServerLevel server) {
        CollectorProgram preparingMode = mode;
        long generation = loadGeneration;
        List<ItemStack> current = collectionSamples();
        CollectorProgram.Harvest harvest;
        try {
            harvest = mode.harvest().prepare(server, worldPosition, current);
        } catch (RuntimeException invalidLoot) {
            return false;
        }
        if (harvest.outputs().isEmpty() || !stillWorking(server, preparingMode, generation)) return false;
        preparedSamples = current;
        if (!samplesMatch()) {
            clearPrepared();
            return false;
        }
        preparedOutputs = harvest.outputs();
        preparedSource = mode.magic().getAsInt();
        progress = 0;
        progressRequired = Math.max(1, MekanismUtils.getTicks(this, harvest.duration()));
        setChanged();
        return true;
    }

    private List<ItemStack> collectionSamples() {
        int miner = mode.singleSample() ? firstInput(mode, false) : -1;
        var current = new ArrayList<ItemStack>(samples.size());
        for (int i = 0; i < samples.size(); i++) {
            ItemStack stack = samples.get(i).getStack();
            boolean used = mode.singleSample() ? i == miner : sampleMode(stack) == mode;
            current.add(used ? stack.copyWithCount(1) : ItemStack.EMPTY);
        }
        return current;
    }

    private boolean samplesMatch() {
        if (preparedSamples.size() != SLOT_COUNT) return false;
        int miner = mode.singleSample() ? firstInput(mode, false) : -1;
        for (int index = 0; index < SLOT_COUNT; index++) {
            var stack = samples.get(index).getStack();
            var current = (mode.singleSample() ? index == miner : sampleMode(stack) == mode) ? stack : ItemStack.EMPTY;
            var previous = preparedSamples.get(index);
            if (current.isEmpty() && previous.isEmpty()) continue;
            if (!ItemStack.isSameItemSameComponents(current, previous)) return false;
        }
        return true;
    }

    private boolean tickTree(ServerLevel server, boolean changed) {
        long generation = loadGeneration;
        CompoundTag startingCrop = crop;
        progress = crop.getInt("growth");
        progressRequired = Math.max(1, crop.getInt("required"));
        if (crop.isEmpty()) {
            int slot = firstInput(Mode.TREE, false);
            if (slot < 0) return finish(WorkStatus.IDLE, changed, false);
            var seedSlot = samples.get(slot);
            ItemStack seed = seedSlot.getStack().copy();
            if (server.getGameTime() < retryAt) return finish(WorkStatus.INVALID_SAMPLE, changed, false);
            if (!hasEnergy(MagicMachineEnergyProfiles.MAGIC_REACTION)) {
                return finish(WorkStatus.NEEDS_POWER, changed, false);
            }
            var plant = AstralInternalTreeExecution.prepareCollectorPlant(server, seed, server.random);
            if (plant.isEmpty()) {
                retryAt = server.getGameTime() + 40;
                retryFamilyAt.put(mode, retryAt);
                advanceFamily();
                setInputDoesntProduceOutputWarning(true);
                return finish(WorkStatus.INVALID_SAMPLE, changed, false);
            }
            long paid = payEnergy(MagicMachineEnergyProfiles.MAGIC_REACTION);
            if (paid <= 0) return finish(WorkStatus.NEEDS_POWER, changed, false);
            if (!stillWorking(server, Mode.TREE, generation) || crop != startingCrop
                    || !ItemStack.matches(seed, seedSlot.getStack())) {
                refundEnergy(paid, generation);
                return finish(WorkStatus.IDLE, changed, false);
            }
            crop = plant.get().crop();
            seedSlot.setStack(seed.copyWithCount(seed.getCount() - plant.get().seeds()));
        } else if (crop.getInt("growth") < crop.getInt("required")) {
            long paid = payEnergy(MagicMachineEnergyProfiles.MAGIC_REACTION);
            if (paid <= 0) return finish(WorkStatus.NEEDS_POWER, changed, false);
            if (!stillWorking(server, Mode.TREE, generation) || crop != startingCrop) {
                refundEnergy(paid, generation);
                return finish(WorkStatus.IDLE, changed, false);
            }
            int slot = firstInput(Mode.TREE, true);
            IInventorySlot fertilizer = slot < 0 ? null : samples.get(slot);
            var growth = AstralInternalTreeExecution.growCollectorTree(server, worldPosition, crop,
                    server.getGameTime() % 20 == 0 && fertilizer != null, server.random);
            crop.putInt("growth", growth.growth());
            if (growth.usedBonemeal() && fertilizer != null) fertilizer.setStack(fertilizer.getStack().copyWithCount(fertilizer.getCount() - 1));
        } else {
            if (!hasEnergy(MagicMachineEnergyProfiles.MAGIC_REACTION)) {
                return finish(WorkStatus.NEEDS_POWER, changed, false);
            }
            // The native nursery's production floor already works indoors and by day.
            var harvest = AstralInternalTreeExecution.rollCollectorTree(server, worldPosition, crop, server.random);
            if (harvest.isEmpty()) {
                return finish(WorkStatus.INVALID_SAMPLE, changed, false);
            }
            long paid = payEnergy(MagicMachineEnergyProfiles.MAGIC_REACTION);
            if (paid <= 0) return finish(WorkStatus.NEEDS_POWER, changed, false);
            if (!stillWorking(server, Mode.TREE, generation) || crop != startingCrop) {
                refundEnergy(paid, generation);
                return finish(WorkStatus.IDLE, changed, false);
            }
            var after = harvest.get().crop();
            crop = after.getList("components", Tag.TAG_COMPOUND).isEmpty() ? new CompoundTag() : after;
            pendingOutputs.addAll(harvest.get().outputs());
            advanceFamily();
            setChanged();
            flushOutputs();
        }
        progress = crop.getInt("growth");
        progressRequired = Math.max(1, crop.getInt("required"));
        setChanged();
        return finish(WorkStatus.RUNNING, true, true);
    }

    private long energyUsage(int base) {
        return MekanismUtils.getEnergyPerTick(this, base);
    }

    private boolean hasEnergy(int base) {
        return energyContainer != null && energyContainer.getEnergy() >= energyUsage(base);
    }

    private long payEnergy(int base) {
        if (!hasEnergy(base)) return 0;
        long usage = energyUsage(base);
        long generation = loadGeneration;
        long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid == usage && generation == loadGeneration) return paid;
        refundEnergy(paid, generation);
        return 0;
    }

    private void refundEnergy(long amount, long generation) {
        if (amount > 0 && generation == loadGeneration) refundProcessingEnergy(amount);
    }

    private boolean stillWorking(ServerLevel level, CollectorProgram expected, long generation) {
        return !isRemoved() && mode == expected && generation == loadGeneration && canFunction()
                && level.getBlockEntity(worldPosition) == this;
    }

    private boolean flushOutputs() {
        boolean changed = false;
        for (int index = 4; index < outputs.size(); index++) {
            var old = outputs.get(index);
            if (!old.isEmpty()) {
                pendingOutputs.add(old.getStack().copy());
                old.setEmpty();
                changed = true;
            }
        }
        while (!pendingOutputs.isEmpty()) {
            ItemStack next = pendingOutputs.getFirst();
            if (next.isEmpty()) {
                pendingOutputs.removeFirst();
                changed = true;
                continue;
            }
            boolean moved = false;
            for (IInventorySlot slot : outputs.subList(0, 4)) {
                ItemStack existing = slot.getStack();
                if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, next)) continue;
                int limit = Math.min(next.getMaxStackSize(), slot.getLimit(next));
                int count = Math.min(next.getCount(), limit - existing.getCount());
                if (count <= 0) continue;
                ItemStack result = next.copyWithCount(existing.getCount() + count);
                // Retire these units from the paid queue before a slot listener can save the tile.
                if (count == next.getCount()) pendingOutputs.removeFirst();
                else next.shrink(count);
                slot.setStack(result);
                moved = true;
                changed = true;
                break;
            }
            if (!moved) break;
        }
        if (changed) setChanged();
        return changed;
    }

    private boolean arrangeSampleMedia() {
        boolean moved = false;
        for (int source : new int[]{0, 1, 2, 3, 8}) {
            var slot = samples.get(source);
            if (slot.isEmpty()) continue;
            var family = sampleMode(slot.getStack());
            if (family == null || source != 8 && family == Mode.TREE) continue;
            int first = family == Mode.TREE ? 0 : 4;
            for (int i = first; i < first + 4; i++) {
                var target = samples.get(i);
                if (!target.isEmpty()) continue;
                target.setStack(slot.getStack().copy());
                slot.setEmpty();
                moved = true;
                break;
            }
        }
        return moved;
    }

    private boolean isOccultismHarvest() {
        return ModCompatibility.occultismLoaded()
                && (mode == UniversalOccultismHarvest.FARMER || mode == UniversalOccultismHarvest.LUMBERJACK);
    }

    public boolean canCancelHarvest() {
        return level != null && level.isClientSide() ? clientHarvestCancelable
                : isOccultismHarvest() && !preparedOutputs.isEmpty();
    }

    boolean cancelHarvest() {
        if (!(level instanceof ServerLevel) || isRemoved() || !canCancelHarvest()) return false;
        clearPrepared();
        advanceFamily();
        retryAt = level.getGameTime() + 20;
        retryFamilyAt.put(mode, retryAt);
        status = WorkStatus.IDLE;
        setChanged();
        return true;
    }

    private void clearPrepared() {
        preparedOutputs = List.of();
        preparedSamples = List.of();
        preparedSource = 0;
        progress = 0;
        progressRequired = 1;
    }

    private boolean finish(WorkStatus next, boolean changed, boolean active) {
        status = next;
        setNotEnoughEnergyWarning(next == WorkStatus.NEEDS_POWER);
        return finishServerUpdate(changed, active);
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        var programs = EarlyMagicSource.collectorPrograms();
        container.track(SyncableInt.create(() -> programs.indexOf(mode), value -> { if (value >= 0 && value < programs.size()) mode = programs.get(value); }));
        container.track(SyncableInt.create(() -> status.ordinal(),
                value -> status = WorkStatus.values()[Math.clamp(value, 0, WorkStatus.values().length - 1)]));
        container.track(SyncableInt.create(this::getSourceStored, value -> source = value));
        container.track(SyncableInt.create(this::getCommonMagicStored, value -> commonMagic = value));
        container.track(SyncableInt.create(this::getPendingOutputCount, value -> clientPending = value));
        container.track(SyncableBoolean.create(this::canCancelHarvest, value -> clientHarvestCancelable = value));
    }

    @Override
    public int getResource(ResourceLocation id) {
        if (UniversalMagicResources.SOURCE.equals(id)) return source;
        return UniversalMagicResources.COMMON.equals(id) ? commonMagic : 0;
    }

    @Override
    public int getResourceCapacity(ResourceLocation id) {
        if (UniversalMagicResources.SOURCE.equals(id)) return SOURCE_CAPACITY;
        return UniversalMagicResources.COMMON.equals(id) ? UniversalMagicResources.MAGIC_CAPACITY : 0;
    }

    @Override
    public boolean acceptsResource(ResourceLocation id) {
        return !isRemoved() && UniversalMagicResources.COMMON.equals(id);
    }

    @Override
    public boolean providesResource(ResourceLocation id) {
        return !isRemoved() && UniversalMagicResources.SOURCE.equals(id) && source > 0;
    }

    @Override
    public int extractResource(ResourceLocation id, int amount, boolean simulate) {
        if (!(level instanceof ServerLevel) || !providesResource(id)) return 0;
        int moved = Math.clamp(amount, 0, source);
        if (!simulate && moved > 0) {
            source -= moved;
            setChanged();
        }
        return moved;
    }

    @Override
    public int refundExtractedResource(ResourceLocation id, int amount) {
        if (!(level instanceof ServerLevel) || isRemoved() || !UniversalMagicResources.SOURCE.equals(id)) return 0;
        int moved = Math.clamp(amount, 0, SOURCE_CAPACITY - source);
        if (moved > 0) {
            source += moved;
            setChanged();
        }
        return moved;
    }

    @Override
    public int insertResource(ResourceLocation id, int amount, boolean simulate) {
        if (!acceptsResource(id)) return 0;
        int moved = Math.max(0, Math.min(amount, getResourceCapacity(id) - getResource(id)));
        if (!simulate && moved > 0) {
            commonMagic += moved;
            setChanged();
        }
        return moved;
    }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put(STATE_TAG, deferredDropState == null ? saveCollectorState(registries) : deferredDropState.copy());
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        deferredDropState = null;
        if (tag.contains(STATE_TAG)) loadCollectorState(tag.getCompound(STATE_TAG), registries);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        var state = deferredDropState != null ? deferredDropState.copy() : level == null ? null : saveCollectorState(level.registryAccess());
        if (state != null) builder.set(UniversalProductionRegistries.COLLECTOR_STATE_COMPONENT, CustomData.of(state));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var saved = input.get(UniversalProductionRegistries.COLLECTOR_STATE_COMPONENT);
        deferredDropState = saved == null ? null : saved.copyTag();
        applyDropState();
    }

    @Override protected void onNativeMachineLoaded() { applyDropState(); }

    private void applyDropState() {
        if (level != null && deferredDropState != null) {
            loadCollectorState(deferredDropState, level.registryAccess());
            deferredDropState = null;
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(STATE_TAG);
    }

    private CompoundTag saveCollectorState(HolderLookup.Provider registries) {
        CompoundTag state = new CompoundTag();
        if (modeSet) state.putString("program", mode.id().toString());
        var programs = EarlyMagicSource.collectorPrograms();
        if (!programs.isEmpty()) state.putString("next_program", programs.get(Math.floorMod(nextFamily, programs.size())).id().toString());
        state.putInt("source", source);
        state.putInt("common_magic", commonMagic);
        state.putInt("progress", progress);
        state.putInt("duration", progressRequired);
        state.putInt("prepared_source", preparedSource);
        state.put("pending", writeItems(pendingOutputs, registries));
        state.put("prepared", writeItems(preparedOutputs, registries));
        state.put("samples", writeItems(preparedSamples, registries));
        if (!crop.isEmpty()) state.put("crop", crop.copy());
        return state;
    }

    private void loadCollectorState(CompoundTag state, HolderLookup.Provider registries) {
        loadGeneration++;
        retryFamilyAt.clear();
        var programs = EarlyMagicSource.collectorPrograms();
        String saved = state.getString("program");
        if (saved.isEmpty()) saved = switch (state.getString("mode")) {
            case "TREE" -> Mode.TREE.id().toString();
            case "DRYGMY" -> Mode.DRYGMY.id().toString();
            case "MINING" -> Mode.MINING.id().toString();
            default -> "";
        };
        String id = saved;
        var restored = programs.stream().filter(program -> program.id().toString().equals(id)).findFirst();
        modeSet = restored.isPresent();
        mode = restored.orElse(Mode.MINING);
        nextFamily = 0;
        for (int i = 0; i < programs.size(); i++) {
            if (programs.get(i).id().toString().equals(state.getString("next_program"))) nextFamily = i;
        }
        source = Math.clamp(state.getInt("source"), 0, SOURCE_CAPACITY);
        commonMagic = Math.clamp(state.getInt("common_magic"), 0, UniversalMagicResources.MAGIC_CAPACITY);
        progressRequired = Math.max(1, state.getInt("duration"));
        progress = Math.clamp(state.getInt("progress"), 0, progressRequired);
        preparedSource = Math.max(0, state.getInt("prepared_source"));
        pendingOutputs.clear();
        pendingOutputs.addAll(readItems(state, "pending", registries).stream().filter(stack -> !stack.isEmpty()).toList());
        preparedOutputs = readItems(state, "prepared", registries).stream().filter(stack -> !stack.isEmpty()).toList();
        preparedSamples = readItems(state, "samples", registries);
        if (restored.isEmpty()) clearPrepared();
        crop = state.getCompound("crop").copy();
        retryAt = 0;
        status = WorkStatus.IDLE;
    }

    private static ListTag writeItems(List<ItemStack> items, HolderLookup.Provider registries) {
        ListTag saved = new ListTag();
        for (var stack : items) saved.add(stack.isEmpty() ? new CompoundTag() : saveCountedItemStack(stack, registries));
        return saved;
    }

    private static List<ItemStack> readItems(CompoundTag tag, String key, HolderLookup.Provider registries) {
        ListTag saved = tag.getList(key, Tag.TAG_COMPOUND);
        List<ItemStack> items = new ArrayList<>(saved.size());
        for (int index = 0; index < saved.size(); index++) {
            items.add(loadCountedItemStack(saved.getCompound(index), registries));
        }
        return items;
    }
}
