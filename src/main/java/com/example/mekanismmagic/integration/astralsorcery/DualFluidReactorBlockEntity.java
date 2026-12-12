package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack;
import com.example.mekanismmagic.api.IMekanismMagicAutomation.ItemInputGroup;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.FluidInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Independent two-chalice production. Its 40-tick duration and 1000 J/t are addon balance values. */
public final class DualFluidReactorBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int SCREEN_HEIGHT = AstralWorkAreaLayout.DUAL_HEIGHT;
    public static final int BASE_DURATION = 40;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.RESOURCE_GATHERING;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int FLUID_CAPACITY = 16_000;
    public static final String STATE_TAG = "dual_fluid_reactor_machine";
    private BasicFluidTank tankA;
    private BasicFluidTank tankB;
    private FluidInventorySlot vesselA;
    private FluidInventorySlot vesselB;
    private OutputInventorySlot emptyVesselA;
    private OutputInventorySlot emptyVesselB;
    private String planRecipe = "";
    private String planSignature = "";
    private FluidStack requiredA = FluidStack.EMPTY;
    private FluidStack requiredB = FluidStack.EMPTY;
    private int debitA;
    private int debitB;
    private boolean planReversed;
    private ItemStack plannedOutput = ItemStack.EMPTY;
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private long randomState;
    private boolean randomInitialized;
    private long completedReactions;
    private AstralLiquidInteractionCatalog.Entry validatedEntry;
    private boolean updatingServer;
    private int syncedStatus;

    public DualFluidReactorBlockEntity(BlockPos pos, BlockState state) {
        super(AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() {
        return EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID);
    }
    private void ensureTanks(IContentsListener listener) {
        // Accept recoverable real fluids even if a datapack no longer supplies their recipe.
        if (tankA == null) tankA = BasicFluidTank.input(FLUID_CAPACITY, stack -> true, listener);
        if (tankB == null) tankB = BasicFluidTank.input(FLUID_CAPACITY, stack -> true, listener);
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTanks(listener);
        var helper = FluidTankHelper.forSideWithConfig(this);
        helper.addTank(tankA);
        helper.addTank(tankB);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, tankA));
        config.addSlotInfo(DataType.EXTRA, new FluidSlotInfo(true, false, tankB));
        config.addSlotInfo(DataType.INPUT_OUTPUT, new FluidSlotInfo(true, false, List.of(tankA, tankB)));
        config.setCanEject(false);
        for (RelativeSide side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.INPUT_OUTPUT, RelativeSide.TOP);
        return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTanks(listener);
        vesselA = registerLogicalSlot(helper, 0, FluidInventorySlot.fill(tankA, listener, AstralWorkAreaLayout.DUAL_VESSEL_A_X, AstralWorkAreaLayout.DUAL_VESSEL_Y));
        vesselB = registerLogicalSlot(helper, 1, FluidInventorySlot.fill(tankB, listener, AstralWorkAreaLayout.DUAL_VESSEL_B_X, AstralWorkAreaLayout.DUAL_VESSEL_Y));
        emptyVesselA = registerLogicalSlot(helper, 2, OutputInventorySlot.at(listener, AstralWorkAreaLayout.DUAL_VESSEL_A_X, AstralWorkAreaLayout.DUAL_REMAINDER_Y));
        emptyVesselB = registerLogicalSlot(helper, 3, OutputInventorySlot.at(listener, AstralWorkAreaLayout.DUAL_VESSEL_B_X, AstralWorkAreaLayout.DUAL_REMAINDER_Y));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, AstralWorkAreaLayout.DUAL_OUTPUT_X, AstralWorkAreaLayout.DUAL_OUTPUT_Y));
        setupNativeItemIO(List.of(vesselA, vesselB), List.of(emptyVesselA, emptyVesselB, outputSlot), List.of());
    }
    @Override protected boolean onUpdateServer() {
        if (updatingServer) return false;
        updatingServer = true;
        try { return updateReaction(); } finally { updatingServer = false; }
    }
    private boolean updateReaction() {
        if (!(level instanceof ServerLevel server) || !live(server)) return false;
        boolean changed = nativeBaseUpdate();
        clearNativeRecipeWarnings();
        vesselA.fillTank(emptyVesselA);
        vesselB.fillTank(emptyVesselB);
        if (!live(server)) return false;
        if (!pendingOutput.isEmpty()) {
            int before = pendingOutput.getCount();
            pendingOutput = outputSlot.insertItem(pendingOutput, Action.EXECUTE, AutomationType.INTERNAL);
            changed |= before != pendingOutput.getCount();
            if (!pendingOutput.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (!canFunction()) return finish(changed, false, Status.PAUSED);
        if (planRecipe.isEmpty()) {
            if (tankA.isEmpty() || tankB.isEmpty()) return finish(changed, false, Status.NO_FLUIDS);
            var eligible = AstralLiquidInteractionCatalog.eligible(server.getRecipeManager(), tankA.getFluid(), tankB.getFluid());
            if (eligible.isEmpty()) return finish(changed, false,
                    AstralLiquidInteractionCatalog.hasUnsupportedEligible(server.getRecipeManager(), tankA.getFluid(), tankB.getFluid())
                            ? Status.UNSUPPORTED_RESULT : Status.NO_RECIPE);
            // Admission must not favor only the outcomes fitting an occupied slot.
            // Reserve capacity for every eligible result before the weighted draw.
            if (eligible.stream().anyMatch(candidate -> !outputSlot.insertItem(candidate.entry().output(),
                    Action.SIMULATE, AutomationType.INTERNAL).isEmpty())) {
                return finish(changed, false, Status.OUTPUT_FULL);
            }
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
                setNotEnoughEnergyWarning(true);
                return finish(changed, false, Status.NO_ENERGY);
            }
            if (!randomInitialized) { randomState = server.random.nextLong(); randomInitialized = true; }
            DualFluidReactionMath.Decision decision;
            try {
                decision = DualFluidReactionMath.choose(randomState,
                        eligible.stream().map(AstralLiquidInteractionCatalog.Oriented::probability).toList());
            } catch (IllegalArgumentException invalidWeights) {
                return finish(changed, false, Status.NO_RECIPE);
            }
            randomState = decision.nextState();
            var selected = eligible.get(decision.selectedIndex());
            planReversed = selected.reversed();
            planRecipe = selected.entry().id().toString();
            planSignature = selected.entry().signature(server.registryAccess());
            requiredA = tankA.getFluid().copyWithAmount(selected.requiredA());
            requiredB = tankB.getFluid().copyWithAmount(selected.requiredB());
            debitA = decision.consumeA() ? selected.requiredA() : 0;
            debitB = decision.consumeB() ? selected.requiredB() : 0;
            plannedOutput = selected.entry().output();
            validatedEntry = selected.entry();
            progress = 0;
            progressRequired = BASE_DURATION;
            changed = true;
        }
        var current = AstralLiquidInteractionCatalog.byId(server.getRecipeManager(), planRecipe).orElse(null);
        if (!planValid(server, current)) {
            clearPlan();
            return finish(true, false, Status.RECIPE_CHANGED);
        }
        validatedEntry = current;
        // Even a sampled zero-cost reaction retains its minimum working-fluid qualification.
        if (!savedWorkingFluidsPresent()) {
            return finish(changed, false, Status.NO_FLUIDS);
        }
        if (!outputSlot.insertItem(plannedOutput, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (progress < progressRequired) {
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
                setNotEnoughEnergyWarning(true);
                return finish(changed, false, Status.NO_ENERGY);
            }
            long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
            if (paid != usage) {
                refundProcessingEnergy(paid);
                setNotEnoughEnergyWarning(true);
                return finish(changed, false, Status.NO_ENERGY);
            }
            progress = Math.min(progressRequired, progress + Math.max(1, MekanismUtils.getOperationsPerTick(this, 1, 1)));
            changed = true;
            if (progress < progressRequired) return finish(changed, true, Status.RUNNING);
        }
        if (!live(server)) return false;
        // Revalidate again at the irreversible boundary. The saved direction
        // belongs to this plan even if a tag reload now permits the reverse.
        current = AstralLiquidInteractionCatalog.byId(server.getRecipeManager(), planRecipe).orElse(null);
        if (!planValid(server, current)) {
            clearPlan();
            return finish(true, false, Status.RECIPE_CHANGED);
        }
        if (!savedWorkingFluidsPresent()
                || tankA.extract(debitA, Action.SIMULATE, AutomationType.INTERNAL).getAmount() != debitA
                || tankB.extract(debitB, Action.SIMULATE, AutomationType.INTERNAL).getAmount() != debitB) {
            return finish(changed, false, Status.NO_FLUIDS);
        }
        FluidStack paidA = tankA.extract(debitA, Action.EXECUTE, AutomationType.INTERNAL);
        FluidStack paidB = tankB.extract(debitB, Action.EXECUTE, AutomationType.INTERNAL);
        if (paidA.getAmount() != debitA || paidB.getAmount() != debitB) {
            if (!paidA.isEmpty()) tankA.insert(paidA, Action.EXECUTE, AutomationType.INTERNAL);
            if (!paidB.isEmpty()) tankB.insert(paidB, Action.EXECUTE, AutomationType.INTERNAL);
            return finish(true, false, Status.NO_FLUIDS);
        }
        pendingOutput = plannedOutput.copy();
        completedReactions++;
        clearPlan();
        setChanged();
        pendingOutput = outputSlot.insertItem(pendingOutput, Action.EXECUTE, AutomationType.INTERNAL);
        return finish(true, true, Status.RUNNING);
    }
    private boolean live(ServerLevel server) { return !isRemoved() && level == server && server.getBlockEntity(getBlockPos()) == this; }
    private boolean savedWorkingFluidsPresent() {
        return tankA.isFluidEqual(requiredA) && tankB.isFluidEqual(requiredB)
                && tankA.getFluidAmount() >= requiredA.getAmount() && tankB.getFluidAmount() >= requiredB.getAmount();
    }
    private boolean planValid(ServerLevel server, AstralLiquidInteractionCatalog.Entry current) {
        return current != null && !requiredA.isEmpty() && !requiredB.isEmpty() && !plannedOutput.isEmpty()
                && (validatedEntry == current || planSignature.equals(current.signature(server.registryAccess())))
                // Use the saved working fluids here. A player draining/replacing
                // a tank must pause its plan, not discard an unfavorable draw.
                && AstralLiquidInteractionCatalog.matchesOrientation(current, planReversed, requiredA, requiredB);
    }
    private void clearPlan() {
        planRecipe = "";
        planSignature = "";
        requiredA = FluidStack.EMPTY;
        requiredB = FluidStack.EMPTY;
        debitA = debitB = 0;
        planReversed = false;
        plannedOutput = ItemStack.EMPTY;
        validatedEntry = null;
        progress = 0;
        progressRequired = BASE_DURATION;
    }
    private boolean finish(boolean changed, boolean active, Status status) {
        activeRecipe = planRecipe;
        if (syncedStatus != status.ordinal()) { syncedStatus = status.ordinal(); changed = true; }
        if (changed) setChanged();
        return finishServerUpdate(changed, active);
    }
    public BasicFluidTank getTankA() { return tankA; }
    public BasicFluidTank getTankB() { return tankB; }
    public int getPlannedDebitA() { return debitA; }
    public int getPlannedDebitB() { return debitB; }
    public String getStatusKey() {
        return "gui.mekanism_magic.dual_fluid_reactor." + Status.values()[
                Math.clamp(syncedStatus, 0, Status.values().length - 1)].name().toLowerCase(Locale.ROOT);
    }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableFluidStack.create(tankA));
        container.track(SyncableFluidStack.create(tankB));
        container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        data.putString("recipe", planRecipe);
        data.putString("signature", planSignature);
        if (!requiredA.isEmpty()) data.put("required_a", requiredA.save(registries));
        if (!requiredB.isEmpty()) data.put("required_b", requiredB.save(registries));
        data.putInt("debit_a", debitA);
        data.putInt("debit_b", debitB);
        data.putBoolean("reversed", planReversed);
        data.putBoolean("random_initialized", randomInitialized);
        data.putLong("random_state", randomState);
        data.putLong("completed_reactions", completedReactions);
        if (!plannedOutput.isEmpty()) data.put("planned_output", saveCountedItemStack(plannedOutput, registries));
        if (!pendingOutput.isEmpty()) data.put("pending_output", saveCountedItemStack(pendingOutput, registries));
        tag.put(STATE_TAG, data);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = tag.getCompound(STATE_TAG);
        planRecipe = data.getString("recipe");
        planSignature = data.getString("signature");
        requiredA = data.contains("required_a") ? FluidStack.parseOptional(registries, data.getCompound("required_a")) : FluidStack.EMPTY;
        requiredB = data.contains("required_b") ? FluidStack.parseOptional(registries, data.getCompound("required_b")) : FluidStack.EMPTY;
        debitA = Math.clamp(data.getInt("debit_a"), 0, requiredA.getAmount());
        debitB = Math.clamp(data.getInt("debit_b"), 0, requiredB.getAmount());
        planReversed = data.getBoolean("reversed");
        randomInitialized = data.getBoolean("random_initialized");
        randomState = data.getLong("random_state");
        completedReactions = Math.max(0L, data.getLong("completed_reactions"));
        plannedOutput = data.contains("planned_output") ? loadCountedItemStack(data.getCompound("planned_output"), registries) : ItemStack.EMPTY;
        pendingOutput = data.contains("pending_output") ? loadCountedItemStack(data.getCompound("pending_output"), registries) : ItemStack.EMPTY;
        validatedEntry = null;
        syncedStatus = Status.IDLE.ordinal();
        // Older experimental plans cannot prove which assignment they sampled.
        // They have not consumed reactants yet; rebuild without resetting RNG.
        if (!planRecipe.isEmpty() && !data.contains("reversed")) clearPlan();
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return 38; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<PatternStack> inputs, List<PatternStack> outputs) { return false; }
    @Override public Optional<List<ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<PatternStack> inputs, List<PatternStack> outputs) {
        return Optional.empty();
    }
    @Override public boolean mekanismMagicIsBusy() { return !planRecipe.isEmpty() || !pendingOutput.isEmpty(); }
    private enum Status { IDLE, NO_FLUIDS, NO_RECIPE, OUTPUT_FULL, NO_ENERGY, PAUSED, RUNNING, RECIPE_CHANGED, UNSUPPORTED_RESULT }
}
