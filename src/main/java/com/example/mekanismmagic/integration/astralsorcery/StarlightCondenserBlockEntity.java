package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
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
import mekanism.common.inventory.slot.BasicInventorySlot;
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

/** Standalone lightwell processing: one owned catalyst and a real, output-only fluid tank. */
public final class StarlightCondenserBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int SCREEN_HEIGHT = 176;
    /** Experimental price per native generation trial, in J; not a fixed fluid conversion ratio. */
    public static final int BASE_ENERGY_PER_TICK = 200;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int FLUID_CAPACITY = 16_000;
    public static final int FEED_SLOT = 0;
    public static final int WORKING_CATALYST_SLOT = 1;
    public static final int CONTAINER_INPUT_SLOT = 2;
    public static final String STATE_TAG = "starlight_condenser_machine";

    private BasicInventorySlot catalystFeed;
    private BasicInventorySlot workingCatalyst;
    private FluidInventorySlot containerInput;
    private OutputInventorySlot containerOutput;
    private BasicFluidTank outputTank;
    private FluidStack pendingFluid = FluidStack.EMPTY;
    private long randomState;
    private boolean randomInitialized;
    private int syncedStatus;
    private long trialsCompleted;

    public StarlightCondenserBlockEntity(BlockPos pos, BlockState state) {
        super(AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK.get().builtInRegistryHolder(), pos, state);
        getEjector().setOutputData(getConfig(), TransmissionType.ITEM, TransmissionType.FLUID);
    }

    @Override protected EnumSet<TransmissionType> nativeTransmissions() {
        return EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID);
    }

    private void ensureTank(IContentsListener listener) {
        if (outputTank == null) outputTank = BasicFluidTank.output(FLUID_CAPACITY, listener);
    }

    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTank(listener);
        FluidTankHelper helper = FluidTankHelper.forSideWithConfig(this);
        helper.addTank(outputTank);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.OUTPUT, new FluidSlotInfo(false, true, outputTank));
        config.setCanEject(true);
        config.setEjecting(true);
        for (RelativeSide side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.OUTPUT, RelativeSide.TOP);
        return helper.build();
    }

    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTank(listener);
        catalystFeed = registerLogicalSlot(helper, FEED_SLOT, BasicInventorySlot.at(
                (stack, automation) -> automation != AutomationType.EXTERNAL,
                (stack, automation) -> true,
                stack -> level == null || AstralLightwellRecipeCatalog.accepts(level, stack),
                listener, 44, 38));
        // This visible slot is not a removable sample. One item is committed from
        // the feed before its first trial and remains owned until it shatters.
        workingCatalyst = registerLogicalSlot(helper, WORKING_CATALYST_SLOT, BasicInventorySlot.at(
                (stack, automation) -> false, (stack, automation) -> false,
                stack -> true, listener, 80, 38));
        containerInput = registerLogicalSlot(helper, CONTAINER_INPUT_SLOT,
                FluidInventorySlot.drain(outputTank, listener, 116, 38));
        containerOutput = registerLogicalSlot(helper, OUTPUT_SLOT,
                OutputInventorySlot.at(listener, 116, 59));
        setupNativeItemIO(List.of(catalystFeed, containerInput), List.of(containerOutput), List.of());
    }

    @Override protected boolean onUpdateServer() {
        boolean changed = nativeBaseUpdate();
        clearNativeRecipeWarnings();
        if (!(level instanceof ServerLevel server)) return finishServerUpdate(changed, false);
        containerInput.drainTank(containerOutput);
        // Already paid output remains deliverable while redstone pauses new work.
        if (!pendingFluid.isEmpty()) {
            int before = pendingFluid.getAmount();
            pendingFluid = outputTank.insert(pendingFluid, Action.EXECUTE, AutomationType.INTERNAL);
            changed |= before != pendingFluid.getAmount();
            if (!pendingFluid.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (!canFunction()) return finish(changed, false, Status.PAUSED);

        ItemStack candidate = workingCatalyst.isEmpty() ? catalystFeed.getStack() : workingCatalyst.getStack();
        if (candidate.isEmpty()) return finish(changed, false, Status.NO_CATALYST);
        var found = AstralLightwellRecipeCatalog.find(server, candidate, outputTank.getFluid());
        if (found.isEmpty()) {
            // Keep an unsupported catalyst after a reload: never destroy a user's
            // input merely because a datapack temporarily removes its recipe.
            return finish(changed, false, Status.NO_RECIPE);
        }
        var entry = found.get();
        var recipe = entry.recipe();
        int tiers = crystalTierCount(candidate);
        int maximum;
        try {
            maximum = StarlightCondensationMath.maximumYield(tiers, recipe.getProductionMultiplier());
            StarlightCondensationMath.shatterDenominator(tiers, recipe.getShatterMultiplier());
        } catch (IllegalArgumentException failure) {
            return finish(changed, false, Status.NO_RECIPE);
        }
        if (maximum > outputTank.getNeeded()) return finish(changed, false, Status.OUTPUT_FULL);
        long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            setNotEnoughEnergyWarning(true);
            return finish(changed, false, Status.NO_ENERGY);
        }
        long drawn = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (drawn != usage) {
            refundProcessingEnergy(drawn);
            setNotEnoughEnergyWarning(true);
            return finish(changed, false, Status.NO_ENERGY);
        }
        if (workingCatalyst.isEmpty()) {
            workingCatalyst.setStack(candidate.copyWithCount(1));
            catalystFeed.shrinkStack(1, Action.EXECUTE);
            changed = true;
        }
        if (!randomInitialized) {
            randomState = server.random.nextLong();
            randomInitialized = true;
        }
        // A native lightwell performs one trial/tick. Speed repeats independent
        // native trials; production AND catalyst wear accelerate together.
        int operations = Math.max(1, MekanismUtils.getOperationsPerTick(this, 1, 1));
        for (int operation = 0; operation < operations; operation++) {
            if (workingCatalyst.isEmpty() || outputTank.getNeeded() < maximum) break;
            var cycle = StarlightCondensationMath.roll(randomState, tiers,
                    recipe.getProductionMultiplier(), recipe.getShatterMultiplier());
            randomState = cycle.nextState();
            trialsCompleted++;
            if (cycle.produced() > 0) {
                // Admission reserves the largest possible gain. Retain even an
                // unexpected rejected remainder without ever rerolling it.
                pendingFluid = outputTank.insert(new FluidStack(recipe.getGeneratedFluid(), cycle.produced()),
                        Action.EXECUTE, AutomationType.INTERNAL);
            }
            if (cycle.shatter()) workingCatalyst.setStack(ItemStack.EMPTY);
            changed = true;
            if (!pendingFluid.isEmpty()) break;
        }
        progress = 0;
        progressRequired = 1;
        activeRecipe = entry.id().toString();
        return finish(changed, true, Status.RUNNING);
    }

    private boolean finish(boolean changed, boolean active, Status status) {
        if (syncedStatus != status.ordinal()) {
            syncedStatus = status.ordinal();
            changed = true;
        }
        if (!active) activeRecipe = "";
        if (changed) setChanged();
        return finishServerUpdate(changed, active);
    }

    public static int crystalTierCount(ItemStack stack) {
        return Math.max(1, stack.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                CrystalAttributesComponent.defaultEmpty()).getTotalTierCount());
    }
    public BasicInventorySlot getCatalystFeed() { return catalystFeed; }
    public BasicInventorySlot getWorkingCatalyst() { return workingCatalyst; }
    public BasicFluidTank getOutputTank() { return outputTank; }
    public String getStatusKey() {
        return "gui.mekanism_magic.starlight_condenser." + Status.values()[
                Math.clamp(syncedStatus, 0, Status.values().length - 1)].name().toLowerCase(Locale.ROOT);
    }
    public Optional<AstralLightwellRecipeCatalog.Entry> getDisplayedRecipe() {
        ItemStack candidate = workingCatalyst.isEmpty() ? catalystFeed.getStack() : workingCatalyst.getStack();
        return AstralLightwellRecipeCatalog.find(level, candidate, outputTank.getFluid());
    }

    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableFluidStack.create(outputTank));
        container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value));
    }

    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        data.putBoolean("random_initialized", randomInitialized);
        data.putLong("random_state", randomState);
        data.putLong("trials_completed", trialsCompleted);
        if (!pendingFluid.isEmpty()) data.put("pending_fluid", pendingFluid.save(registries));
        tag.put(STATE_TAG, data);
    }

    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = tag.getCompound(STATE_TAG);
        randomInitialized = data.getBoolean("random_initialized");
        randomState = data.getLong("random_state");
        trialsCompleted = Math.max(0L, data.getLong("trials_completed"));
        pendingFluid = data.contains("pending_fluid")
                ? FluidStack.parseOptional(registries, data.getCompound("pending_fluid")) : FluidStack.EMPTY;
        syncedStatus = Status.IDLE.ordinal();
        activeRecipe = "";
    }

    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return 38; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> inputs,
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<com.example.mekanismmagic.api.IMekanismMagicAutomation.ItemInputGroup>>
    mekanismMagicPlanExternalItemInputs(
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> inputs,
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return !workingCatalyst.isEmpty() || !pendingFluid.isEmpty(); }
    private enum Status { IDLE, NO_CATALYST, NO_RECIPE, OUTPUT_FULL, NO_ENERGY, RUNNING, PAUSED }
}
