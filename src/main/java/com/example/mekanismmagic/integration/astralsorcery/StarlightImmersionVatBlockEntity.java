package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionPacket;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.slot.FluidInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/** Persistent immersion and real internal crop; no native entity/tile impersonation or hidden fluid blocks. */
public final class StarlightImmersionVatBlockEntity extends NativeMagicMachineBlockEntity implements ForwardingStarlightReceiverNode.ReceiverTile {
    public static final int SCREEN_HEIGHT = StarlightImmersionLayout.HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 4_000_000L;
    public static final int FLUID_CAPACITY = 16_000;
    public static final String STATE_TAG = "starlight_immersion_vat";
    private InputInventorySlot[] material;
    private OutputInventorySlot[] products;
    private FluidInventorySlot vessel;
    private OutputInventorySlot remainder;
    private BasicFluidTank fluid;
    private List<ItemStack> prepared = List.of();
    private List<ItemStack> pending = new ArrayList<>();
    private AstralImmersionExecution.Cluster cluster;
    private AstralImmersionExecution.Outcome resolved;
    private List<AstralImmersionRecipeBridge.Use> debitQueue = new ArrayList<>();
    private List<ItemStack> debitExpected = List.of();
    private int fluidDebt;
    private String endRecipe = "";
    private CompoundTag endDefinition = new CompoundTag();
    private String recipeId = "", signature = "";
    private long inputRevision, randomState, lastWorkTick = Long.MIN_VALUE;
    private boolean randomInitialized, updating, restoring;
    private int status, growth, growthMaximum;

    public StarlightImmersionVatBlockEntity(BlockPos pos, BlockState state) {
        super(AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() { return EnumSet.of(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY); }
    private void ensureTank(IContentsListener listener) {
        if (fluid == null) fluid = BasicFluidTank.input(FLUID_CAPACITY, stack -> stack.getFluid() == FluidsAS.LIQUID_STARLIGHT.getSource().get(), listener);
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTank(listener);
        var helper = FluidTankHelper.forSideWithConfig(this); helper.addTank(fluid);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, fluid)); config.setCanEject(false);
        for (RelativeSide side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.INPUT, RelativeSide.TOP);
        return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTank(listener); material = new InputInventorySlot[5]; products = new OutputInventorySlot[4];
        List<IInventorySlot> inputs = new ArrayList<>(), outputs = new ArrayList<>();
        for (int i = 0; i < material.length; i++) {
            boolean primary = i == 0;
            material[i] = registerLogicalSlot(helper, i, new MaterialSlot(primary, () -> {
                inputRevision++;
                if (!restoring && recipeId != null && !recipeId.isEmpty()) clearPlan();
                listener.onContentsChanged();
            },
                    StarlightImmersionLayout.inputX(i), StarlightImmersionLayout.inputY(i)));
            inputs.add(material[i]);
        }
        for (int i = 0; i < products.length; i++) {
            products[i] = registerLogicalSlot(helper, 16 + i, OutputInventorySlot.at(listener, StarlightImmersionLayout.outputX(i), StarlightImmersionLayout.outputY(i)));
            outputs.add(products[i]);
        }
        vessel = registerLogicalSlot(helper, 5, FluidInventorySlot.fill(fluid, listener, 8, 56)); inputs.add(vessel);
        remainder = registerLogicalSlot(helper, 6, OutputInventorySlot.at(listener, 8, 77)); outputs.add(remainder);
        inputSlot = material[0]; outputSlot = products[0]; setupNativeItemIO(inputs, outputs, List.of());
    }
    private boolean host(ServerLevel server) { return !isRemoved() && level == server && server.getBlockEntity(worldPosition) == this; }
    private boolean mayWork(ServerLevel server) { return host(server) && canFunction(); }
    private boolean finish(ServerLevel server, boolean changed, boolean active, Status next) {
        status = next.ordinal(); growth = cluster == null ? 0 : cluster.stage(); growthMaximum = cluster == null ? 0 : cluster.maximum();
        return host(server) ? finishServerUpdate(changed, active && canFunction()) : changed;
    }
    @Override protected boolean onUpdateServer() {
        if (updating || !(level instanceof ServerLevel server) || !host(server)) return false;
        if (!server.getServer().isSameThread()) throw new IllegalStateException("Immersion must run on server thread");
        updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!host(server)) return changed;
            AstralImmersionStarlightReceiver.ensure(this, server);
            if (restoring) { if (!same(prepared, snapshot())) clearPlan(); restoring = false; }
            vessel.fillTank(remainder);
            if (!host(server)) return changed;
            if (hasCommit()) {
                if (!finishDebits(server)) return finish(server, true, false, Status.NO_RECIPE);
                changed = true;
                if (!host(server)) return changed;
            }
            changed |= flushPending(server);
            if (!host(server)) return changed;
            if (!pending.isEmpty()) return finish(server, changed, false, Status.OUTPUT_FULL);
            if (!mayWork(server)) return finish(server, changed, false, Status.PAUSED);
            if (lastWorkTick == server.getGameTime()) return changed;
            lastWorkTick = server.getGameTime();
            if (cluster != null) {
                if (cluster.mature()) { pending.addAll(cluster.harvest()); cluster = null; setChanged(); return finish(server, true, false, Status.OUTPUT_FULL); }
                if (!AstralImmersionExecution.Cluster.seesSky(server, worldPosition)) return finish(server, changed, false, Status.NO_SKY);
                long cost = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
                long paid = pay(server, cost);
                if (paid != cost) return finish(server, changed, false, Status.NO_ENERGY);
                cluster.tick(server, worldPosition, RandomSource.create(nextRandom()));
                if (!host(server)) return true;
                if (cluster.mature()) { pending.addAll(cluster.harvest()); cluster = null; }
                setChanged(); return finish(server, true, true, Status.GROWING);
            }
            var current = snapshot();
            var found = AstralImmersionRecipeBridge.find(server, current);
            if (!mayWork(server)) return finish(server, changed, false, Status.PAUSED);
            if (found.isEmpty()) { clearPlan(); return finish(server, changed, false, current.getFirst().isEmpty() ? Status.IDLE : Status.NO_RECIPE); }
            var match = found.get();
            String currentSignature = AstralImmersionRecipeBridge.signature(match.holder(), server.registryAccess());
            if (!mayWork(server)) return finish(server, changed, false, Status.PAUSED);
            if (!same(current, snapshot())) { clearPlan(); return finish(server, true, false, Status.NO_RECIPE); }
            if (!recipeId.equals(match.holder().id().toString()) || !signature.equals(currentSignature) || !same(prepared, current)) {
                clearPlan();
                if (!hasWorkingMedium()) return finish(server, changed, false, Status.NO_FLUID);
                if (java.util.Arrays.stream(products).noneMatch(IInventorySlot::isEmpty)) return finish(server, changed, false, Status.OUTPUT_FULL);
                long revision = inputRevision;
                long needed = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
                long available = energyContainer.extract(needed, Action.SIMULATE, AutomationType.INTERNAL);
                if (!mayWork(server)) return finish(server, changed, false, Status.PAUSED);
                if (available != needed) { setNotEnoughEnergyWarning(true); return finish(server, changed, false, Status.NO_ENERGY); }
                if (revision != inputRevision || !same(current, snapshot())) return finish(server, changed, false, Status.NO_RECIPE);
                var event = new RecipeEvent.LiquidStarlight.Start(match.holder());
                NeoForge.EVENT_BUS.post(event);
                if (!mayWork(server)) return finish(server, changed, false, Status.PAUSED);
                if (event.isCanceled()) return finish(server, changed, false, Status.CANCELED);
                if (revision != inputRevision || !same(current, snapshot())) return finish(server, changed, false, Status.NO_RECIPE);
                recipeId = match.holder().id().toString(); signature = currentSignature; prepared = current;
                progress = 0;
                progressRequired = AstralImmersionRecipeBridge.nativeThreshold(match.holder().value(), nextRandom()) + 1;
                setChanged(); changed = true;
            }
            if (!hasWorkingMedium()) return finish(server, changed, false, Status.NO_FLUID);
            // Dynamic outcomes are not sampled repeatedly against a full receiver.
            if (java.util.Arrays.stream(products).noneMatch(IInventorySlot::isEmpty)) return finish(server, changed, false, Status.OUTPUT_FULL);
            long revision = inputRevision;
            long cost = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            long paid = pay(server, cost);
            if (paid != cost) return finish(server, changed, false, Status.NO_ENERGY);
            if (revision != inputRevision || !same(prepared, snapshot())) { refundProcessingEnergy(paid); clearPlan(); return finish(server, changed, false, Status.NO_RECIPE); }
            if (++progress < progressRequired) { setChanged(); return finish(server, true, true, Status.PROCESSING); }
            // Compute once. Public native component/event APIs operate only on detached copies.
            if (resolved == null) resolved = AstralImmersionExecution.resolve(match, current, RandomSource.create(nextRandom()));
            if (!host(server)) return true;
            if (revision != inputRevision || !same(prepared, snapshot())) {
                refundProcessingEnergy(paid); clearPlan(); setChanged(); return finish(server, true, false, Status.NO_RECIPE);
            }
            if (!canFunction() || !hasWorkingMedium()) {
                refundProcessingEnergy(paid); progress = Math.max(0, progressRequired - 1);
                setChanged();
                return finish(server, true, false, Status.PAUSED);
            }
            var result = resolved;
            // All local state is owned before slot listeners can observe the committed operation.
            pending.addAll(result.outputs().stream().map(ItemStack::copy).toList()); cluster = result.cluster();
            debitQueue = result.consumeItems() ? new ArrayList<>(match.uses()) : new ArrayList<>();
            debitExpected = current;
            fluidDebt = match.holder().value().consumesLiquid() ? AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB : 0;
            endRecipe = match.holder().id().toString();
            endDefinition = (CompoundTag) LiquidStarlightRecipe.CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()), match.holder().value()).getOrThrow();
            clearPlan();
            setChanged();
            if (!finishDebits(server)) return finish(server, true, false, Status.NO_RECIPE);
            return finish(server, true, true, result.outputs().isEmpty() && result.cluster() == null ? Status.NATIVE_NO_OUTPUT : Status.PROCESSING);
        } finally { updating = false; }
    }
    @Override public void receiveStarlight(ServerLevel server, StarlightTransmissionPacket packet) {
        if (!server.getServer().isSameThread()) throw new IllegalStateException("Immersion starlight must run on server thread");
        if (updating || !mayWork(server) || cluster == null || cluster.gem() || cluster.mature() || hasCommit()
                || !Float.isFinite(packet.amount()) || packet.amount() <= 0) return;
        updating = true;
        try {
            long cost = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (pay(server, cost) != cost) return;
            cluster.receiveStarlight(server, worldPosition, RandomSource.create(nextRandom()), packet.amount());
            if (!host(server)) return;
            if (cluster.mature()) { pending.addAll(cluster.harvest()); cluster = null; }
            setChanged();
        } finally { updating = false; }
    }
    private boolean hasCommit() { return fluidDebt > 0 || !debitQueue.isEmpty() || !endRecipe.isEmpty(); }
    private boolean finishDebits(ServerLevel server) {
        if (fluidDebt > 0) {
            if (fluid.getFluid().getFluid() != FluidsAS.LIQUID_STARLIGHT.getSource().get() || fluid.getFluidAmount() < fluidDebt) return false;
            int amount = fluidDebt; fluidDebt = 0;
            fluid.shrinkStack(amount, Action.EXECUTE);
            if (!host(server)) return false;
        }
        while (!debitQueue.isEmpty()) {
            var use = debitQueue.getFirst();
            if (debitExpected.size() != material.length || !ItemStack.matches(debitExpected.get(use.slot()), material[use.slot()].getStack())) return false;
            // Native slot listeners run after mutation. Their save sees both the debit and its advanced journal.
            debitQueue.removeFirst();
            material[use.slot()].shrinkStack(use.amount(), Action.EXECUTE);
            setChanged();
            if (!host(server)) return false;
        }
        debitExpected = List.of();
        if (!endRecipe.isEmpty()) {
            var definition = LiquidStarlightRecipe.CODEC.codec().parse(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()), endDefinition).getOrThrow();
            var holder = new RecipeHolder<>(ResourceLocation.parse(endRecipe), definition);
            endRecipe = ""; endDefinition = new CompoundTag(); setChanged();
            NeoForge.EVENT_BUS.post(new RecipeEvent.LiquidStarlight.End(holder));
        }
        return host(server);
    }
    private boolean hasWorkingMedium() {
        // All immersion needs an internal fluid working environment; only consumesLiquid charges it.
        return fluid.getFluid().getFluid() == FluidsAS.LIQUID_STARLIGHT.getSource().get()
                && fluid.getFluidAmount() >= AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB;
    }
    private long pay(ServerLevel server, long cost) {
        long available = energyContainer.extract(cost, Action.SIMULATE, AutomationType.INTERNAL);
        if (!mayWork(server) || available != cost) { setNotEnoughEnergyWarning(available != cost); return 0; }
        long paid = energyContainer.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (!mayWork(server) || paid != cost) { refundProcessingEnergy(paid); return 0; }
        return paid;
    }
    private boolean flushPending(ServerLevel server) {
        boolean changed = false;
        for (int index = 0; index < pending.size(); index++) {
            for (var output : products) {
                ItemStack offered = pending.get(index);
                if (offered.isEmpty()) break;
                int amount = offered.getCount() - output.insertItem(offered, Action.SIMULATE, AutomationType.INTERNAL).getCount();
                if (!host(server)) return changed;
                if (amount <= 0) continue;
                pending.set(index, offered.copyWithCount(offered.getCount() - amount));
                ItemStack rejected = output.insertItem(offered.copyWithCount(amount), Action.EXECUTE, AutomationType.INTERNAL);
                if (!rejected.isEmpty()) pending.set(index, offered.copyWithCount(pending.get(index).getCount() + rejected.getCount()));
                changed |= amount != rejected.getCount(); setChanged();
                if (!host(server)) return changed;
            }
        }
        pending.removeIf(ItemStack::isEmpty); return changed;
    }
    private long nextRandom() {
        if (!randomInitialized) { randomInitialized = true; randomState = level.random.nextLong(); }
        randomState += 0x9E3779B97F4A7C15L;
        long value = randomState; value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
        return value ^ value >>> 31;
    }
    private List<ItemStack> snapshot() { return java.util.Arrays.stream(material).map(slot -> slot.getStack().copy()).toList(); }
    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }
    private void clearPlan() { recipeId = signature = ""; prepared = List.of(); resolved = null; progress = 0; progressRequired = 1; }
    public BasicFluidTank getInputTank() { return fluid; }
    public BasicFluidTank getFluidTank() { return fluid; }
    public IInventorySlot getMaterialSlot(int slot) { return material[slot]; }
    public IInventorySlot getProductSlot(int slot) { return products[slot]; }
    public List<ItemStack> getPendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    public int getGrowth() { return level != null && level.isClientSide ? growth : cluster == null ? 0 : cluster.stage(); }
    public int getGrowthMaximum() { return level != null && level.isClientSide ? growthMaximum : cluster == null ? 0 : cluster.maximum(); }
    public String getStatusKey() { return "gui.mekanism_magic.starlight_immersion_vat.status." + Status.values()[Math.clamp(status, 0, Status.values().length - 1)].name().toLowerCase(java.util.Locale.ROOT); }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return 28; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return hasCommit() || cluster != null || !pending.isEmpty() || !recipeId.isEmpty() || java.util.Arrays.stream(material).anyMatch(slot -> !slot.isEmpty()); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableFluidStack.create(fluid));
        container.track(SyncableInt.create(() -> status, value -> status = value));
        container.track(SyncableInt.create(this::getGrowth, value -> growth = value));
        container.track(SyncableInt.create(this::getGrowthMaximum, value -> growthMaximum = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag(); data.putString("recipe", recipeId); data.putString("signature", signature);
        data.putLong("last_work_tick", lastWorkTick); data.putBoolean("random_initialized", randomInitialized); data.putLong("random_state", randomState);
        ListTag inputs = new ListTag(); for (var stack : prepared) inputs.add(saveCountedItemStack(stack, registries)); data.put("prepared", inputs);
        ListTag outputs = new ListTag(); for (var stack : pending) outputs.add(saveCountedItemStack(stack, registries)); data.put("paid_outputs", outputs);
        if (resolved != null) data.put("resolved", saveOutcome(resolved, registries));
        ListTag debits = new ListTag(); for (var use : debitQueue) { CompoundTag debit = new CompoundTag(); debit.putInt("slot", use.slot()); debit.putInt("amount", use.amount()); debits.add(debit); } data.put("debits", debits);
        ListTag expected = new ListTag(); for (var stack : debitExpected) expected.add(saveCountedItemStack(stack, registries)); data.put("debit_expected", expected);
        data.putInt("fluid_debt", fluidDebt); data.putString("end_recipe", endRecipe); data.put("end_definition", endDefinition.copy());
        if (cluster != null) data.put("cluster", cluster.save(registries)); tag.put(STATE_TAG, data);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        restoring = true;
        var data = tag.getCompound(STATE_TAG); recipeId = data.getString("recipe"); signature = data.getString("signature");
        lastWorkTick = data.contains("last_work_tick") ? data.getLong("last_work_tick") : Long.MIN_VALUE;
        randomInitialized = data.getBoolean("random_initialized"); randomState = data.getLong("random_state");
        List<ItemStack> inputs = new ArrayList<>(); for (var entry : data.getList("prepared", Tag.TAG_COMPOUND)) inputs.add(loadCountedItemStack((CompoundTag) entry, registries)); prepared = List.copyOf(inputs);
        pending = new ArrayList<>(); for (var entry : data.getList("paid_outputs", Tag.TAG_COMPOUND)) { var stack = loadCountedItemStack((CompoundTag) entry, registries); if (!stack.isEmpty()) pending.add(stack); }
        cluster = data.contains("cluster") ? AstralImmersionExecution.Cluster.load(data.getCompound("cluster"), registries) : null;
        resolved = data.contains("resolved") ? loadOutcome(data.getCompound("resolved"), registries) : null;
        debitQueue = new ArrayList<>(); for (var entry : data.getList("debits", Tag.TAG_COMPOUND)) { var debit = (CompoundTag) entry; int slot = debit.getInt("slot"), amount = debit.getInt("amount"); if (slot >= 0 && slot < material.length && amount > 0) debitQueue.add(new AstralImmersionRecipeBridge.Use(slot, amount)); }
        List<ItemStack> expected = new ArrayList<>(); for (var entry : data.getList("debit_expected", Tag.TAG_COMPOUND)) expected.add(loadCountedItemStack((CompoundTag) entry, registries)); debitExpected = List.copyOf(expected);
        fluidDebt = Math.clamp(data.getInt("fluid_debt"), 0, AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB);
        endRecipe = data.getString("end_recipe"); endDefinition = data.getCompound("end_definition").copy();
        if (prepared.size() != 5 || recipeId.isEmpty() || signature.isEmpty()) clearPlan();
    }
    private static CompoundTag saveOutcome(AstralImmersionExecution.Outcome outcome, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag(); tag.putBoolean("consume", outcome.consumeItems());
        ListTag outputs = new ListTag(); for (var stack : outcome.outputs()) outputs.add(saveCountedItemStack(stack, registries)); tag.put("outputs", outputs);
        if (outcome.cluster() != null) tag.put("cluster", outcome.cluster().save(registries)); return tag;
    }
    private static AstralImmersionExecution.Outcome loadOutcome(CompoundTag tag, HolderLookup.Provider registries) {
        List<ItemStack> outputs = new ArrayList<>(); for (var entry : tag.getList("outputs", Tag.TAG_COMPOUND)) { var stack = loadCountedItemStack((CompoundTag) entry, registries); if (!stack.isEmpty()) outputs.add(stack); }
        return new AstralImmersionExecution.Outcome(List.copyOf(outputs), tag.getBoolean("consume"), tag.contains("cluster") ? AstralImmersionExecution.Cluster.load(tag.getCompound("cluster"), registries) : null);
    }
    private final class MaterialSlot extends InputInventorySlot {
        MaterialSlot(boolean primary, IContentsListener listener, int x, int y) { super(stack -> AstralImmersionRecipeBridge.accepts(level, primary, stack), stack -> true, listener, x, y); }
        @Override public int getLimit(ItemStack stack) { return stack.has(DataComponentsAS.CRYSTAL_ATTRIBUTES) ? 1 : super.getLimit(stack); }
    }
    private enum Status { IDLE, PROCESSING, GROWING, OUTPUT_FULL, NO_FLUID, NO_ENERGY, PAUSED, CANCELED, NO_RECIPE, NATIVE_NO_OUTPUT, NO_SKY }
}
