package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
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
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.FluidInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Compact infusion plan. No native TileInfuser, liquid blocks, or pretend native recipe events. */
public final class StarlightInfusionChamberBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int SCREEN_HEIGHT = 176;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int FLUID_CAPACITY = 16_000;
    public static final int WORKING_SLOT = 1;
    public static final int VESSEL_INPUT = 2;
    public static final int VESSEL_REMAINDER = 3;
    public static final String STATE_TAG = "starlight_infusion_machine";

    private BasicInventorySlot workingMaterial;
    private FluidInventorySlot vesselInput;
    private OutputInventorySlot vesselRemainder;
    private BasicFluidTank inputTank;
    private String planRecipe = "";
    private String planSignature = "";
    private String planFluid = "";
    private ItemStack plannedOutput = ItemStack.EMPTY;
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private boolean chaliceMode;
    private float poolChance;
    private boolean multipleSources;
    private int workingVolume;
    private int fixedCost;
    private boolean costSelected;
    private int selectedCost;
    private boolean randomInitialized;
    private long randomState;
    private int syncedStatus;
    private AstralInfusionRecipeCatalog.Entry validatedEntry;
    private boolean updatingServer;

    public StarlightInfusionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() {
        return EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID);
    }
    private void ensureTank(IContentsListener listener) {
        if (inputTank == null) inputTank = BasicFluidTank.input(FLUID_CAPACITY,
                stack -> AstralInfusionRecipeCatalog.acceptsFluid(level, stack), listener);
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTank(listener);
        FluidTankHelper helper = FluidTankHelper.forSideWithConfig(this);
        helper.addTank(inputTank);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, inputTank));
        config.setCanEject(false);
        for (RelativeSide side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.INPUT, RelativeSide.TOP);
        return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTank(listener);
        inputSlot = registerLogicalSlot(helper, 0, InputInventorySlot.at(
                stack -> level == null || AstralInfusionRecipeCatalog.accepts(level, stack), listener, AstralWorkAreaLayout.INFUSION_INPUT_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y));
        workingMaterial = registerLogicalSlot(helper, WORKING_SLOT, BasicInventorySlot.at(
                (stack, automation) -> automation == AutomationType.MANUAL && (planRecipe == null || planRecipe.isEmpty()),
                (stack, automation) -> false, stack -> true, listener, AstralWorkAreaLayout.INFUSION_WORKING_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, AstralWorkAreaLayout.INFUSION_OUTPUT_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y));
        vesselInput = registerLogicalSlot(helper, VESSEL_INPUT, FluidInventorySlot.fill(inputTank, listener, AstralWorkAreaLayout.INFUSION_INPUT_X, AstralWorkAreaLayout.INFUSION_VESSEL_Y));
        vesselRemainder = registerLogicalSlot(helper, VESSEL_REMAINDER, OutputInventorySlot.at(listener, AstralWorkAreaLayout.INFUSION_REMAINDER_X, AstralWorkAreaLayout.INFUSION_VESSEL_Y));
        setupNativeItemIO(List.of(inputSlot, vesselInput), List.of(outputSlot, vesselRemainder), List.of());
    }

    @Override protected boolean onUpdateServer() {
        if (updatingServer) return false;
        updatingServer = true;
        try {
            return updateInfusionPlan();
        } finally {
            updatingServer = false;
        }
    }

    private boolean updateInfusionPlan() {
        if (isRemoved() || !(level instanceof ServerLevel server)
                || server.getBlockEntity(getBlockPos()) != this) return false;
        boolean changed = nativeBaseUpdate();
        clearNativeRecipeWarnings();
        vesselInput.fillTank(vesselRemainder);
        if (!pendingOutput.isEmpty()) {
            int before = pendingOutput.getCount();
            pendingOutput = outputSlot.insertItem(pendingOutput, Action.EXECUTE, AutomationType.INTERNAL);
            changed |= before != pendingOutput.getCount();
            if (!pendingOutput.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (!canFunction()) return finish(changed, false, Status.PAUSED);
        if (planRecipe.isEmpty()) {
            ItemStack candidate = workingMaterial.isEmpty() ? inputSlot.getStack() : workingMaterial.getStack();
            if (candidate.isEmpty()) return finish(changed, false, Status.NO_INPUT);
            var found = AstralInfusionRecipeCatalog.find(server, candidate, inputTank.getFluid());
            if (found.isEmpty()) return finish(changed, false, Status.NO_RECIPE);
            var entry = found.get();
            if (inputTank.getFluidAmount() < entry.workingVolume()) return finish(changed, false, Status.NO_FLUID);
            ItemStack result = entry.recipe().getOutput();
            if (!outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
                return finish(changed, false, Status.OUTPUT_FULL);
            }
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
                setNotEnoughEnergyWarning(true);
                return finish(changed, false, Status.NO_ENERGY);
            }
            boolean fromFeed = workingMaterial.isEmpty();
            ItemStack material = candidate.copyWithCount(1);
            var start = new StarlightInfusionEvent.Start(this, entry.id(), material, result);
            NeoForge.EVENT_BUS.post(start);
            if (isRemoved() || level != server || server.getBlockEntity(getBlockPos()) != this) return false;
            if (start.isCanceled()) return finish(changed, false, Status.CANCELED);
            if (!canFunction()) return finish(changed, false, Status.PAUSED);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
                setNotEnoughEnergyWarning(true);
                return finish(changed, false, Status.NO_ENERGY);
            }
            ItemStack current = fromFeed ? inputSlot.getStack() : workingMaterial.getStack();
            if (current.isEmpty() || !ItemStack.isSameItemSameComponents(material, current)
                    || fromFeed && !workingMaterial.isEmpty()
                    || inputTank.getFluid().getFluid() != entry.recipe().getFluidInput()
                    || inputTank.getFluidAmount() < entry.workingVolume()
                    || !outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
                return finish(changed, false, Status.NO_RECIPE);
            }
            if (fromFeed) {
                workingMaterial.setStack(material);
                inputSlot.shrinkStack(1, Action.EXECUTE);
            }
            planRecipe = entry.id().toString();
            planSignature = entry.signature(server.registryAccess());
            planFluid = BuiltInRegistries.FLUID.getKey(entry.recipe().getFluidInput()).toString();
            plannedOutput = result.copy();
            chaliceMode = entry.recipe().acceptChaliceInput();
            poolChance = entry.recipe().getFluidConsumptionChance();
            multipleSources = entry.recipe().consumeMultipleFluids();
            workingVolume = entry.workingVolume();
            fixedCost = entry.fixedFluidCost();
            costSelected = false;
            selectedCost = 0;
            progress = 0;
            progressRequired = entry.recipe().getDuration();
            validatedEntry = entry;
            changed = true;
        }
        var currentRecipe = AstralInfusionRecipeCatalog.byId(server, planRecipe).orElse(null);
        if (currentRecipe == null || validatedEntry != currentRecipe
                && !planSignature.equals(currentRecipe.signature(server.registryAccess()))) {
            // Fluid/material commitment happens only at completion. Discard old
            // uncommitted results after a same-ID recipe edit; keep the real item.
            clearPlan();
            return finish(true, false, Status.RECIPE_CHANGED);
        }
        validatedEntry = currentRecipe;
        if (workingMaterial.isEmpty() || !currentRecipe.recipe().getItemInput().test(workingMaterial.getStack())) {
            clearPlan();
            return finish(true, false, Status.RECIPE_CHANGED);
        }
        if (inputTank.isEmpty() || !BuiltInRegistries.FLUID.getKey(inputTank.getFluid().getFluid()).toString().equals(planFluid)
                || inputTank.getFluidAmount() < workingVolume) return finish(changed, false, Status.NO_FLUID);
        if (!outputSlot.insertItem(plannedOutput, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return finish(changed, false, Status.OUTPUT_FULL);
        }
        if (!costSelected) {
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
            if (chaliceMode) {
                selectedCost = fixedCost;
                costSelected = true;
            } else {
                if (!randomInitialized) {
                    randomState = server.random.nextLong();
                    randomInitialized = true;
                }
                var attempt = StarlightInfusionMath.rollPool(randomState, poolChance, multipleSources);
                randomState = attempt.nextState();
                selectedCost = attempt.fluidCost();
                costSelected = attempt.finished();
                if (!costSelected) return finish(true, true, Status.FINISHING);
            }
        }
        FluidStack paidFluid = inputTank.extract(selectedCost, Action.EXECUTE, AutomationType.INTERNAL);
        if (paidFluid.getAmount() != selectedCost) {
            if (!paidFluid.isEmpty()) inputTank.insert(paidFluid, Action.EXECUTE, AutomationType.INTERNAL);
            return finish(true, false, Status.NO_FLUID);
        }
        ResourceLocation completedRecipe = ResourceLocation.parse(planRecipe);
        ItemStack completedInput = workingMaterial.getStack().copy();
        ItemStack completedOutput = plannedOutput.copy();
        int completedFluid = selectedCost;
        pendingOutput = plannedOutput.copy();
        workingMaterial.setStack(ItemStack.EMPTY);
        clearPlan();
        // All irreversible work is recorded before notifying observers.
        setChanged();
        NeoForge.EVENT_BUS.post(new StarlightInfusionEvent.Complete(this, completedRecipe,
                completedInput, completedOutput, completedFluid));
        pendingOutput = outputSlot.insertItem(pendingOutput, Action.EXECUTE, AutomationType.INTERNAL);
        return finish(true, true, Status.RUNNING);
    }

    private void clearPlan() {
        planRecipe = "";
        planSignature = "";
        planFluid = "";
        plannedOutput = ItemStack.EMPTY;
        costSelected = false;
        selectedCost = 0;
        workingVolume = 0;
        progress = 0;
        progressRequired = 1;
        validatedEntry = null;
    }
    private boolean finish(boolean changed, boolean active, Status status) {
        activeRecipe = planRecipe;
        if (syncedStatus != status.ordinal()) { syncedStatus = status.ordinal(); changed = true; }
        if (changed) setChanged();
        return finishServerUpdate(changed, active);
    }
    public BasicFluidTank getInputTank() { return inputTank; }
    public BasicInventorySlot getWorkingMaterial() { return workingMaterial; }
    public String getStatusKey() {
        return "gui.mekanism_magic.starlight_infusion_chamber." + Status.values()[
                Math.clamp(syncedStatus, 0, Status.values().length - 1)].name().toLowerCase(Locale.ROOT);
    }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableFluidStack.create(inputTank));
        container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        data.putString("recipe", planRecipe);
        data.putString("signature", planSignature);
        data.putString("fluid", planFluid);
        data.putBoolean("chalice_mode", chaliceMode);
        data.putFloat("pool_chance", poolChance);
        data.putBoolean("multiple_sources", multipleSources);
        data.putInt("working_volume", workingVolume);
        data.putInt("fixed_cost", fixedCost);
        data.putBoolean("cost_selected", costSelected);
        data.putInt("selected_cost", selectedCost);
        data.putBoolean("random_initialized", randomInitialized);
        data.putLong("random_state", randomState);
        if (!plannedOutput.isEmpty()) data.put("planned_output", saveCountedItemStack(plannedOutput, registries));
        if (!pendingOutput.isEmpty()) data.put("pending_output", saveCountedItemStack(pendingOutput, registries));
        tag.put(STATE_TAG, data);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = tag.getCompound(STATE_TAG);
        planRecipe = data.getString("recipe");
        planSignature = data.getString("signature");
        planFluid = data.getString("fluid");
        chaliceMode = data.getBoolean("chalice_mode");
        poolChance = data.getFloat("pool_chance");
        multipleSources = data.getBoolean("multiple_sources");
        workingVolume = Math.max(0, data.getInt("working_volume"));
        fixedCost = Math.max(0, data.getInt("fixed_cost"));
        costSelected = data.getBoolean("cost_selected");
        selectedCost = Math.max(0, data.getInt("selected_cost"));
        randomInitialized = data.getBoolean("random_initialized");
        randomState = data.getLong("random_state");
        plannedOutput = data.contains("planned_output") ? loadCountedItemStack(data.getCompound("planned_output"), registries) : ItemStack.EMPTY;
        pendingOutput = data.contains("pending_output") ? loadCountedItemStack(data.getCompound("pending_output"), registries) : ItemStack.EMPTY;
        validatedEntry = null;
        syncedStatus = Status.IDLE.ordinal();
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
    @Override public boolean mekanismMagicIsBusy() { return !planRecipe.isEmpty() || !pendingOutput.isEmpty(); }
    private enum Status { IDLE, NO_INPUT, NO_RECIPE, NO_FLUID, NO_ENERGY, OUTPUT_FULL, CANCELED, RECIPE_CHANGED, PAUSED, RUNNING, FINISHING }
}
