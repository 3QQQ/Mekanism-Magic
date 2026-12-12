package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.recipe.RecipeCompletion;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceHost;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.upgrade.IUpgradeData;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.FUEL_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.RETURN_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMagicResources.COMMON;

/** Real independent recipe lanes sharing one retained context and one Common Magic bank. */
public final class UniversalFactoryBlockEntity extends NativeMagicMachineBlockEntity
        implements UniversalMagicResourceHost, EssenceResourceHost, UniversalOrderHost {
    public static final int BASE_ENERGY_PER_TICK = UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK;
    public static final long ENERGY_CAPACITY = UniversalMagicMachineBlockEntity.ENERGY_CAPACITY;
    private static final String STATE_TAG = "universal_factory_state";
    private static final String BANK_TAG = "universal_factory_bank";

    private UniversalFactoryLayout factoryLayout;
    private List<Lane> lanes;
    private List<IInventorySlot> sharedInputs;
    private List<IInventorySlot> sharedOutputs;
    private IInventorySlot fuelSlot;
    private final Map<ResourceLocation, Integer> bank = new LinkedHashMap<>();
    private final Map<ResourceLocation, Integer> reversible = new LinkedHashMap<>();
    private long extractionTick = Long.MIN_VALUE;
    private int forgeTier = 1;
    private final UniversalProcessResidues clibanoResidues = new UniversalProcessResidues();
    private boolean identifierMode;
    private boolean updating;
    private CompoundTag deferredDropState;
    private final UniversalRecipeSelection factorySelection = new UniversalRecipeSelection();
    private java.util.function.Predicate<ItemStack> lockInputs;
    private int clientContextOccupation;
    private boolean clientPendingOutput;
    private int clientFuelOccupation;
    private final int[] clientMediaOccupation = new int[UniversalMediaRef.END];
    private long catalogRevision = -1;
    private final UniversalFluidInventory fluids = new UniversalFluidInventory(this::acceptsFluid, this::fluidChanged);
    private final UniversalOrderState orders = new UniversalOrderState();
    private UniversalMagicMachineBlockEntity.WorkStatus workStatus = UniversalMagicMachineBlockEntity.WorkStatus.IDLE;

    public UniversalFactoryBlockEntity(Holder<Block> block, BlockPos position, BlockState state) {
        super(block, position, state);
    }

    private UniversalFactoryLayout layout() {
        if (factoryLayout == null) factoryLayout = UniversalFactoryLayout.from(getBlockState());
        return factoryLayout;
    }

    public UniversalMachineProfile factoryProfile() { return layout().profile(); }
    public int laneCount() { return layout().lanes(); }
    public UniversalRecipeSelection recipeSelection(int lane) { return lanes.get(lane).selection; }
    public UniversalRecipeSelection factorySelection() { return factorySelection; }
    public UniversalFluidInventory fluids() { return fluids; }
    @Override public UniversalMachineProfile orderProfile() { return factoryProfile(); }
    @Override public UniversalRecipeSelection orderSelection() { return factorySelection; }
    @Override public String rejectedOrder() { return orders.rejection(); }
    @Override public void rejectOrder(ResourceLocation recipe, String product) { orders.reject(recipe, product); setChanged(); }
    @Override public boolean admitOrder(ResourceLocation id, ResourceLocation branch, List<ItemStack> items,
            List<net.neoforged.neoforge.fluids.FluidStack> liquids, net.minecraft.core.Direction side) {
        if (!live() || updating || lanes.stream().anyMatch(lane -> lane.paidTask != null)) return false;
        var destination = sharedInputs;
        if (!getInventorySlots(side).containsAll(destination)) return false;
        boolean accepted = UniversalOrderState.enter(this, (ServerLevel) level, id, branch, items, liquids, destination, fluidPort(side), fluids);
        if (accepted) { lanes.forEach(lane -> lane.nextLookup = 0); setChanged(); }
        return accepted;
    }

    public boolean lockFromCatalog(ResourceLocation id, ResourceLocation branch) {
        if (!live() || updating || fluids.hasInput() || sharedInputs.stream().anyMatch(slot -> !slot.isEmpty()) || lanes.stream().anyMatch(lane -> lane.paidTask != null
                || lane.inputs.stream().anyMatch(slot -> !slot.isEmpty()))
                || !UniversalIntake.catalogContains(level, factoryProfile(), id, branch)) return false;
        factorySelection.lock(id, branch);
        lockInputs = null;
        lanes.forEach(lane -> lane.nextLookup = 0);
        invalidateCapabilities();
        setChanged();
        return true;
    }
    public net.neoforged.neoforge.fluids.capability.IFluidHandler fluidPort(net.minecraft.core.Direction side) {
        var slots = getInventorySlots(side);
        return fluids.port(sharedInputs.stream().anyMatch(slots::contains), sharedOutputs.stream().anyMatch(slots::contains));
    }
    private boolean acceptsFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
        return level != null && UniversalIntake.validLock(level, factorySelection)
                && UniversalIntake.acceptsFluid(level, factoryProfile(), factorySelection.lockId(), stack);
    }
    private void fluidChanged() { lanes.forEach(lane -> lane.nextLookup = 0); setChanged(); }
    public boolean hasPaidTask(int lane) {
        var work = lanes.get(lane);
        return level != null && level.isClientSide() ? work.clientPaid : work.paidTask != null;
    }
    public IInventorySlot getLaneInput(int lane, int index) { return lanes.get(lane).inputs.get(index); }
    public IInventorySlot getLaneOutput(int lane) { return lanes.get(lane).output; }
    public IInventorySlot getLaneReturn(int lane) { return lanes.get(lane).returned; }
    public double getLaneProgress(int lane) {
        Lane state = lanes.get(lane);
        return Math.clamp(state.progress / (double) Math.max(1, state.requiredTicks), 0D, 1D);
    }
    public UniversalMagicMachineBlockEntity.WorkStatus getLaneStatus(int lane) { return lanes.get(lane).status; }
    public UniversalMagicMachineBlockEntity.WorkStatus getWorkStatus() { return workStatus; }
    public int getForgeTier() { return forgeTier; }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var layout = layout();
        List<IInventorySlot> inputs = new ArrayList<>();
        List<IInventorySlot> outputs = new ArrayList<>();
        List<Lane> created = new ArrayList<>(layout.lanes());
        for (int lane = 0; lane < layout.lanes(); lane++) {
            final int laneIndex = lane;
            List<IInventorySlot> laneInputs = new ArrayList<>();
            for (int index = 0; index < layout.profile().inputCount(); index++) {
                final int inputIndex = index;
                InputInventorySlot slot = new UniversalMediaSlot(this::acceptsLockedIngredient,
                        () -> occupied(lanes == null ? null : lanes.get(laneIndex), inputIndex),
                        listener, layout.inputX(lane, index), layout.inputY(lane, index));
                if (lane == 0) {
                    registerLogicalSlot(helper, index, slot);
                    if (index == 0) inputSlot = slot;
                } else {
                    helper.addSlot(slot);
                }
                laneInputs.add(slot);
                inputs.add(slot);
            }
            IInventorySlot result = OutputInventorySlot.at(listener, layout.outputX(lane), layout.outputY(lane));
            IInventorySlot returned = OutputInventorySlot.at(listener, layout.returnX(lane), layout.returnY(lane));
            if (lane == 0) {
                outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, result);
                registerLogicalSlot(helper, RETURN_SLOT, returned);
            } else {
                helper.addSlot(result);
                helper.addSlot(returned);
            }
            outputs.add(result);
            outputs.add(returned);
            created.add(new Lane(laneInputs, result, returned));
        }
        lanes = List.copyOf(created);
        List<IInventorySlot> extras = new ArrayList<>();
        containmentSlot = registerLogicalSlot(helper, CONTEXT_SLOT, new UniversalMediaSlot(stack -> {
                        if (UniversalRepair.find(level, factoryProfile(), factorySelection.lockId()).isPresent()) return false;
                        var recipe = factorySelection.locked() ? UniversalProcessRecipe.find(level, factorySelection.lockId()).orElse(null) : null;
                        return recipe != null && recipe.paidResolver() != null
                                ? UniversalIntake.acceptsMedium(level, factoryProfile(), factorySelection.lockId(), stack)
                                : acceptsLockedIngredient(stack);
                    },
                () -> occupied(null, CONTEXT_SLOT), listener, UniversalPanelLayout.FACTORY.medium(0).x() + 1, UniversalPanelLayout.FACTORY.medium(0).y() + 1));
        extras.add(containmentSlot);
        if (layout.profile() == UniversalMachineProfile.ASSEMBLY) {
            fuelSlot = registerLogicalSlot(helper, FUEL_SLOT, new UniversalMediaSlot(this::acceptsLockedIngredient,
                    () -> occupied(null, FUEL_SLOT), listener, UniversalPanelLayout.FACTORY.ritualMedium(0).x() + 1, UniversalPanelLayout.FACTORY.ritualMedium(0).y() + 1));
            extras.add(fuelSlot);
        }
        for (int i = 1; i < UniversalMediaRef.DEDICATED.length; i++) {
            final int slot = UniversalMediaRef.DEDICATED[i];
            extras.add(registerLogicalSlot(helper, slot, new UniversalMediaSlot(
                    stack -> UniversalIntake.acceptsMedium(level, factoryProfile(), factorySelection.lockId(), stack),
                    () -> occupied(null, slot), () -> { listener.onContentsChanged(); fluidChanged(); }, UniversalPanelLayout.FACTORY.medium(i).x() + 1, UniversalPanelLayout.FACTORY.medium(i).y() + 1)));
        }
        var poolInputs = new ArrayList<IInventorySlot>();
        var poolOutputs = new ArrayList<IInventorySlot>();
        for (int i = 0; i < 9; i++) {
            var in = UniversalPanelLayout.FACTORY.input(i);
            var out = UniversalPanelLayout.FACTORY.output(i);
            final int index = i;
            var input = new UniversalMediaSlot(this::acceptsLockedIngredient, () -> occupied(null, index), () -> { listener.onContentsChanged(); fluidChanged(); }, in.x() + 1, in.y() + 1);
            var output = OutputInventorySlot.at(listener, out.x() + 1, out.y() + 1);
            helper.addSlot(input);
            helper.addSlot(output);
            poolInputs.add(input);
            poolOutputs.add(output);
        }
        sharedInputs = List.copyOf(poolInputs);
        sharedOutputs = List.copyOf(poolOutputs);
        setupNativeItemIO(sharedInputs, sharedOutputs, extras);
    }

    @Override protected int energySlotX() { return UniversalPanelLayout.FACTORY.charger(factoryProfile()).x() + 1; }
    @Override protected int energySlotY() { return UniversalPanelLayout.FACTORY.charger(factoryProfile()).y() + 1; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK * laneCount(); }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }

    @Override public boolean mekanismMagicIsBusy() {
        return lanes != null && lanes.stream().anyMatch(lane -> lane.progress > 0 || !lane.pending.isEmpty());
    }

    public boolean handleRecipeButton(int buttonId) {
        if (updating || !live()) return false;
        if (UniversalMagicRecipeControls.isCancelButton(buttonId)) {
            return cancelLane(UniversalMagicRecipeControls.CANCEL_BUTTON - buttonId);
        }
        if (buttonId < UniversalRecipeSelection.BUTTON_BASE) return false;
        int code = buttonId - UniversalRecipeSelection.BUTTON_BASE;
        if ((code % 64) / 2 != 0) return false;
        for (Lane lane : lanes) findWork((ServerLevel) level, lane, snapshot(lane));
        showAvailableProducts();
        boolean lock = (code & 1) != 0;
        if (!factorySelection.chooseOperation(level, factoryProfile(), code / 64, lock)) return false;
        lockInputs = null;
        invalidateCapabilities();
        lanes.forEach(lane -> lane.nextLookup = 0);
        setChanged();
        return true;
    }

    private boolean acceptsLockedIngredient(ItemStack stack) {
        if (factorySelection == null || !factorySelection.locked() || !(level instanceof ServerLevel)) return true;
        if (!UniversalIntake.validLock(level, factorySelection)) return false;
        if (lockInputs == null) lockInputs = UniversalIntake.itemFilter(level, factoryProfile(), factorySelection.lockId());
        return lockInputs.test(stack);
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        factorySelection.track(container);
        orders.track(container);
        container.track(mekanism.common.inventory.container.sync.SyncableBoolean.create(this::hasPendingOutput, value -> clientPendingOutput = value));
        fluids.track(container);
        container.track(SyncableInt.create(() -> occupied(null, CONTEXT_SLOT), value -> clientContextOccupation = value));
        container.track(SyncableInt.create(() -> occupied(null, FUEL_SLOT), value -> clientFuelOccupation = value));
        for (int i = UniversalMediaRef.FIRST_EXTRA; i < UniversalMediaRef.END; i++) {
            final int slot = i;
            container.track(SyncableInt.create(() -> occupied(null, slot), value -> clientMediaOccupation[slot] = value));
        }
        container.track(SyncableInt.create(() -> getResource(COMMON), value -> bank.put(COMMON, Math.max(0, value))));
        container.track(SyncableInt.create(this::getForgeTier, value -> forgeTier = Math.clamp(value, 1, 5)));
        container.track(SyncableInt.create(() -> workStatus.ordinal(), value -> workStatus = status(value)));
        for (Lane lane : lanes) {
            lane.selection.track(container);
            container.track(mekanism.common.inventory.container.sync.SyncableBoolean.create(() -> lane.paidTask != null, value -> lane.clientPaid = value));
            for (int slot = 0; slot < lane.inputs.size(); slot++) {
                final int index = slot;
                container.track(SyncableInt.create(() -> occupied(lane, index), value -> lane.clientOccupation[index] = value));
            }
            container.track(SyncableInt.create(() -> lane.progress, value -> lane.progress = Math.max(0, value)));
            container.track(SyncableInt.create(() -> lane.requiredTicks, value -> lane.requiredTicks = Math.max(1, value)));
            container.track(SyncableInt.create(() -> lane.status.ordinal(), value -> lane.status = status(value)));
        }
    }

    private static UniversalMagicMachineBlockEntity.WorkStatus status(int ordinal) {
        var values = UniversalMagicMachineBlockEntity.WorkStatus.values();
        return values[Math.clamp(ordinal, 0, values.length - 1)];
    }

    @Override
    protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate();
            clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !live()) return finishServerUpdate(changed, false);
            long revision = UniversalIntake.generation();
            factorySelection.refreshLockedPreview(level, factoryProfile(), revision);
            if (catalogRevision != revision) {
                catalogRevision = revision;
                lockInputs = null;
                lanes.forEach(lane -> lane.nextLookup = 0);
            }
            changed |= migratePhysicalStock();
            if (sharedInputs.stream().allMatch(IInventorySlot::isEmpty) && !fluids.hasInput()) {
                changed |= factorySelection.clearExactOrder();
            }
            changed |= fluids.flush(this);
            boolean canProcess = canFunction();
            int start = Math.floorMod(server.getGameTime(), laneCount());
            workStatus = UniversalMagicMachineBlockEntity.WorkStatus.IDLE;
            for (Lane lane : lanes) changed |= flush(lane);
            for (int offset = 0; offset < laneCount(); offset++) {
                Lane lane = lanes.get((start + offset) % laneCount());
                if (canProcess) changed |= tickLane(server, lane);
                else lane.status = UniversalMagicMachineBlockEntity.WorkStatus.REDSTONE_DISABLED;
                if (rank(lane.status) > rank(workStatus)) workStatus = lane.status;
            }
            showAvailableProducts();
            setNotEnoughEnergyWarning(lanes.stream().anyMatch(lane -> lane.status == UniversalMagicMachineBlockEntity.WorkStatus.NEEDS_POWER));
            setInputDoesntProduceOutputWarning(lanes.stream().anyMatch(lane -> lane.status == UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE));
            if (changed) setChanged();
            return finishServerUpdate(changed, workStatus == UniversalMagicMachineBlockEntity.WorkStatus.RUNNING);
        } finally {
            updating = false;
        }
    }

    private static int rank(UniversalMagicMachineBlockEntity.WorkStatus status) {
        return switch (status) {
            case RUNNING -> 6;
            case NEEDS_POWER -> 5;
            case NEEDS_MAGIC -> 4;
            case OUTPUT_BLOCKED -> 3;
            case INVALID_RECIPE, SELECT_RECIPE, LOCKED_RECIPE -> 2;
            case REDSTONE_DISABLED -> 1;
            default -> 0;
        };
    }

    private boolean tickLane(ServerLevel server, Lane lane) {
        if (lane.paidTask != null) return advancePaidLane(lane);
        if (outputBlocked()) return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.OUTPUT_BLOCKED);
        if (sharedInputs.stream().allMatch(IInventorySlot::isEmpty) && !fluids.hasInput()) {
            boolean changed = lane.progress > 0 || !lane.activeRecipe.isEmpty();
            if (changed) lane.resetRecipe();
            lane.nextLookup = 1;
            lane.selection.clearCandidates();
            lane.status = UniversalMagicMachineBlockEntity.WorkStatus.IDLE;
            return changed;
        }
        if (lane.nextLookup == 0 || lane.inputsChanged(sharedInputs, this::getLogicalSlot)) {
            installSetupItems(server, lane);
            ItemStackHandler inventory = snapshot(lane);
            lane.observe(inventory);
            lane.work = findWork(server, lane, inventory);
            lane.nextLookup = server.getGameTime() + 20;
        }
        Work work = lane.work;
        if (work == null) {
            boolean changed = lane.progress > 0 || !lane.activeRecipe.isEmpty();
            lane.clearProgress();
            lane.status = factorySelection.locked() ? UniversalMagicMachineBlockEntity.WorkStatus.LOCKED_RECIPE
                    : lane.selection.options().isEmpty() ? UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE
                    : UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE;
            return changed;
        }
        if (work.common > getResource(COMMON)) return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.NEEDS_MAGIC);
        if (work.upgrade > 0 && lanes.stream().anyMatch(this::upgrading)) {
            return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.IDLE);
        }
        long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (energyContainer == null || energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.NEEDS_POWER);
        }
        var stock = snapshot(lane);
        for (int slot = 0; slot < work.costs.length; slot++) {
            if (work.costs[slot] > stock.getStackInSlot(slot).getCount() - occupied(null, slot)) {
                return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.IDLE);
            }
        }
        int[] mediaCosts = java.util.Arrays.copyOf(work.costs, SACRIFICE_SLOT + 1);
        var recipe = UniversalProcessRecipe.find(level, work.recipe.id()).orElse(null);
        var media = recipe == null ? UniversalIntake.occupiedMedia(server, factoryProfile(), stock, work.recipe, mediaCosts)
                : UniversalIntake.reserveProcessMedia(recipe, stock, mediaCosts, slot -> occupied(null, slot));
        if (media == null) return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
        for (var entry : media.entrySet()) {
            int slot = entry.getKey();
            if (stock.getStackInSlot(slot).getCount() - occupied(null, slot) < entry.getValue()) {
                return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.IDLE);
            }
        }
        var bonus = EarlyMagicSource.returnedItem(server, factoryProfile(), stock, work.recipe, false);
        var outcome = new UniversalPaidOutcome(work.recipe.output(), bonus, work.recipe.duration(), List.of());
        if (recipe != null && recipe.paidResolver() != null) {
            if (!UniversalOrderState.verifyPatternProduct(factorySelection, recipe.paidResolver(), server, stock, work.recipe.inputs()))
                return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
            outcome = recipe.paidResolver().resolve(server, stock, work.recipe.inputs(), media, fluids).orElse(null);
            if (outcome == null || !outcome.matchesReservation(stock, media) || isRemoved()
                    || level != server || server.getBlockEntity(worldPosition) != this || work.common > getResource(COMMON)
                    || !UniversalPaidOutcome.unchanged(stock, work.costs, sharedInputs::get, media, this::getLogicalSlot)) {
                return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
            }
        }
        if (!factorySelection.matchesExactOutput(outcome.output(), level.registryAccess()))
            return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
        var liquid = fluids.debit(recipe, level.random, outcome.fluidPlan());
        if (liquid == null) return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
        var materials = UniversalPaidTask.debit(work.costs, sharedInputs::get);
        if (materials == null) {
            fluids.settle(liquid, true);
            return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
        }
        setBank(COMMON, getResource(COMMON) - (int) work.common);
        if (!work.key.equals(lane.activeRecipe)) lane.clearProgress();
        lane.activeRecipe = work.key;
        lane.paidTask = new UniversalPaidTask(work.recipe.id(), Math.max(1, MekanismUtils.getTicks(this, outcome.duration())),
                usage, (int) work.common, materials, media, outcome.output(), outcome.byproduct(), work.upgrade, work.hiddenTrade,
                liquid, outcome.mediaChanges(), outcome.residue(), outcome.experience());
        factorySelection.operationStarted(work.recipe.id());
        if (!factorySelection.locked()) lanes.forEach(candidate -> candidate.nextLookup = 0);
        lane.observe(snapshot(lane));
        advancePaidLane(lane);
        return true;
    }

    private boolean upgrading(Lane lane) { return lane.paidTask != null && lane.paidTask.upgradeTier() > 0; }

    private boolean advancePaidLane(Lane lane) {
        var task = lane.paidTask;
        lane.requiredTicks = task.ticks();
        if (!task.matchesMedia(this::getLogicalSlot)) return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.INVALID_RECIPE);
        long paid = energyContainer.extract(task.energyPerTick(), Action.EXECUTE, AutomationType.INTERNAL);
        if (paid != task.energyPerTick()) {
            refundProcessingEnergy(paid);
            return stop(lane, UniversalMagicMachineBlockEntity.WorkStatus.NEEDS_POWER);
        }
        if (++lane.progress >= lane.requiredTicks) {
            lane.paidTask = null;
            lane.pending = task.output();
            if (!task.byproduct().isEmpty()) lane.pendingReturns.add(task.byproduct());
            var combined = clibanoResidues.settle(task.residue());
            if (!combined.isEmpty()) lane.pendingReturns.add(combined);
            lane.pendingReturns.addAll(clibanoResidues.settleExperience(task.experience()));
            task.settleMedia(this::getLogicalSlot);
            fluids.settle(task.fluid(), false);
            if (task.upgradeTier() > forgeTier) {
                forgeTier = task.upgradeTier();
                lanes.forEach(candidate -> candidate.nextLookup = 0);
            }
            if (task.spiritTrade()) lane.spiritNonce = lane.spiritNonce == Long.MAX_VALUE ? 0 : lane.spiritNonce + 1;
            lane.resetRecipe();
            flush(lane);
        }
        lane.status = UniversalMagicMachineBlockEntity.WorkStatus.RUNNING;
        return true;
    }

    private boolean outputBlocked() {
        return fluids.blocked() || lanes.stream().anyMatch(lane -> !lane.pending.isEmpty() || !lane.pendingReturns.isEmpty());
    }

    private int occupied(Lane lane, int slot) {
        if (level != null && level.isClientSide()) {
            if (slot == CONTEXT_SLOT) return clientContextOccupation;
            if (slot == FUEL_SLOT) return clientFuelOccupation;
            if (slot >= UniversalMediaRef.FIRST_EXTRA) return clientMediaOccupation[slot];
            return lane == null ? 0 : lane.clientOccupation[slot];
        }
        if (lane == null || UniversalMediaRef.shared(slot)) {
            return lanes == null ? 0 : lanes.stream().mapToInt(worker -> worker.occupied(slot)).sum();
        }
        return lane == null ? 0 : lane.occupied(slot);
    }

    private boolean cancelLane(int index) {
        if (index < 0 || index >= laneCount()) return false;
        Lane lane = lanes.get(index);
        var task = lane.paidTask;
        if (task == null) return false;
        lane.paidTask = null;
        fluids.settle(task.fluid(), true);
        lane.pendingReturns.addAll(task.paidItems());
        setBank(COMMON, getResource(COMMON) + task.magic());
        lane.resetRecipe();
        flush(lane);
        setChanged();
        return true;
    }

    private static boolean stop(Lane lane, UniversalMagicMachineBlockEntity.WorkStatus status) {
        lane.status = status;
        return false;
    }

    private Work findWork(ServerLevel server, Lane lane, ItemStackHandler inventory) {
        long seed = 0;
        if (factoryProfile() == UniversalMachineProfile.CONVERSION && ModCompatibility.occultismLoaded()
                && UniversalOccultismAdapter.hasSpirit(inventory)) {
            if (lane.spiritSalt == 0) {
                lane.spiritSalt = OccultismRecipeBridge.createSpiritTradeSalt();
                setChanged();
            }
            seed = lane.spiritSalt ^ Long.rotateLeft(lane.spiritNonce, 29);
        }
        var match = EarlyMagicProcessing.find(server, inventory, factoryProfile(), seed, forgeTier, false,
                factorySelection, lane.activeRecipe, false, getResource(COMMON), fluids);
        var choices = match.alternatives();
        lane.selection.show(choices, match.hiddenTrade());
        if (!UniversalIntake.validLock(level, factorySelection)) return null;
        boolean exact = UniversalIntake.hasExactRequest(inventory, factoryProfile());
        var selected = factorySelection.explicitChoice();
        MachineRecipeResult recipe;
        if (exact) {
            recipe = choices.stream().filter(candidate -> factorySelection.accepts(candidate.id())).findFirst().orElse(null);
        } else if (selected != null) {
            recipe = choices.stream().filter(candidate -> selected.equals(candidate.id())).findFirst().orElse(null);
        } else {
            recipe = choices.size() == 1 ? choices.getFirst() : null;
        }
        if (recipe == null) return null;
        if (!exact && selected == null && !match.qualifiedSpirit()
                && UniversalIntake.prefix(server, factoryProfile(), inventory, recipe)) return null;
        if (recipe.specialInputSlot() >= 0 || recipe.activationSlot() >= 0
                || recipe.completion() != RecipeCompletion.NONE) return null;
        int upgrade = 0;
        boolean fluidWork = UniversalProcessRecipe.find(server, recipe.id()).isPresent();
        if (recipe.output().isEmpty() && !fluidWork) {
            if (factoryProfile() != UniversalMachineProfile.ASSEMBLY || !ModCompatibility.forbiddenArcanusIntegrationEnabled()) return null;
            upgrade = UniversalForbiddenForgeAdapter.targetTier(server, recipe.id());
            if (upgrade != forgeTier + 1 || upgrade > 5) return null;
        }
        long common = UniversalMagicResources.commonCost(recipe.resourceCosts(), 1);
        if (common == Long.MAX_VALUE || recipe.inputs().isEmpty() && !fluidWork && (upgrade == 0 || common == 0)) return null;
        int count = sharedInputs.size();
        int[] costs = EarlyMagicProcessing.ingredientCosts(recipe, count, count);
        if (costs == null) return null;
        for (int i = 0; i < count; i++) {
            if (costs[i] > inventory.getStackInSlot(i).getCount()) return null;
        }
        ItemStack bonus = EarlyMagicSource.returnedItem(server, factoryProfile(), inventory, recipe, true);
        String key = EarlyMagicProcessing.key(recipe, server.registryAccess());
        return new Work(recipe, key, costs, common, upgrade, bonus, match.hiddenTrade());
    }

    private ItemStack context() { return containmentSlot.getStack(); }

    private void installSetupItems(ServerLevel server, Lane lane) {
        for (var source : sharedInputs) {
            if (source.isEmpty() || source instanceof UniversalMediaSlot medium && medium.reservedAmount() > 0) continue;
            int role = EarlyMagicSource.setupSlot(server, factoryProfile(), source.getStack(),
                    containmentSlot.isEmpty(), fuelSlot != null && fuelSlot.isEmpty());
            IInventorySlot slot = role == CONTEXT_SLOT ? containmentSlot : role == FUEL_SLOT ? fuelSlot : null;
            if (slot != null && slot.isEmpty()) {
                slot.setStack(source.getStack().copy());
                source.setStack(ItemStack.EMPTY);
            }
        }
    }

    private void showAvailableProducts() {
        var available = new java.util.LinkedHashMap<ResourceLocation, UniversalRecipeSelection.Option>();
        for (Lane lane : lanes) {
            if (sharedInputs.stream().anyMatch(slot -> !slot.isEmpty()) || fluids.hasInput()) {
                for (var option : lane.selection.options()) available.putIfAbsent(option.recipe(), option);
            }
        }
        factorySelection.showAvailable(List.copyOf(available.values()));
    }

    private ItemStack fuel() { return fuelSlot == null ? ItemStack.EMPTY : fuelSlot.getStack(); }

    private ItemStackHandler snapshot(Lane lane) {
        ItemStackHandler inventory = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
        for (int index = 0; index < sharedInputs.size(); index++) {
            inventory.setStackInSlot(index, sharedInputs.get(index).getStack().copy());
        }
        inventory.setStackInSlot(CONTEXT_SLOT, context().copy());
        inventory.setStackInSlot(FUEL_SLOT, fuel().copy());
        for (int i = UniversalMediaRef.FIRST_EXTRA; i < UniversalMediaRef.END; i++) {
            inventory.setStackInSlot(i, getLogicalSlot(i).getStack().copy());
        }
        inventory.setStackInSlot(OUTPUT_SLOT, ItemStack.EMPTY);
        inventory.setStackInSlot(RETURN_SLOT, ItemStack.EMPTY);
        return inventory;
    }

    private static boolean canFit(IInventorySlot slot, ItemStack output, boolean allowOverflow) {
        if (output.isEmpty()) return true;
        ItemStack present = slot.getStack();
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, output)) return false;
        int limit = Math.min(slot.getLimit(output), output.getMaxStackSize());
        int free = limit - present.getCount();
        return output.getCount() <= free || allowOverflow && output.getCount() > limit && free > 0;
    }

    private static ItemStack append(IInventorySlot slot, ItemStack output) {
        if (output.isEmpty()) return ItemStack.EMPTY;
        ItemStack present = slot.getStack();
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, output)) return output;
        int limit = Math.min(slot.getLimit(output), output.getMaxStackSize());
        int amount = Math.min(output.getCount(), Math.max(0, limit - present.getCount()));
        if (amount == 0) return output;
        slot.setStack(output.copyWithCount(present.getCount() + amount));
        return output.copyWithCount(output.getCount() - amount);
    }

    private boolean flush(Lane lane) {
        int count = lane.pending.getCount();
        lane.pending = offer(sharedOutputs, lane.pending);
        boolean changed = lane.pending.getCount() != count;
        for (var iterator = lane.pendingReturns.listIterator(); iterator.hasNext();) {
            var item = iterator.next();
            var rest = offer(sharedOutputs, item);
            changed |= rest.getCount() != item.getCount();
            if (rest.isEmpty()) iterator.remove();
            else iterator.set(rest);
        }
        return changed;
    }

    public List<IInventorySlot> sharedInputs() { return sharedInputs; }
    public List<IInventorySlot> sharedOutputs() { return sharedOutputs; }
    public boolean hasPendingOutput() { return level != null && level.isClientSide() ? clientPendingOutput : outputBlocked(); }
    private static ItemStack offer(List<IInventorySlot> slots, ItemStack stack) {
        for (var target : slots) {
            stack = append(target, stack);
            if (stack.isEmpty()) break;
        }
        return stack;
    }
    private boolean migratePhysicalStock() {
        boolean changed = false;
        for (var lane : lanes) {
            for (int i = 0; i < lane.inputs.size(); i++) {
                var slot = lane.inputs.get(i);
                if (slot.isEmpty() || lane.occupied(i) != 0) continue;
                var rest = offer(sharedInputs, slot.getStack().copy());
                if (rest.getCount() != slot.getCount()) { slot.setStack(rest); changed = true; }
            }
            for (var slot : List.of(lane.output, lane.returned)) {
                if (slot.isEmpty()) continue;
                var rest = offer(sharedOutputs, slot.getStack().copy());
                if (rest.getCount() != slot.getCount()) { slot.setStack(rest); changed = true; }
            }
        }
        return changed;
    }

    private boolean live() {
        if (!(level instanceof ServerLevel server) || isRemoved() || !server.getServer().isSameThread()) return false;
        var chunk = server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(worldPosition) == this;
    }

    @Override public int getResource(ResourceLocation resource) { return resource == null ? 0 : bank.getOrDefault(resource, 0); }
    @Override public int getResourceCapacity(ResourceLocation resource) {
        return Math.max(UniversalMagicResources.capacity(resource), getResource(resource));
    }
    @Override public boolean acceptsResource(ResourceLocation resource) { return !isRemoved() && COMMON.equals(resource); }
    @Override public boolean providesResource(ResourceLocation resource) {
        return !isRemoved() && resource != null && !COMMON.equals(resource) && getResource(resource) > 0;
    }
    @Override public ResourceLocation getAuraResource() {
        return bank.keySet().stream().filter(UniversalMagicResources::isAura)
                .filter(this::providesResource).min(ResourceLocation::compareTo).orElse(null);
    }

    @Override
    public int insertResource(ResourceLocation resource, int requested, boolean simulate) {
        if (!live() || !acceptsResource(resource)) return 0;
        int accepted = Math.clamp(requested, 0, Math.max(0, UniversalMagicResources.MAGIC_CAPACITY - getResource(resource)));
        if (!simulate && accepted > 0) setBank(resource, getResource(resource) + accepted);
        return accepted;
    }

    @Override
    public int extractResource(ResourceLocation resource, int requested, boolean simulate) {
        if (!live() || !providesResource(resource)) return 0;
        int extracted = Math.clamp(requested, 0, getResource(resource));
        if (!simulate && extracted > 0) {
            long now = level.getGameTime();
            if (now != extractionTick) reversible.clear();
            extractionTick = now;
            reversible.merge(resource, extracted, Math::addExact);
            setBank(resource, getResource(resource) - extracted);
        }
        return extracted;
    }

    @Override public int refundExtractedResource(ResourceLocation resource, int amount) {
        return refund(resource, amount, false);
    }

    private int refund(ResourceLocation resource, int amount, boolean simulate) {
        if (!live() || level.getGameTime() != extractionTick) return 0;
        int owned = reversible.getOrDefault(resource, 0);
        int accepted = Math.clamp(amount, 0, Math.min(owned, Integer.MAX_VALUE - getResource(resource)));
        if (!simulate && accepted > 0) {
            reversible.put(resource, owned - accepted);
            setBank(resource, getResource(resource) + accepted);
        }
        return accepted;
    }

    private void setBank(ResourceLocation resource, int amount) {
        if (amount <= 0) bank.remove(resource);
        else bank.put(resource, amount);
        setChanged();
    }

    @Override public int getStoredEssence(int channel) {
        return EssenceResources.validChannel(channel) ? getResource(EssenceResources.IDS.get(channel)) : 0;
    }
    @Override public int getEssenceCapacity(int channel) {
        return EssenceResources.validChannel(channel) ? getResourceCapacity(EssenceResources.IDS.get(channel)) : 0;
    }
    @Override public boolean canOutputEssence(int channel) {
        return EssenceResources.validChannel(channel) && providesResource(EssenceResources.IDS.get(channel));
    }
    @Override public int insertEssence(int channel, int requested, Action action) { return 0; }
    @Override public int extractEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel) ? extractResource(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }
    @Override public int refundExtractedEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel) ? refund(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }

    public record LaneState(List<ItemStack> inputs, ItemStack output, ItemStack byproduct, ItemStack pending,
                            int progress, String activeRecipe, long spiritNonce, long spiritSalt, CompoundTag selection,
                            UniversalPaidTask paidTask, List<ItemStack> pendingReturns) {
        public LaneState {
            selection = selection.copy();
            inputs = inputs.stream().map(ItemStack::copy).toList();
            output = output.copy();
            byproduct = byproduct.copy();
            pending = pending.copy();
            pendingReturns = pendingReturns.stream().map(ItemStack::copy).toList();
        }
    }

    public record FactoryState(List<LaneState> lanes, ItemStack context, ItemStack fuel,
                               Map<ResourceLocation, Integer> balances, int forgeTier, boolean identifierMode,
                               long energy, CompoundTag recipeLock, CompoundTag fluidState, List<ItemStack> poolInput, List<ItemStack> poolOutput, Map<Integer, ItemStack> extraMedia, CompoundTag combustionResidues) {
        public FactoryState {
            lanes = List.copyOf(lanes);
            context = context.copy();
            fuel = fuel.copy();
            balances = Map.copyOf(balances);
            recipeLock = recipeLock.copy();
            fluidState = fluidState.copy();
            poolInput = poolInput.stream().map(ItemStack::copy).toList();
            poolOutput = poolOutput.stream().map(ItemStack::copy).toList();
            var media = new LinkedHashMap<Integer, ItemStack>();
            extraMedia.forEach((id, value) -> media.put(id, value.copy()));
            extraMedia = Map.copyOf(media);
            combustionResidues = combustionResidues.copy();
        }
    }

    private Map<Integer, ItemStack> extraMedia() {
        var result = new LinkedHashMap<Integer, ItemStack>();
        for (int i = UniversalMediaRef.FIRST_EXTRA; i < UniversalMediaRef.END; i++) result.put(i, getLogicalSlot(i).getStack());
        return result;
    }
    public FactoryState snapshotFactoryState() {
        return new FactoryState(lanes.stream().map(lane -> new LaneState(
                lane.inputs.stream().map(IInventorySlot::getStack).toList(), lane.output.getStack(),
                lane.returned.getStack(), lane.pending, lane.progress, lane.activeRecipe, lane.spiritNonce, lane.spiritSalt,
                lane.selection.save(), lane.paidTask, lane.pendingReturns)).toList(),
                context(), fuel(), bank, forgeTier, identifierMode, energyContainer == null ? 0 : energyContainer.getEnergy(),
                factorySelection.save(), level == null ? new CompoundTag() : fluids.save(level.registryAccess(), List.of()),
                sharedInputs.stream().map(IInventorySlot::getStack).toList(),
                sharedOutputs.stream().map(IInventorySlot::getStack).toList(), extraMedia(), clibanoResidues.save());
    }

    public void restoreFactoryState(FactoryState state) {
        if (state.lanes().size() > laneCount() || fuelSlot == null && !state.fuel().isEmpty()
                || state.poolInput().size() > sharedInputs.size() || state.poolOutput().size() > sharedOutputs.size()
                || state.lanes().stream().anyMatch(lane -> lane.inputs().size() > factoryProfile().inputCount())) {
            throw new IllegalArgumentException("Factory upgrade cannot fit its saved lanes");
        }
        for (int index = 0; index < laneCount(); index++) {
            Lane lane = lanes.get(index);
            LaneState saved = index < state.lanes().size() ? state.lanes().get(index) : null;
            for (int slot = 0; slot < lane.inputs.size(); slot++) {
                lane.inputs.get(slot).setStack(saved == null || slot >= saved.inputs().size()
                        ? ItemStack.EMPTY : saved.inputs().get(slot).copy());
            }
            lane.output.setStack(saved == null ? ItemStack.EMPTY : saved.output().copy());
            lane.returned.setStack(saved == null ? ItemStack.EMPTY : saved.byproduct().copy());
            lane.restore(saved == null ? ItemStack.EMPTY : saved.pending(),
                    saved == null ? 0 : saved.progress(), saved == null ? "" : saved.activeRecipe(),
                    saved == null ? 0 : saved.spiritNonce(), saved == null ? 0 : saved.spiritSalt());
            lane.selection.load(saved == null ? new CompoundTag() : saved.selection());
            lane.paidTask = saved == null ? null : saved.paidTask();
            lane.pendingReturns.clear();
            if (saved != null) lane.pendingReturns.addAll(saved.pendingReturns().stream().map(ItemStack::copy).toList());
        }
        containmentSlot.setStack(state.context().copy());
        if (fuelSlot != null) fuelSlot.setStack(state.fuel().copy());
        restoreSharedSlots(sharedInputs, state.poolInput());
        restoreSharedSlots(sharedOutputs, state.poolOutput());
        state.extraMedia().forEach((id, stack) -> { if (getLogicalSlot(id) != null) getLogicalSlot(id).setStack(stack.copy()); });
        bank.clear();
        state.balances().forEach(this::readBank);
        clibanoResidues.load(state.combustionResidues());
        forgeTier = Math.clamp(state.forgeTier(), 1, 5);
        identifierMode = factoryProfile() == UniversalMachineProfile.ASSEMBLY && state.identifierMode();
        factorySelection.load(state.recipeLock());
        if (level != null) fluids.load(state.fluidState(), level.registryAccess());
        lockInputs = null;
        if (energyContainer != null) energyContainer.setEnergy(Math.max(0L, state.energy()));
        setChanged();
    }

    private static void restoreSharedSlots(List<IInventorySlot> slots, List<ItemStack> saved) {
        // Mekanism first copies the entire workstation inventory into the shared slots.
        // The factory snapshot already assigned the original primary inputs and outputs to lane zero.
        for (int i = 0; i < slots.size(); i++) {
            slots.get(i).setStack(i < saved.size() ? saved.get(i).copy() : ItemStack.EMPTY);
        }
    }

    @Override public IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        return new UniversalFactoryUpgradeData(super.getUpgradeData(registries), snapshotFactoryState(), getCustomName());
    }
    @Override public void parseUpgradeData(HolderLookup.Provider registries, IUpgradeData data) {
        if (data instanceof UniversalFactoryUpgradeData factory) {
            super.parseUpgradeData(registries, factory.mekanismData());
            restoreFactoryState(factory.state());
            setCustomName(factory.customName());
        } else {
            super.parseUpgradeData(registries, data);
        }
    }

    private CompoundTag saveState(HolderLookup.Provider registries) {
        return saveState(registries, false);
    }

    private CompoundTag saveState(HolderLookup.Provider registries, boolean recovered) {
        CompoundTag state = new CompoundTag();
        state.putInt("forge_tier", forgeTier);
        var residues = clibanoResidues.save();
        if (!residues.isEmpty()) state.put(UniversalProcessResidues.TAG, residues);
        state.putBoolean("identifier_mode", identifierMode);
        state.put("recipe_lock", factorySelection.save());
        state.put("order_log", orders.save());
        state.put("fluids", fluids.save(registries, recovered ? lanes.stream().filter(lane -> lane.paidTask != null)
                .flatMap(lane -> lane.paidTask.fluid().paid().stream()).toList() : List.of()));
        ListTag rows = new ListTag();
        for (Lane lane : lanes) {
            CompoundTag row = new CompoundTag();
            if (!recovered) {
                row.putInt("progress", lane.progress);
                row.putString("recipe", lane.activeRecipe);
                if (lane.paidTask != null) row.put("paid_task", lane.paidTask.save(registries));
                if (!lane.pending.isEmpty()) row.put("pending", saveCountedItemStack(lane.pending, registries));
                if (!lane.pendingReturns.isEmpty()) row.put("pending_returns", UniversalPaidTask.saveItems(lane.pendingReturns, registries));
            }
            row.putLong("nonce", lane.spiritNonce);
            row.putLong("salt", lane.spiritSalt);
            row.put("selection", lane.selection.save());
            rows.add(row);
        }
        state.put("lanes", rows);
        return state;
    }

    private void loadState(CompoundTag state, HolderLookup.Provider registries) {
        forgeTier = Math.clamp(state.getInt("forge_tier"), 1, 5);
        clibanoResidues.load(state.getCompound(UniversalProcessResidues.TAG));
        identifierMode = factoryProfile() == UniversalMachineProfile.ASSEMBLY && state.getBoolean("identifier_mode");
        factorySelection.load(state.getCompound("recipe_lock"));
        orders.load(state.getCompound("order_log"));
        fluids.load(state.getCompound("fluids"), registries);
        lockInputs = null;
        ListTag rows = state.getList("lanes", Tag.TAG_COMPOUND);
        for (int index = 0; index < laneCount(); index++) {
            CompoundTag row = index < rows.size() ? rows.getCompound(index) : new CompoundTag();
            lanes.get(index).restore(loadCountedItemStack(row.getCompound("pending"), registries),
                    row.getInt("progress"), row.getString("recipe"), row.getLong("nonce"), row.getLong("salt"));
            lanes.get(index).selection.load(row.getCompound("selection"));
            lanes.get(index).paidTask = UniversalPaidTask.load(row.getCompound("paid_task"), registries);
            lanes.get(index).pendingReturns.clear();
            lanes.get(index).pendingReturns.addAll(UniversalPaidTask.loadItems(row.getList("pending_returns", Tag.TAG_COMPOUND), registries));
        }
        if (!state.contains("recipe_lock")) migrateCommonLock();
    }

    private void migrateCommonLock() {
        var oldLocks = lanes.stream().map(lane -> lane.selection.lockId()).filter(java.util.Objects::nonNull).distinct().toList();
        if (oldLocks.size() == 1) {
            var state = new CompoundTag();
            state.putString("lock", oldLocks.getFirst().toString());
            factorySelection.load(state);
        }
    }

    /** Normal recovery separates real inventory, unfinished payments and completed products. */
    public List<ItemStack> recoverNormalDrop(ItemStack portable) {
        var items = new ArrayList<ItemStack>();
        for (var slot : getInventorySlots(null)) if (!slot.isEmpty()) items.add(slot.getStack().copy());
        var remaining = new LinkedHashMap<>(bank);
        for (var lane : lanes) {
            if (!lane.pending.isEmpty()) items.add(lane.pending.copy());
            lane.pendingReturns.stream().map(ItemStack::copy).forEach(items::add);
            if (lane.paidTask != null) {
                lane.paidTask.paidItems().stream().map(ItemStack::copy).forEach(items::add);
                if (lane.paidTask.magic() > 0) remaining.merge(COMMON, lane.paidTask.magic(), Math::addExact);
            }
        }
        portable.remove(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get());
        portable.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(remaining));
        portable.set(UniversalFactoryRegistries.FACTORY_STATE_COMPONENT, CustomData.of(saveState(level.registryAccess(), true)));
        return items;
    }

    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag values = new CompoundTag();
        bank.forEach((id, amount) -> values.putInt(id.toString(), amount));
        tag.put(BANK_TAG, values);
        tag.put(STATE_TAG, deferredDropState == null ? saveState(registries) : deferredDropState.copy());
    }

    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        deferredDropState = null;
        bank.clear();
        CompoundTag values = tag.getCompound(BANK_TAG);
        for (String key : values.getAllKeys()) readBank(ResourceLocation.tryParse(key), values.getInt(key));
        loadState(tag.getCompound(STATE_TAG), registries);
    }

    private void readBank(ResourceLocation resource, int amount) {
        if (resource != null && amount > 0) bank.put(resource, amount);
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!bank.isEmpty()) builder.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(bank));
        CompoundTag saved = deferredDropState != null ? deferredDropState.copy()
                : level == null ? null : saveState(level.registryAccess());
        if (saved != null) builder.set(UniversalFactoryRegistries.FACTORY_STATE_COMPONENT, CustomData.of(saved));
    }

    @Override protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        bank.clear();
        Map<ResourceLocation, Integer> values = input.getOrDefault(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.of());
        values.forEach(this::readBank);
        CustomData state = input.get(UniversalFactoryRegistries.FACTORY_STATE_COMPONENT);
        deferredDropState = state == null ? null : state.copyTag();
        applyDeferredDropState();
    }

    @Override protected void onNativeMachineLoaded() {
        applyDeferredDropState();
    }

    private void applyDeferredDropState() {
        if (deferredDropState != null && level != null) {
            loadState(deferredDropState, level.registryAccess());
            deferredDropState = null;
        }
    }

    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(BANK_TAG);
        tag.remove(STATE_TAG);
    }

    private record Work(MachineRecipeResult recipe, String key, int[] costs, long common, int upgrade, ItemStack maximumBonus, boolean hiddenTrade) { }

    private static final class Lane {
        UniversalPaidTask paidTask;
        final List<ItemStack> pendingReturns = new ArrayList<>();
        boolean clientPaid;
        final int[] clientOccupation;

        int occupied(int slot) { return paidTask == null ? 0 : paidTask.media().getOrDefault(slot, 0); }
        final UniversalRecipeSelection selection = new UniversalRecipeSelection();
        final List<IInventorySlot> inputs;
        final IInventorySlot output;
        final IInventorySlot returned;
        final ItemStack[] observed;
        private static final int[] LOOKUP_MEDIA = {CONTEXT_SLOT, FUEL_SLOT, UniversalMediaRef.FIRST_EXTRA,
                UniversalMediaRef.FIRST_EXTRA + 1, UniversalMediaRef.FIRST_EXTRA + 2};
        final ItemStack[] observedMedia = new ItemStack[LOOKUP_MEDIA.length];
        ItemStack pending = ItemStack.EMPTY;
        Work work;
        String activeRecipe = "";
        int progress;
        int requiredTicks = 1;
        long spiritNonce;
        long spiritSalt;
        long nextLookup;
        UniversalMagicMachineBlockEntity.WorkStatus status = UniversalMagicMachineBlockEntity.WorkStatus.IDLE;

        Lane(List<IInventorySlot> inputs, IInventorySlot output, IInventorySlot returned) {
            this.inputs = List.copyOf(inputs);
            this.clientOccupation = new int[inputs.size()];
            this.output = output;
            this.returned = returned;
            this.observed = new ItemStack[9];
        }

        boolean inputsChanged(List<IInventorySlot> shared, java.util.function.IntFunction<IInventorySlot> logicalSlot) {
            for (int index = 0; index < LOOKUP_MEDIA.length; index++) {
                var actual = logicalSlot.apply(LOOKUP_MEDIA[index]);
                if (observedMedia[index] == null || !ItemStack.matches(observedMedia[index],
                        actual == null ? ItemStack.EMPTY : actual.getStack())) return true;
            }
            for (int index = 0; index < observed.length; index++) {
                if (observed[index] == null || !ItemStack.matches(observed[index], shared.get(index).getStack())) return true;
            }
            return false;
        }

        void observe(ItemStackHandler inventory) {
            for (int index = 0; index < observed.length; index++) observed[index] = inventory.getStackInSlot(index).copy();
            for (int index = 0; index < LOOKUP_MEDIA.length; index++) {
                observedMedia[index] = inventory.getStackInSlot(LOOKUP_MEDIA[index]).copy();
            }
        }

        void clearProgress() {
            progress = 0;
            requiredTicks = 1;
            activeRecipe = "";
        }

        void resetRecipe() {
            clearProgress();
            nextLookup = 0;
            work = null;
        }

        void restore(ItemStack paid, int ticks, String recipe, long nonce, long salt) {
            resetRecipe();
            pending = paid.copy();
            progress = Math.max(0, ticks);
            activeRecipe = recipe;
            spiritNonce = Math.max(0, nonce);
            spiritSalt = salt;
            status = UniversalMagicMachineBlockEntity.WorkStatus.IDLE;
        }
    }
}
