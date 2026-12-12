package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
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
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Shared server-side processing for all four universal machines. */
public class UniversalMagicMachineBlockEntity extends NativeMagicMachineBlockEntity
        implements EssenceResourceHost, UniversalMagicResourceHost, UniversalOrderHost {
    public static final int BASE_ENERGY_PER_TICK = 40;
    public static final long ENERGY_CAPACITY = 1_000_000L;
    public static final int SOURCE_CAPACITY = 200_000;
    public static final int MATRIX_PARALLEL = 8;
    public static final int CONTEXT_SLOT = CONTAINMENT_SLOT;
    public static final int FUEL_SLOT = SACRIFICE_SLOT;
    public static final int RETURN_SLOT = RITUAL_REMAINDER_SLOT;
    private static final ResourceLocation BONUS_RECIPE = ResourceLocation.fromNamespaceAndPath(
            "ars_nouveau", "imbuement_amethyst");
    private static final ResourceLocation SOURCE_GEM = ResourceLocation.fromNamespaceAndPath(
            "ars_nouveau", "source_gem");

    private int sourceStored;
    private final Map<ResourceLocation, Integer> storedMagic = new HashMap<>();
    private int missingCasings = -1;
    private Direction checkedFacing;
    private int batchSize = 1;
    // Only the exact amethyst to plain Source Gem recipe receives a yield bonus.
    private int yieldRemainder;
    private MachineRecipeResult cachedRecipe;
    private String cachedRecipeKey = "";
    private int[] ingredientCosts;
    private final ItemStack[] observedInputs = new ItemStack[UniversalMediaRef.END];
    private IInventorySlot returnSlot;
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private ItemStack requiredByproductSpace = ItemStack.EMPTY;
    private int retainedSlotMask;
    private boolean identifierMode;
    private boolean matchedTrade;
    private boolean matchedSpirit;
    private long spiritTradeNonce;
    private long spiritTradeSalt;
    private List<MachineRecipeResult> recipeChoices = List.of();
    private final UniversalRecipeSelection selection = new UniversalRecipeSelection();
    private ItemStack missingIngredient = ItemStack.EMPTY;
    private int clientRecipeChoiceCount;
    private int forgeTier = 1;
    private int previewForgeTier;
    private int clientRecipeOutputCount;
    private boolean clientTradePreview;
    private ItemStack clientRecipePreview = ItemStack.EMPTY;
    private WorkStatus workStatus = WorkStatus.IDLE;
    private long nextRecipeCheck;
    private long nextStructureCheck;
    private UniversalPaidTask paidTask;
    private final UniversalProcessResidues clibanoResidues = new UniversalProcessResidues();
    private CompoundTag portableFluids;
    private final UniversalFluidInventory fluids = new UniversalFluidInventory(this::acceptsFluid, this::fluidChanged);
    private final UniversalOrderState orders = new UniversalOrderState();
    private final List<ItemStack> pendingReturns = new ArrayList<>();
    private java.util.function.Predicate<ItemStack> lockInputs;
    private boolean clientPaid;
    private final int[] clientOccupied = new int[UniversalMediaRef.END];
    private long catalogRevision = -1;
    private boolean lastEnvironment;

    public enum WorkStatus {
        IDLE, RUNNING, NEEDS_POWER, NEEDS_SOURCE, OUTPUT_BLOCKED,
        INVALID_RECIPE, STRUCTURE_INCOMPLETE, REDSTONE_DISABLED, NEEDS_MAGIC, SELECT_RECIPE, LOCKED_RECIPE
    }

    public UniversalMagicMachineBlockEntity(BlockPos position, BlockState state) {
        this(UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get()
                .builtInRegistryHolder(), position, state);
    }

    protected UniversalMagicMachineBlockEntity(Holder<Block> block, BlockPos position, BlockState state) {
        super(block, position, state);
    }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        UniversalMachineProfile profile = getProfile();
        List<IInventorySlot> inputs = new ArrayList<>(profile.inputCount());
        for (int index = 0; index < profile.inputCount(); index++) {
            int x = profile.materialX(index);
            int y = profile.materialY(index);
            final int logical = index;
            InputInventorySlot input = registerLogicalSlot(helper, index, profile == UniversalMachineProfile.MATRIX
                    ? InputInventorySlot.at(listener, x, y)
                    : new UniversalMediaSlot(this::acceptsLockedIngredient, () -> occupied(logical), listener, x, y));
            inputs.add(input);
            if (index == 0) inputSlot = input;
            // Preserve the original item component slot order when adding matrix inputs.
            if (index == 1) {
                int outputX = profile.resultX();
                int outputY = profile.resultY();
                outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, outputX, outputY));
            }
        }
        List<IInventorySlot> extras = new ArrayList<>();
        List<IInventorySlot> outputs = new ArrayList<>();
        outputs.add(outputSlot);
        if (profile.hasRitualSlots()) {
            boolean ritual = profile == UniversalMachineProfile.RITUAL;
            registerLogicalSlot(helper, RITUAL_SLOT, ritual
                    ? new UniversalMediaSlot(stack -> UniversalRecipeBridge.isRitualSelector(stack) && acceptsLockedIngredient(stack),
                            () -> occupied(RITUAL_SLOT), listener, profile.panel().ritualMedium(0).x() + 1, profile.panel().ritualMedium(0).y() + 1)
                    : InputInventorySlot.at(UniversalRecipeBridge::isRitualSelector, listener, 118, 40));
            extras.add(registerLogicalSlot(helper, ACTIVATION_SLOT, ritual
                    ? new UniversalMediaSlot(stack -> UniversalRecipeBridge.isActivationItem(stack) && acceptsLockedIngredient(stack),
                            () -> occupied(ACTIVATION_SLOT), listener, profile.panel().ritualMedium(1).x() + 1, profile.panel().ritualMedium(1).y() + 1)
                    : InputInventorySlot.at(UniversalRecipeBridge::isActivationItem, listener, 141, 40)));
        }
        if (profile != UniversalMachineProfile.MATRIX) {
            var panel = profile.panel();
            containmentSlot = registerLogicalSlot(helper, CONTEXT_SLOT,
                    new UniversalMediaSlot(stack -> {
                        if (UniversalRepair.find(level, getProfile(), selection.lockId()).isPresent()) return false;
                        var recipe = selection.locked() ? UniversalProcessRecipe.find(level, selection.lockId()).orElse(null) : null;
                        return recipe != null && recipe.paidResolver() != null
                                ? UniversalIntake.acceptsMedium(level, getProfile(), selection.lockId(), stack)
                                : acceptsLockedIngredient(stack);
                    }, () -> occupied(CONTEXT_SLOT), listener,
                            panel.medium(0).x() + 1, panel.medium(0).y() + 1));
            extras.add(containmentSlot);
            if (profile != UniversalMachineProfile.CONVERSION) {
                extras.add(registerLogicalSlot(helper, FUEL_SLOT,
                        new UniversalMediaSlot(this::acceptsLockedIngredient, () -> occupied(FUEL_SLOT), listener, panel.ritualMedium(ritualFuelIndex(profile)).x() + 1, panel.ritualMedium(ritualFuelIndex(profile)).y() + 1)));
            }
            int returnX = profile.resultX();
            int returnY = profile.returnY();
            returnSlot = registerLogicalSlot(helper, RETURN_SLOT, OutputInventorySlot.at(listener, returnX, returnY));
            outputs.add(returnSlot);
            // These two inputs preceded the extra media and outputs in existing four-slot converters.
            if (profile == UniversalMachineProfile.CONVERSION) appendConversionInputs(helper, listener, inputs, 4);
            for (int i = 1; i < UniversalMediaRef.DEDICATED.length; i++) {
                final int slot = UniversalMediaRef.DEDICATED[i];
                extras.add(registerLogicalSlot(helper, slot, new UniversalMediaSlot(
                        stack -> UniversalIntake.acceptsMedium(level, getProfile(), selection.lockId(), stack),
                        () -> occupied(slot), listener, panel.medium(i).x() + 1, panel.medium(i).y() + 1)));
            }
            for (int i = 1; i < panel.outputColumns * panel.outputRows; i++) {
                if (i == 2) continue;
                var cell = panel.output(i);
                var slot = OutputInventorySlot.at(listener, cell.x() + 1, cell.y() + 1);
                helper.addSlot(slot);
                outputs.add(slot);
            }
            // Append new stock after every saved slot to preserve both world and item inventory indices.
            if (profile == UniversalMachineProfile.CONVERSION) appendConversionInputs(helper, listener, inputs, profile.stockSize());
        }
        if (profile == UniversalMachineProfile.MATRIX) {
            for (int lane = 1; lane < UniversalMagicMatrixBlockEntity.WORKSTATIONS; lane++) {
                outputs.add(registerLogicalSlot(helper, UniversalMagicMatrixBlockEntity.outputIndex(lane),
                        OutputInventorySlot.at(listener, 121 + lane % 2 * 20, 63 + lane / 2 * 20)));
            }
        }
        setupNativeItemIO(inputs, outputs, extras);
    }

    private void appendConversionInputs(InventorySlotHelper helper, IContentsListener listener, List<IInventorySlot> inputs, int end) {
        var profile = UniversalMachineProfile.CONVERSION;
        for (int index = inputs.size(); index < end; index++) {
            final int logical = index;
            inputs.add(registerLogicalSlot(helper, index, new UniversalMediaSlot(this::acceptsLockedIngredient,
                    () -> occupied(logical), listener, profile.materialX(index), profile.materialY(index))));
        }
    }

    private static int ritualFuelIndex(UniversalMachineProfile profile) {
        return profile == UniversalMachineProfile.RITUAL ? 2 : 0;
    }

    @Override protected int energySlotX() { return isMatrix() ? 12 : getProfile().panel().charger(getProfile()).x() + 1; }
    @Override protected int energySlotY() { return isMatrix() ? 46 : getProfile().panel().charger(getProfile()).y() + 1; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }

    public boolean hasPaidTask() { return level != null && level.isClientSide() ? clientPaid : paidTask != null; }

    public UniversalFluidInventory fluids() { return fluids; }
    @Override public UniversalMachineProfile orderProfile() { return getProfile(); }
    @Override public UniversalRecipeSelection orderSelection() { return selection; }
    @Override public String rejectedOrder() { return orders.rejection(); }
    @Override public void rejectOrder(ResourceLocation recipe, String product) { orders.reject(recipe, product); setChanged(); }
    @Override public boolean admitOrder(ResourceLocation id, ResourceLocation branch, List<ItemStack> items,
            List<net.neoforged.neoforge.fluids.FluidStack> liquids, Direction side) {
        if (isMatrix() || !(level instanceof ServerLevel server) || isRemoved() || hasPaidTask()) return false;
        var destination = mekanismMagicPatternInputs();
        if (!getInventorySlots(side).containsAll(destination)) return false;
        boolean accepted = UniversalOrderState.enter(this, server, id, branch, items, liquids, destination, fluidPort(side), fluids);
        if (accepted) { nextRecipeCheck = 0; setChanged(); }
        return accepted;
    }

    public Boolean admitExactOccultismOrder(List<ItemStack> items,
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> outputs, Direction side) {
        if (getProfile() != UniversalMachineProfile.RITUAL || !ModCompatibility.occultismLoaded()
                || !(level instanceof ServerLevel server) || isRemoved() || !server.getServer().isSameThread()) return null;
        var accepted = UniversalOccultismAdapter.admitExactOrder(this, server, side, items, outputs);
        if (Boolean.TRUE.equals(accepted)) {
            nextRecipeCheck = 0;
            setChanged();
        }
        return accepted;
    }

    public boolean lockFromCatalog(ResourceLocation id, ResourceLocation branch) {
        if (!(level instanceof ServerLevel) || isMatrix() || paidTask != null || hasAnyRecipeInput()
                || !UniversalIntake.catalogContains(level, getProfile(), id, branch)) return false;
        selection.lock(id, branch);
        lockInputs = null;
        nextRecipeCheck = 0;
        invalidateCapabilities();
        setChanged();
        return true;
    }
    public net.neoforged.neoforge.fluids.capability.IFluidHandler fluidPort(Direction side) {
        var slots = getInventorySlots(side);
        return fluids.port(slots.contains(inputSlot), slots.contains(outputSlot));
    }
    private void fluidChanged() { nextRecipeCheck = 0; setChanged(); }

    private boolean acceptsFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
        return !isMatrix() && level != null && UniversalIntake.validLock(level, selection)
                && UniversalIntake.acceptsFluid(level, getProfile(), selection.lockId(), stack);
    }

    public int occupied(int slot) {
        if (slot < 0 || slot >= clientOccupied.length) return 0;
        if (level != null && level.isClientSide()) return clientOccupied[slot];
        return paidTask == null ? 0 : paidTask.media().getOrDefault(slot, 0);
    }

    private boolean acceptsLockedIngredient(ItemStack stack) {
        if (selection == null || !selection.locked() || !(level instanceof ServerLevel)) return true;
        if (!UniversalIntake.validLock(level, selection)) return false;
        if (getProfile() == UniversalMachineProfile.RITUAL) {
            var recipe = UniversalProcessRecipe.find(level, selection.lockId()).orElse(null);
            if (recipe != null && recipe.profile() == getProfile() && recipe.paidResolver() == null && recipe.media().isEmpty()) {
                return recipe.items().stream().anyMatch(need -> need.ingredient().test(stack));
            }
        }
        if (lockInputs == null) lockInputs = UniversalIntake.itemFilter(level, getProfile(), selection.lockId());
        return lockInputs.test(stack);
    }

    public UniversalMachineProfile getProfile() { return UniversalMachineProfile.CONVERSION; }
    public final boolean isMatrix() { return getProfile() == UniversalMachineProfile.MATRIX; }
    public boolean isStructureFormed() { return !isMatrix() || missingCasings == 0; }
    public int getMissingCasings() { return missingCasings; }
    public WorkStatus getWorkStatus() { return workStatus; }
    public ItemStack getRecipePreview() {
        if (level != null && level.isClientSide()) return clientRecipePreview;
        if (paidTask != null) return paidTask.spiritTrade() ? ItemStack.EMPTY : paidTask.output().copyWithCount(
                Math.min(paidTask.output().getCount(), paidTask.output().getMaxStackSize()));
        return cachedRecipe == null || hidesSpiritResult() ? ItemStack.EMPTY
                : cachedRecipe.output().copyWithCount(Math.min(cachedRecipe.output().getCount(), cachedRecipe.output().getMaxStackSize()));
    }
    public int getSpeedMultiplier() { return isMatrix() ? 4 : 1; }
    public int getBatchSize() { return batchSize; }

    protected final void displayMatrixWork(MachineRecipeResult recipe, int ticks, int required, int batch) {
        cachedRecipe = recipe;
        progress = ticks;
        progressRequired = Math.max(1, required);
        batchSize = batch;
    }
    public int getSourceStored() { return sourceStored; }
    public int getSourceCapacity() { return SOURCE_CAPACITY; }
    public int getYieldRemainder() { return yieldRemainder; }
    public int getRetainedSlotMask() { return retainedSlotMask; }
    public int getForgeTier() { return forgeTier; }
    public int getPreviewForgeTier() { return previewForgeTier; }
    public int getRecipeOutputCount() {
        if (level != null && level.isClientSide()) return clientRecipeOutputCount;
        if (paidTask != null) return paidTask.spiritTrade() ? 0 : paidTask.output().getCount();
        return cachedRecipe == null || hidesSpiritResult() ? 0 : cachedRecipe.output().getCount();
    }
    public boolean isTradePreview() {
        if (level != null && level.isClientSide()) return clientTradePreview;
        if (paidTask != null) return paidTask.spiritTrade();
        return cachedRecipe != null && hidesSpiritResult();
    }
    public int getRecipeChoiceCount() {
        return level != null && level.isClientSide() ? clientRecipeChoiceCount : recipeChoices.size();
    }

    @Override
    public ResourceLocation getAuraResource() {
        return storedMagic.keySet().stream().filter(UniversalMagicResources::isAura)
                .filter(this::providesResource).min(ResourceLocation::compareTo).orElse(null);
    }

    @Override
    public boolean acceptsResource(ResourceLocation resource) {
        return !isRemoved() && UniversalMagicResources.COMMON.equals(resource);
    }

    @Override
    public boolean providesResource(ResourceLocation resource) {
        // Earlier builds could store native inputs. Expose only their remaining stock for recovery.
        return !isRemoved() && resource != null && !UniversalMagicResources.COMMON.equals(resource)
                && getResource(resource) > 0;
    }

    public int getResource(ResourceLocation resource) {
        return UniversalMagicResources.SOURCE.equals(resource) ? sourceStored : storedMagic.getOrDefault(resource, 0);
    }

    public int getResourceCapacity(ResourceLocation resource) {
        return Math.max(getResource(resource), UniversalMagicResources.capacity(resource));
    }

    @Override
    public int getStoredEssence(int channel) {
        return EssenceResources.validChannel(channel) ? getResource(EssenceResources.IDS.get(channel)) : 0;
    }

    @Override
    public int getEssenceCapacity(int channel) {
        return EssenceResources.validChannel(channel) ? getResourceCapacity(EssenceResources.IDS.get(channel)) : 0;
    }

    @Override
    public int insertEssence(int channel, int requested, Action action) {
        return 0;
    }

    @Override
    public int extractEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel)
                ? extractResource(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }

    @Override
    public boolean canOutputEssence(int channel) {
        return EssenceResources.validChannel(channel) && providesResource(EssenceResources.IDS.get(channel));
    }

    @Override
    public int refundExtractedEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel)
                ? addResource(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }

    public int insertResource(ResourceLocation resource, int amount, boolean simulate) {
        return acceptsResource(resource) ? addResource(resource, amount, simulate) : 0;
    }

    public int extractResource(ResourceLocation resource, int amount, boolean simulate) {
        return providesResource(resource) ? removeResource(resource, amount, simulate) : 0;
    }

    public int refundExtractedResource(ResourceLocation resource, int amount) {
        return addResource(resource, amount, false);
    }

    private int addResource(ResourceLocation resource, int amount, boolean simulate) {
        int stored = getResource(resource);
        int accepted = Math.max(0, Math.min(amount, getResourceCapacity(resource) - stored));
        if (!simulate && accepted > 0) setResource(resource, stored + accepted);
        return accepted;
    }

    private int removeResource(ResourceLocation resource, int amount, boolean simulate) {
        int stored = getResource(resource);
        int extracted = Math.max(0, Math.min(amount, stored));
        if (!simulate && extracted > 0) setResource(resource, stored - extracted);
        return extracted;
    }

    private void setResource(ResourceLocation resource, int amount) {
        if (UniversalMagicResources.SOURCE.equals(resource)) sourceStored = amount;
        else if (amount > 0) storedMagic.put(resource, amount);
        else storedMagic.remove(resource);
        setChanged();
    }

    public boolean handleRecipeButton(int buttonId) {
        if (!(level instanceof ServerLevel) || isRemoved()) return false;
        if (buttonId == UniversalMagicRecipeControls.CANCEL_BUTTON) return cancelPaidTask();
        if (buttonId < UniversalRecipeSelection.BUTTON_BASE) return false;
        int code = buttonId - UniversalRecipeSelection.BUTTON_BASE;
        if ((code % 64) / 2 != 0) return false;
        boolean lock = (code & 1) != 0;
        var stock = snapshot();
        var choices = findChoices(stock);
        if (!choices.isEmpty() || !lock) selection.show(choices);
        if (!selection.chooseOperation(level, getProfile(), code / 64, lock)) return false;
        lockInputs = null;
        invalidateCapabilities();
        if (paidTask == null) clearJob();
        nextRecipeCheck = 0;
        setChanged();
        return true;
    }

    @Override
    protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) {
        return selectRecipe(inventory, findChoices(inventory));
    }

    private List<MachineRecipeResult> findChoices(ItemStackHandler inventory) {
        long seed = 0L;
        if (getProfile() == UniversalMachineProfile.CONVERSION && ModCompatibility.occultismLoaded()
                && UniversalOccultismAdapter.hasSpirit(inventory)) {
            if (spiritTradeSalt == 0L) {
                spiritTradeSalt = OccultismRecipeBridge.createSpiritTradeSalt();
                setChanged();
            }
            seed = spiritTradeSalt ^ Long.rotateLeft(spiritTradeNonce, 29);
        }
        var match = EarlyMagicProcessing.find(level, inventory, getProfile(), seed, forgeTier,
                getProfile() == UniversalMachineProfile.RITUAL && ignoresMagicEnvironment(), selection, activeRecipe, identifierMode,
                getResource(UniversalMagicResources.COMMON), fluids);
        matchedTrade = match.hiddenTrade();
        matchedSpirit = match.qualifiedSpirit();
        return match.alternatives();
    }

    private Optional<MachineRecipeResult> selectRecipe(ItemStackHandler inventory, List<MachineRecipeResult> choices) {
        selection.show(choices, hidesSpiritResult());
        if (!UniversalIntake.validLock(level, selection)) return Optional.empty();
        if (UniversalIntake.hasExactRequest(inventory, getProfile())) {
            return choices.stream().filter(recipe -> selection.accepts(recipe.id())).findFirst();
        }
        var explicit = selection.explicitChoice();
        if (explicit != null) return choices.stream().filter(recipe -> explicit.equals(recipe.id())).findFirst();
        if (choices.size() != 1) return Optional.empty();
        var only = choices.getFirst();
        return !matchedSpirit && UniversalIntake.prefix(level, getProfile(), inventory, only) ? Optional.empty() : Optional.of(only);
    }

    public UniversalRecipeSelection recipeSelection() { return selection; }
    public ItemStack missingIngredient() { return missingIngredient; }

    protected final void installSetupItems() {
        for (int i = 0; i < getProfile().inputCount(); i++) {
            var source = getLogicalSlot(i);
            if (source.isEmpty()) continue;
            var extra = getLogicalSlot(FUEL_SLOT);
            boolean contextFree = containmentSlot == null || containmentSlot.isEmpty();
            boolean auxiliaryFree = extra != null && extra.isEmpty();
            int role = isMatrix() ? UniversalRecipeBridge.retainedRole(level, getProfile(), source.getStack(), contextFree, auxiliaryFree)
                    : EarlyMagicSource.setupSlot(level, getProfile(), source.getStack(), contextFree, auxiliaryFree);
            var slot = role < 0 ? null : getLogicalSlot(role);
            if (slot != null && slot.isEmpty() && slot.isItemValid(source.getStack())) {
                slot.setStack(source.getStack().copy());
                source.setStack(ItemStack.EMPTY);
            }
        }
    }

    private boolean hidesSpiritResult() {
        return matchedTrade;
    }

    @Override
    protected boolean hasAnyRecipeInput() {
        if (fluids != null && !isMatrix() && fluids.hasInput()) return true;
        if (super.hasAnyRecipeInput()) return true;
        if (!getProfile().hasRitualSlots()) return false;
        IInventorySlot selector = getLogicalSlot(RITUAL_SLOT);
        IInventorySlot activation = getLogicalSlot(ACTIVATION_SLOT);
        IInventorySlot sacrifice = getLogicalSlot(SACRIFICE_SLOT);
        if (getProfile() == UniversalMachineProfile.RITUAL && ignoresMagicEnvironment()
                && ((activation != null && !activation.isEmpty()) || (sacrifice != null && !sacrifice.isEmpty()))) {
            return true;
        }
        return selector != null && !selector.isEmpty() && ((activation != null && !activation.isEmpty())
                || (sacrifice != null && !sacrifice.isEmpty()));
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        selection.track(container);
        if (!isMatrix()) orders.track(container);
        container.track(SyncableBoolean.create(this::hasPaidTask, value -> clientPaid = value));
        if (!isMatrix()) fluids.track(container);
        for (int slot = 0; slot < clientOccupied.length; slot++) {
            final int index = slot;
            container.track(SyncableInt.create(() -> occupied(index), value -> clientOccupied[index] = value));
        }
        container.track(SyncableItemStack.create(() -> missingIngredient, value -> missingIngredient = value));
        container.track(SyncableInt.create(this::getSourceStored,
                value -> sourceStored = Math.clamp(value, 0, SOURCE_CAPACITY)));
        container.track(SyncableInt.create(this::getBatchSize,
                value -> batchSize = Math.clamp(value, 0, MATRIX_PARALLEL * UniversalMagicMatrixBlockEntity.WORKSTATIONS)));
        container.track(SyncableInt.create(this::getMissingCasings, value -> missingCasings = value));
        container.track(SyncableInt.create(() -> workStatus.ordinal(),
                value -> workStatus = WorkStatus.values()[Math.clamp(value, 0, WorkStatus.values().length - 1)]));
        container.track(SyncableItemStack.create(this::getRecipePreview, value -> clientRecipePreview = value));
        container.track(SyncableInt.create(() -> getResource(UniversalMagicResources.COMMON),
                value -> storedMagic.put(UniversalMagicResources.COMMON, value)));
        container.track(SyncableInt.create(this::getRetainedSlotMask, value -> retainedSlotMask = value));
        container.track(SyncableInt.create(this::getRecipeChoiceCount, value -> clientRecipeChoiceCount = value));
        container.track(SyncableInt.create(this::getForgeTier, value -> forgeTier = Math.clamp(value, 1, 5)));
        container.track(SyncableInt.create(this::getPreviewForgeTier, value -> previewForgeTier = value));
        container.track(SyncableInt.create(this::getRecipeOutputCount, value -> clientRecipeOutputCount = value));
        container.track(SyncableBoolean.create(this::isTradePreview, value -> clientTradePreview = value));
    }

    @Override
    protected boolean onUpdateServer() {
        boolean changed = flushPendingOutputs();
        changed |= nativeBaseUpdate();
        clearNativeRecipeWarnings();
        if (level == null || level.isClientSide()) return finishServerUpdate(changed, false);
        if (!isMatrix()) {
            changed |= fluids.flush(this);
            long revision = UniversalIntake.generation();
            selection.refreshLockedPreview(level, getProfile(), revision);
            if (revision != catalogRevision) {
                catalogRevision = revision;
                lockInputs = null;
                nextRecipeCheck = 0;
            }
        }
        long now = level.getGameTime();
        if (isMatrix() && (now >= nextStructureCheck || checkedFacing != getDirection())) {
            checkStructure(now);
        }
        if (!isStructureFormed()) return finishWork(changed, WorkStatus.STRUCTURE_INCOMPLETE);
        if (!canFunction()) return finishWork(changed, WorkStatus.REDSTONE_DISABLED);
        return tickProcessing(changed, now);
    }

    protected boolean tickProcessing(boolean changed, long now) {
        boolean environment = ignoresMagicEnvironment();
        if (environment != lastEnvironment) {
            lastEnvironment = environment;
            lockInputs = null;
            nextRecipeCheck = 0;
        }
        if (paidTask != null) {
            if (nextRecipeCheck == 0 || recipeInputsChanged()) {
                var stock = snapshot();
                var options = findChoices(stock);
                if (!options.isEmpty()) selection.show(options, hidesSpiritResult());
                nextRecipeCheck = now + 20;
            }
            return advancePaidTask(changed);
        }
        if (!pendingOutput.isEmpty() || !pendingReturns.isEmpty() || fluids.blocked()) return finishWork(changed, WorkStatus.OUTPUT_BLOCKED);
        if (!hasAnyRecipeInput()) {
            changed |= selection.clearExactOrder();
            cachedRecipe = null;
            recipeChoices = List.of();
            selection.clearCandidates();
            missingIngredient = ItemStack.EMPTY;
            retainedSlotMask = 0;
            previewForgeTier = 0;
            nextRecipeCheck = 0;
            return finishWork(clearJob() || changed, WorkStatus.IDLE);
        }

        if (nextRecipeCheck == 0 || recipeInputsChanged()) {
            installSetupItems();
            ItemStackHandler inventory = snapshot();
            recipeChoices = findChoices(inventory);
            cachedRecipe = selectRecipe(inventory, recipeChoices).orElse(null);
            ingredientCosts = cachedRecipe == null ? null : ingredientCosts(cachedRecipe);
            missingIngredient = recipeChoices.isEmpty() && getProfile() == UniversalMachineProfile.RITUAL && ModCompatibility.occultismLoaded()
                    ? OccultismRecipeBridge.missingUniversalActivator(level, inventory, ignoresMagicEnvironment()) : ItemStack.EMPTY;
            retainedSlotMask = retainedMask(inventory, cachedRecipe);
            previewForgeTier = forgeUpgrade(cachedRecipe);
            requiredByproductSpace = cachedRecipe == null || returnSlot == null ? ItemStack.EMPTY
                    : EarlyMagicSource.returnedItem(level, getProfile(), inventory, cachedRecipe, true);
            cachedRecipeKey = cachedRecipe == null ? "" : recipeKey(cachedRecipe);
            nextRecipeCheck = now + 20;
        }
        if (cachedRecipe == null && (selection.locked() || !recipeChoices.isEmpty())) {
            return finishWork(clearJob() || changed, selection.locked() ? WorkStatus.LOCKED_RECIPE : WorkStatus.SELECT_RECIPE);
        }
        if (cachedRecipe == null || ingredientCosts == null || !hasInputs(1)) {
            setInputDoesntProduceOutputWarning(true);
            return finishWork(clearJob() || changed, WorkStatus.INVALID_RECIPE);
        }
        var recipe = cachedRecipe;
        if (!canPay(recipe, 1)) return finishWork(changed, WorkStatus.NEEDS_MAGIC);
        var declared = UniversalProcessRecipe.find(level, recipe.id()).orElse(null);
        var resolver = declared == null ? null : declared.paidResolver();
        if (resolver != null && !resolver.hasFixedPrimaryResult() ? !outputSlot.isEmpty() || returnSlot == null || !returnSlot.isEmpty()
                : !hasOutputSpace(outputSlot, recipe.output(), recipe.output().getCount(), true)
                    || !hasOutputSpace(returnSlot, requiredByproductSpace, requiredByproductSpace.getCount(), false)) {
            return finishWork(changed, WorkStatus.OUTPUT_BLOCKED);
        }
        long usage = energyUsagePerTick(recipe);
        if (!hasEnergyForRecipe(recipe, usage)) {
            setNotEnoughEnergyWarning(true);
            return finishWork(changed, WorkStatus.NEEDS_POWER);
        }

        ItemStackHandler inventory = snapshot();
        int[] debit = ingredientCosts.clone();
        ItemStack byproduct = returnSlot == null ? ItemStack.EMPTY : EarlyMagicSource.returnedItem(level, getProfile(), inventory, recipe, false);
        int special = recipe.specialInputSlot();
        if (special >= 0) {
            ItemStack before = inventory.getStackInSlot(special).copy();
            ItemStack oldReturn = inventory.getStackInSlot(RETURN_SLOT).copy();
            if (!recipe.matchesSpecialInput(before) || !recipe.consumeSpecialInput(inventory)) {
                return finishWork(changed, WorkStatus.OUTPUT_BLOCKED);
            }
            ItemStack after = inventory.getStackInSlot(special);
            int count = before.getCount() - after.getCount();
            if (count <= 0 || !after.isEmpty() && !ItemStack.isSameItemSameComponents(before, after)) {
                return finishWork(changed, WorkStatus.INVALID_RECIPE);
            }
            debit[special] += count;
            ItemStack result = inventory.getStackInSlot(RETURN_SLOT);
            byproduct = result.copyWithCount(Math.max(0, result.getCount() - oldReturn.getCount()));
        }
        var media = declared == null ? UniversalIntake.occupiedMedia(level, getProfile(), inventory, recipe, debit)
                : UniversalIntake.reserveProcessMedia(declared, inventory, debit, this::occupied);
        if (media == null) return finishWork(changed, WorkStatus.INVALID_RECIPE);
        var outcome = new UniversalPaidOutcome(recipe.output(), byproduct, recipe.duration(), List.of());
        if (resolver != null) {
            if (!(level instanceof ServerLevel server)) return finishWork(changed, WorkStatus.INVALID_RECIPE);
            if (!UniversalOrderState.verifyPatternProduct(selection, resolver, server, inventory, recipe.inputs()))
                return finishWork(changed, WorkStatus.INVALID_RECIPE);
            outcome = resolver.resolve(server, inventory, recipe.inputs(), media, fluids).orElse(null);
            if (outcome == null || !outcome.matchesReservation(inventory, media) || isRemoved()
                    || level != server || server.getBlockEntity(worldPosition) != this || !canPay(recipe, 1)
                    || !UniversalPaidOutcome.unchanged(inventory, debit, this::getLogicalSlot, media, this::getLogicalSlot)) {
                return finishWork(changed, WorkStatus.INVALID_RECIPE);
            }
        }
        if (!selection.matchesExactOutput(outcome.output(), level.registryAccess()))
            return finishWork(changed, WorkStatus.INVALID_RECIPE);
        var liquid = fluids.debit(declared, level.random, outcome.fluidPlan());
        if (liquid == null) return finishWork(changed, WorkStatus.INVALID_RECIPE);
        int fee = (int) UniversalMagicResources.commonCost(recipe.resourceCosts(), 1);
        var items = UniversalPaidTask.debit(debit, this::getLogicalSlot);
        if (items == null) {
            fluids.settle(liquid, true);
            return finishWork(changed, WorkStatus.INVALID_RECIPE);
        }
        removeResource(UniversalMagicResources.COMMON, fee, false);
        int ticks = Math.max(1, MekanismUtils.getTicks(this, outcome.duration()));
        paidTask = new UniversalPaidTask(recipe.id(), ticks, usage, fee, items, media,
                outcome.output(), outcome.byproduct(), forgeUpgrade(recipe), hidesSpiritResult(), liquid, outcome.mediaChanges(), outcome.residue(), outcome.experience());
        if (!activeRecipe.equals(cachedRecipeKey)) progress = 0;
        activeRecipe = cachedRecipeKey;
        selection.operationStarted(recipe.id());
        setChanged();
        return advancePaidTask(true);
    }

    private boolean advancePaidTask(boolean changed) {
        UniversalPaidTask task = paidTask;
        progressRequired = task.ticks();
        if (!task.matchesMedia(this::getLogicalSlot)) return finishWork(changed, WorkStatus.INVALID_RECIPE);
        if (!payProcessingTick(task.energyPerTick())) return finishWork(changed, WorkStatus.NEEDS_POWER);
        if (++progress >= progressRequired) {
            paidTask = null;
            pendingOutput = task.output();
            if (!task.byproduct().isEmpty()) pendingReturns.add(task.byproduct());
            var combined = clibanoResidues.settle(task.residue());
            if (!combined.isEmpty()) pendingReturns.add(combined);
            pendingReturns.addAll(clibanoResidues.settleExperience(task.experience()));
            task.settleMedia(this::getLogicalSlot);
            fluids.settle(task.fluid(), false);
            if (task.upgradeTier() > forgeTier) {
                forgeTier = task.upgradeTier();
                previewForgeTier = 0;
                invalidateCapabilities();
            }
            if (task.spiritTrade()) spiritTradeNonce = spiritTradeNonce == Long.MAX_VALUE ? 0 : spiritTradeNonce + 1;
            clearJob();
            nextRecipeCheck = 0;
            flushPendingOutputs();
        }
        setChanged();
        return finishWork(true, WorkStatus.RUNNING);
    }

    private boolean cancelPaidTask() {
        if (paidTask == null) return false;
        var task = paidTask;
        paidTask = null;
        fluids.settle(task.fluid(), true);
        pendingReturns.addAll(task.paidItems());
        setResource(UniversalMagicResources.COMMON, getResource(UniversalMagicResources.COMMON) + task.magic());
        clearJob();
        nextRecipeCheck = 0;
        // Redstone is irrelevant to returning paid stock. Derive the current
        // status next tick once the return queue has had a chance to drain.
        workStatus = WorkStatus.IDLE;
        flushPendingOutputs();
        setChanged();
        return true;
    }

    private boolean payProcessingTick(long usage) {
        long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid == usage) return true;
        refundProcessingEnergy(paid);
        setNotEnoughEnergyWarning(true);
        return false;
    }

    protected final boolean finishWork(boolean changed, WorkStatus status) {
        workStatus = status;
        return finishServerUpdate(changed, status == WorkStatus.RUNNING);
    }

    protected final void checkStructure(long now) {
        checkedFacing = getDirection();
        missingCasings = UniversalMatrixStructure.missingCasings(level, worldPosition, checkedFacing);
        nextStructureCheck = now + 20;
    }

    protected final boolean recipeInputsChanged() {
        for (int slot = 0; slot < observedInputs.length; slot++) {
            IInventorySlot live = getLogicalSlot(slot);
            if (slot != OUTPUT_SLOT && live != null
                    && (observedInputs[slot] == null || !ItemStack.matches(live.getStack(), observedInputs[slot]))) {
                return true;
            }
        }
        return false;
    }

    protected final ItemStackHandler snapshot() {
        ItemStackHandler inventory = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
        for (int slot = 0; slot < observedInputs.length; slot++) {
            IInventorySlot live = getLogicalSlot(slot);
            if (live != null) {
                ItemStack stack = live.getStack().copy();
                inventory.setStackInSlot(slot, stack);
                if (slot != OUTPUT_SLOT) observedInputs[slot] = stack.copy();
            }
        }
        if (returnSlot != null) inventory.setStackInSlot(RETURN_SLOT, returnSlot.getStack().copy());
        return inventory;
    }

    private static int retainedMask(ItemStackHandler inventory, MachineRecipeResult recipe) {
        if (recipe == null) return 0;
        int used = 1 << OUTPUT_SLOT;
        if (recipe.activationSlot() >= 0) used |= 1 << recipe.activationSlot();
        if (recipe.specialInputSlot() >= 0) used |= 1 << recipe.specialInputSlot();
        for (InputUse input : recipe.inputs()) used |= 1 << input.slot();
        int retained = 0;
        for (int slot = 0; slot <= SACRIFICE_SLOT; slot++) {
            if ((used & (1 << slot)) == 0 && !inventory.getStackInSlot(slot).isEmpty()) {
                retained |= 1 << slot;
            }
        }
        return retained;
    }

    private boolean canPay(MachineRecipeResult recipe, int count) {
        return UniversalMagicResources.commonCost(recipe.resourceCosts(), count) <= getResource(UniversalMagicResources.COMMON);
    }

    private int forgeUpgrade(MachineRecipeResult recipe) {
        if (recipe == null || !recipe.output().isEmpty() || getProfile() != UniversalMachineProfile.ASSEMBLY
                || !ModCompatibility.forbiddenArcanusIntegrationEnabled()) return 0;
        int target = UniversalForbiddenForgeAdapter.targetTier(level, recipe.id());
        return target == forgeTier + 1 && target <= 5 ? target : 0;
    }

    protected final int[] ingredientCosts(MachineRecipeResult recipe) {
        int upgrade = forgeUpgrade(recipe);
        boolean fluidWork = !isMatrix() && UniversalProcessRecipe.find(level, recipe.id()).isPresent();
        if ((recipe.output().isEmpty() && upgrade == 0 && !fluidWork)
                || (recipe.specialInputSlot() >= 0
                    && (getProfile() != UniversalMachineProfile.RITUAL || (recipe.specialInputSlot() != SACRIFICE_SLOT
                    && recipe.specialInputSlot() >= getProfile().inputCount())))
                || recipe.completion() != RecipeCompletion.NONE
                || (recipe.inputs().isEmpty() && recipe.activationSlot() < 0 && recipe.specialInputSlot() < 0
                    && !fluidWork && (upgrade == 0 || recipe.resourceCosts().isEmpty()))
                || UniversalMagicResources.commonCost(recipe.resourceCosts(), 1) == Long.MAX_VALUE) {
            return null;
        }
        int[] costs = EarlyMagicProcessing.ingredientCosts(recipe, getProfile().stockSize(), SACRIFICE_SLOT + 1);
        if (costs == null) return null;
        if (recipe.activationSlot() >= 0) {
            if (recipe.activationSlot() != ACTIVATION_SLOT || !getProfile().hasRitualSlots()) return null;
            costs[ACTIVATION_SLOT] = 1;
        }
        return costs;
    }

    private boolean hasInputs(int count) {
        for (int slot = 0; slot < ingredientCosts.length; slot++) {
            if (ingredientCosts[slot] > 0 && (long) ingredientCosts[slot] * count > getLogicalSlot(slot).getCount()) {
                return false;
            }
        }
        return true;
    }

    protected final long outputCount(MachineRecipeResult recipe, int count, boolean yieldBonus) {
        return (long) recipe.output().getCount() * count + (yieldBonus ? (yieldRemainder + count) / 4 : 0);
    }

    protected static boolean hasOutputSpace(IInventorySlot slot, ItemStack result, long count, boolean overflow) {
        if (result.isEmpty()) return true;
        if (slot == null) return false;
        ItemStack present = slot.getStack();
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, result)) return false;
        int limit = Math.min(result.getMaxStackSize(), slot.getLimit(result));
        int free = limit - present.getCount();
        return count <= free || (overflow && count > limit && free > 0);
    }

    private static ItemStack putOutput(IInventorySlot slot, ItemStack result) {
        if (result.isEmpty() || slot == null) return result;
        ItemStack present = slot.getStack();
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, result)) return result;
        int limit = Math.min(result.getMaxStackSize(), slot.getLimit(result));
        int accepted = Math.min(result.getCount(), Math.max(0, limit - present.getCount()));
        if (accepted == 0) return result;
        slot.setStack(result.copyWithCount(present.getCount() + accepted));
        return result.copyWithCount(result.getCount() - accepted);
    }

    private boolean flushPendingOutputs() {
        boolean changed = false;
        if (!pendingOutput.isEmpty()) {
            ItemStack rest = putOutput(outputSlot, pendingOutput);
            if (!isMatrix()) for (var extra : mekanismMagicPatternOutputs()) {
                if (extra != outputSlot && extra != returnSlot && !rest.isEmpty()) rest = putOutput(extra, rest);
            }
            changed = rest.getCount() != pendingOutput.getCount();
            pendingOutput = rest;
        }
        for (var iterator = pendingReturns.listIterator(); iterator.hasNext();) {
            ItemStack paid = iterator.next();
            ItemStack rest = putOutput(returnSlot, paid);
            changed |= paid.getCount() != rest.getCount();
            if (rest.isEmpty()) iterator.remove();
            else iterator.set(rest);
        }
        return changed;
    }

    protected final void commit(MachineRecipeResult recipe, boolean yieldBonus, ItemStackHandler inventory, ItemStack bonus,
            int batchSize, int[] ingredientCosts, IInventorySlot destination) {
        int upgrade = forgeUpgrade(recipe);
        // The recipe and all counts have been validated on this server tick.
        int commonCost = (int) UniversalMagicResources.commonCost(recipe.resourceCosts(), batchSize);
        removeResource(UniversalMagicResources.COMMON, commonCost, false);
        for (int slot = 0; slot < ingredientCosts.length; slot++) {
            if (ingredientCosts[slot] == 0) continue;
            IInventorySlot input = getLogicalSlot(slot);
            input.setStack(input.getStack().copyWithCount(input.getCount() - ingredientCosts[slot] * batchSize));
        }
        if (recipe.specialInputSlot() >= 0) {
            getLogicalSlot(recipe.specialInputSlot()).setStack(inventory.getStackInSlot(recipe.specialInputSlot()).copy());
            returnSlot.setStack(inventory.getStackInSlot(RETURN_SLOT).copy());
        }
        pendingOutput = putOutput(destination, recipe.output().copyWithCount((int) outputCount(recipe, batchSize, yieldBonus)));
        putOutput(returnSlot, bonus);
        if (upgrade > 0) {
            forgeTier = upgrade;
            previewForgeTier = 0;
            invalidateCapabilities();
        }
        if (yieldBonus) yieldRemainder = (yieldRemainder + batchSize) % 4;
        if (hidesSpiritResult()) {
            spiritTradeNonce = spiritTradeNonce == Long.MAX_VALUE ? 0L : spiritTradeNonce + 1L;
        }
        clearJob();
        nextRecipeCheck = 0;
        onRecipeFinished(recipe);
    }

    protected final boolean hasSafeYieldBonus(MachineRecipeResult recipe) {
        if (!isMatrix() || !BONUS_RECIPE.equals(recipe.id()) || recipe.inputs().size() != 1
                || recipe.output().getCount() != 1 || recipe.resourceCosts().size() != 1
                || recipe.resourceCost(UniversalRecipeBridge.SOURCE_RESOURCE) != 500) return false;
        InputUse input = recipe.inputs().getFirst();
        if (input.slot() >= getProfile().inputCount() || input.count() != 1
                || !getLogicalSlot(input.slot()).getStack().is(Items.AMETHYST_SHARD)) return false;
        return ItemStack.isSameItemSameComponents(recipe.output(), new ItemStack(BuiltInRegistries.ITEM.get(SOURCE_GEM)));
    }

    protected final String recipeKey(MachineRecipeResult recipe) {
        return EarlyMagicProcessing.key(recipe, level.registryAccess());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!isMatrix() && level != null) builder.set(UniversalMachineRegistries.FLUIDS_COMPONENT,
                net.minecraft.world.item.component.CustomData.of(fluids.save(level.registryAccess(), List.of())));
        CompoundTag choices = selection.save();
        if (!choices.isEmpty()) builder.set(UniversalMachineRegistries.SELECTION_COMPONENT,
                net.minecraft.world.item.component.CustomData.of(choices));
        builder.set(UniversalMachineRegistries.SOURCE_COMPONENT, sourceStored);
        builder.set(UniversalMachineRegistries.YIELD_REMAINDER_COMPONENT, yieldRemainder);
        if (!storedMagic.isEmpty()) builder.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(storedMagic));
        if (forgeTier > 1) builder.set(UniversalMachineRegistries.FORGE_TIER_COMPONENT, forgeTier);
        var residues = clibanoResidues.save();
        if (!residues.isEmpty()) builder.set(UniversalMachineRegistries.CLIBANO_RESIDUES_COMPONENT,
                net.minecraft.world.item.component.CustomData.of(residues));
        if (!pendingOutput.isEmpty()) {
            builder.set(UniversalMachineRegistries.PENDING_OUTPUT_COMPONENT, new UniversalPendingOutput(pendingOutput));
        }
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        var fluidData = input.get(UniversalMachineRegistries.FLUIDS_COMPONENT);
        portableFluids = fluidData == null ? null : fluidData.copyTag();
        if (level != null) onNativeMachineLoaded();
        clibanoResidues.load(input.getOrDefault(UniversalMachineRegistries.CLIBANO_RESIDUES_COMPONENT,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag());
        var choices = input.get(UniversalMachineRegistries.SELECTION_COMPONENT);
        selection.load(choices == null ? new CompoundTag() : choices.copyTag());
        lockInputs = null;
        sourceStored = Math.clamp(input.getOrDefault(UniversalMachineRegistries.SOURCE_COMPONENT, 0),
                0, SOURCE_CAPACITY);
        yieldRemainder = Math.clamp(input.getOrDefault(UniversalMachineRegistries.YIELD_REMAINDER_COMPONENT, 0),
                0, 3);
        storedMagic.clear();
        Map<ResourceLocation, Integer> bank = input.getOrDefault(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.of());
        bank.forEach(this::readResource);
        if (getProfile() == UniversalMachineProfile.ASSEMBLY) {
            forgeTier = Math.clamp(input.getOrDefault(UniversalMachineRegistries.FORGE_TIER_COMPONENT, 1), 1, 5);
        }
        UniversalPendingOutput paid = input.get(UniversalMachineRegistries.PENDING_OUTPUT_COMPONENT);
        if (paid != null) pendingOutput = paid.stack();
    }

    /** Called only for the single normal machine drop. Its snapshot and physical items follow separate routes. */
    public List<ItemStack> recoverNormalDrop(ItemStack portable) {
        var recovered = new ArrayList<ItemStack>();
        for (IInventorySlot slot : getInventorySlots(null)) {
            if (!slot.isEmpty()) recovered.add(slot.getStack().copy());
        }
        portable.remove(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get());
        portable.remove(UniversalMachineRegistries.PENDING_OUTPUT_COMPONENT);
        portable.set(UniversalMachineRegistries.FLUIDS_COMPONENT, net.minecraft.world.item.component.CustomData.of(
                fluids.save(level.registryAccess(), paidTask == null ? List.of() : paidTask.fluid().paid())));
        if (!pendingOutput.isEmpty()) recovered.add(pendingOutput.copy());
        pendingReturns.stream().map(ItemStack::copy).forEach(recovered::add);
        if (paidTask != null) {
            paidTask.paidItems().stream().map(ItemStack::copy).forEach(recovered::add);
            if (paidTask.magic() > 0) {
                var remaining = new HashMap<>(storedMagic);
                remaining.merge(UniversalMagicResources.COMMON, paidTask.magic(), Math::addExact);
                portable.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(remaining));
            }
        }
        return recovered;
    }

    @Override
    protected void onNativeMachineLoaded() {
        if (portableFluids != null && level != null) {
            fluids.load(portableFluids, level.registryAccess());
            portableFluids = null;
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("universal_source");
        tag.remove("universal_yield_remainder");
        tag.remove("universal_magic_bank");
        tag.remove("universal_forge_tier");
        tag.remove("universal_pending_output");
        tag.remove("universal_selection");
        tag.remove("universal_paid_task");
        tag.remove("universal_returns");
        tag.remove(UniversalProcessResidues.TAG);
        if (!isMatrix()) tag.remove("universal_fluids");
    }

    private boolean clearJob() {
        boolean changed = progress != 0 || !activeRecipe.isEmpty();
        progress = 0;
        activeRecipe = "";
        batchSize = 1;
        return changed;
    }

    @Override
    public mekanism.common.upgrade.IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        var base = super.getUpgradeData(registries);
        UniversalMachineProfile profile = getProfile();
        if (profile != UniversalMachineProfile.CONVERSION && profile != UniversalMachineProfile.ASSEMBLY) return base;
        List<ItemStack> inputs = new ArrayList<>(profile.inputCount());
        for (int slot = 0; slot < profile.inputCount(); slot++) inputs.add(upgradeStack(slot));
        var lane = new UniversalFactoryBlockEntity.LaneState(inputs, upgradeStack(OUTPUT_SLOT), upgradeStack(RETURN_SLOT),
                pendingOutput.copy(), progress, activeRecipe, spiritTradeNonce, spiritTradeSalt, selection.save(), paidTask, pendingReturns);
        Map<ResourceLocation, Integer> balances = new HashMap<>(storedMagic);
        if (sourceStored > 0) balances.put(UniversalMagicResources.SOURCE, sourceStored);
        var state = new UniversalFactoryBlockEntity.FactoryState(List.of(lane), upgradeStack(CONTEXT_SLOT), upgradeStack(FUEL_SLOT),
                balances, forgeTier, identifierMode, energyContainer.getEnergy(), selection.save(), fluids.save(registries, List.of()),
                java.util.stream.IntStream.range(getProfile().inputCount(), getProfile().stockSize()).mapToObj(this::upgradeStack).toList(),
                mekanismMagicPatternOutputs().stream().filter(slot -> slot != outputSlot && slot != returnSlot).map(IInventorySlot::getStack).toList(),
                java.util.stream.IntStream.range(UniversalMediaRef.FIRST_EXTRA, UniversalMediaRef.END).boxed()
                        .collect(java.util.stream.Collectors.toMap(id -> id, this::upgradeStack)), clibanoResidues.save());
        return new UniversalFactoryUpgradeData(base, state, getCustomName());
    }

    private ItemStack upgradeStack(int logicalSlot) {
        IInventorySlot slot = getLogicalSlot(logicalSlot);
        return slot == null ? ItemStack.EMPTY : slot.getStack().copy();
    }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("universal_source", sourceStored);
        tag.putInt("universal_batch", batchSize);
        tag.putInt("universal_yield_remainder", yieldRemainder);
        CompoundTag bank = new CompoundTag();
        storedMagic.forEach((id, amount) -> bank.putInt(id.toString(), amount));
        tag.put("universal_magic_bank", bank);
        tag.putBoolean("universal_identifier_mode", identifierMode);
        tag.putLong("universal_spirit_trade_nonce", spiritTradeNonce);
        tag.putLong("universal_spirit_trade_salt", spiritTradeSalt);
        tag.putInt("universal_forge_tier", forgeTier);
        tag.put("universal_selection", selection.save());
        if (!isMatrix()) tag.put("universal_order_log", orders.save());
        if (paidTask != null) tag.put("universal_paid_task", paidTask.save(registries));
        var residues = clibanoResidues.save();
        if (!residues.isEmpty()) tag.put(UniversalProcessResidues.TAG, residues);
        if (!pendingReturns.isEmpty()) tag.put("universal_returns", UniversalPaidTask.saveItems(pendingReturns, registries));
        if (!isMatrix()) tag.put("universal_fluids", fluids.save(registries, List.of()));
        if (!pendingOutput.isEmpty()) tag.put("universal_pending_output", saveCountedItemStack(pendingOutput, registries));
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        sourceStored = Math.clamp(tag.getInt("universal_source"), 0, SOURCE_CAPACITY);
        batchSize = Math.clamp(tag.getInt("universal_batch"), 1, isMatrix() ? MATRIX_PARALLEL : 1);
        yieldRemainder = Math.clamp(tag.getInt("universal_yield_remainder"), 0, 3);
        storedMagic.clear();
        CompoundTag bank = tag.getCompound("universal_magic_bank");
        for (String key : bank.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null) readResource(id, bank.getInt(key));
        }
        identifierMode = tag.getBoolean("universal_identifier_mode");
        spiritTradeNonce = Math.max(0L, tag.getLong("universal_spirit_trade_nonce"));
        spiritTradeSalt = tag.getLong("universal_spirit_trade_salt");
        forgeTier = Math.clamp(tag.getInt("universal_forge_tier"), 1, 5);
        selection.load(tag.getCompound("universal_selection"));
        if (!isMatrix()) orders.load(tag.getCompound("universal_order_log"));
        if (tag.contains("universal_preferred_recipe")) selection.rememberLegacy(ResourceLocation.tryParse(tag.getString("universal_preferred_recipe")));
        pendingOutput = loadCountedItemStack(tag.getCompound("universal_pending_output"), registries);
        paidTask = UniversalPaidTask.load(tag.getCompound("universal_paid_task"), registries);
        clibanoResidues.load(tag.getCompound(UniversalProcessResidues.TAG));
        pendingReturns.clear();
        pendingReturns.addAll(UniversalPaidTask.loadItems(tag.getList("universal_returns", Tag.TAG_COMPOUND), registries));
        lockInputs = null;
        if (!isMatrix()) fluids.load(tag.getCompound("universal_fluids"), registries);
        cachedRecipe = null;
        nextRecipeCheck = 0;
        nextStructureCheck = 0;
        missingCasings = -1;
        checkedFacing = null;
    }

    private void readResource(ResourceLocation id, int amount) {
        // Preserve typed Aura balances in saves where Nature's Aura is temporarily absent.
        if (amount <= 0 || id.equals(UniversalMagicResources.SOURCE)) return;
        int capacity = id.equals(UniversalMagicResources.COMMON)
                ? UniversalMagicResources.MAGIC_CAPACITY : UniversalMagicResources.AURA_CAPACITY;
        storedMagic.put(id, id.equals(UniversalMagicResources.COMMON) ? amount : Math.min(amount, capacity));
    }
}
