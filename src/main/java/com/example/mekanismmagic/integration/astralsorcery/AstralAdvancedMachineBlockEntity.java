package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenLike;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionPacket;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.SerializationConstants;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableBoolean;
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
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Shared safety/inventory envelope of the new family; each native process has its own executor. */
public final class AstralAdvancedMachineBlockEntity extends NativeMagicMachineBlockEntity
        implements LumenResourceHost, ForwardingStarlightReceiverNode.ReceiverTile {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 4_000_000L;
    public static final int LUMEN_CAPACITY = 4_000, FLUID_CAPACITY = 16_000;
    public static final String STATE_TAG = "astral_advanced_machine";
    private BasicFluidTank[] tanks;
    private IInventorySlot[] roles;
    private AstralLumenBuffer lumen;
    private List<ItemStack> pending = new ArrayList<>();
    private CompoundTag process = new CompoundTag(), journal = new CompoundTag();
    private final Map<ResourceLocation, Float> receivedStarlight = new LinkedHashMap<>();
    private final List<StarlightTransmissionPacket> receivedPackets = new ArrayList<>();
    private UUID operator;
    private boolean updating, committing, restoringComponents, randomInitialized;
    private int journalWriteRole = -1, journalWriteTank = -1;
    private boolean journalWriteObserved;
    private ItemStack journalExpectedItem = ItemStack.EMPTY;
    private FluidStack journalExpectedFluid = FluidStack.EMPTY;
    private long randomState, inputRevision, materialRevision, loadGeneration, lastWorkTick = Long.MIN_VALUE, paidWork, paidWorkGeneration;
    private int status, syncedType, syncedMode;
    private boolean syncedInternal = true;
    private final int[] syncedLumen = new int[LumenResources.CHANNELS];

    public AstralAdvancedMachineBlockEntity(BlockPos pos, BlockState state) { super(state.getBlock().builtInRegistryHolder(), pos, state); }
    public AstralAdvancedMachineKind kind() { return AstralAdvancedMachineKind.from(getBlockState()); }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() {
        return kind().hasFluid() ? EnumSet.of(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY)
                : EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY);
    }
    private void ensureStorage(IContentsListener listener) {
        if (lumen == null) lumen = new AstralLumenBuffer(LUMEN_CAPACITY,
                type -> LumenResources.contains(AstralLumenBuffer.id(type)), () -> {
                    inputRevision++; if (committing && journal != null && !journal.isEmpty()) blockJournal();
                    listener.onContentsChanged();
                });
        if (tanks == null) {
            tanks = new BasicFluidTank[kind().family == AstralAdvancedMachineKind.Family.ALTAR ? 4 : kind().hasFluid() ? 1 : 0];
            for (int i = 0; i < tanks.length; i++) { final int index = i; tanks[i] = BasicFluidTank.input(FLUID_CAPACITY,
                    stack -> kind().family == AstralAdvancedMachineKind.Family.ALTAR
                            || stack.getFluid() == FluidsAS.LIQUID_STARLIGHT.getSource().get(),
                    () -> {
                        inputRevision++;
                        if (committing && journal != null && !journal.isEmpty()) {
                            if (journalWriteTank == index && !journalWriteObserved
                                    && FluidStack.matches(tanks[index].getFluid(), journalExpectedFluid)) journalWriteObserved = true;
                            else blockJournal();
                        }
                        listener.onContentsChanged();
                    }); }
        }
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureStorage(listener); var helper = FluidTankHelper.forSideWithConfig(this);
        if (tanks.length == 0) return helper.build();
        for (var tank : tanks) helper.addTank(tank);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, List.of(tanks))); config.setCanEject(false);
        for (var side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.INPUT, RelativeSide.TOP); return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureStorage(listener); roles = new IInventorySlot[60];
        List<IInventorySlot> inputs = new ArrayList<>(), outputs = new ArrayList<>();
        for (int role = 0; role < kind().mainCount(); role++) {
            roles[role] = registerLogicalSlot(helper, role, new MainInput(role, inputChanged(role, listener))); inputs.add(roles[role]);
        }
        for (int role : kind().moduleRoles()) {
            if (role >= 9 && role < 42 || role == 56 || role == 57) {
                roles[role] = registerLogicalSlot(helper, role, InputInventorySlot.at(stack -> true, inputChanged(role, listener),
                        AstralAdvancedMachineKind.slotX(role), AstralAdvancedMachineKind.slotY(role))); inputs.add(roles[role]);
            } else {
                roles[role] = registerLogicalSlot(helper, role, BasicInventorySlot.at(
                        (stack, automation) -> automation != AutomationType.EXTERNAL,
                        (stack, automation) -> automation != AutomationType.EXTERNAL,
                        stack -> true, inputChanged(role, listener), AstralAdvancedMachineKind.slotX(role), AstralAdvancedMachineKind.slotY(role)));
            }
        }
        if (kind().family == AstralAdvancedMachineKind.Family.CELESTIAL) {
            roles[44] = registerLogicalSlot(helper, 44, InputInventorySlot.at(stack -> true, inputChanged(44, listener),
                    AstralWorkAreaLayout.mainX(5), AstralWorkAreaLayout.mainY(5))); inputs.add(roles[44]);
        }
        if (tanks.length > 0) {
            roles[45] = registerLogicalSlot(helper, 45, FluidInventorySlot.fill(tanks[0], inputChanged(45, listener), 8, AstralWorkAreaLayout.vesselY(kind().producesLumen(), 0))); inputs.add(roles[45]);
            roles[46] = registerLogicalSlot(helper, 46, OutputInventorySlot.at(listener, 8, AstralWorkAreaLayout.vesselY(kind().producesLumen(), 1))); outputs.add(roles[46]);
        }
        for (int role = 47; role < 47 + kind().outputCount(); role++) {
            roles[role] = registerLogicalSlot(helper, role, OutputInventorySlot.at(listener,
                    AstralAdvancedMachineKind.slotX(role), AstralAdvancedMachineKind.slotY(role))); outputs.add(roles[role]);
        }
        // Append new logistics roles after every original native slot, keeping old block-item prefixes intact.
        if (kind().family == AstralAdvancedMachineKind.Family.TREE || kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION) {
            roles[58] = registerLogicalSlot(helper, 58, InputInventorySlot.at(stack -> stack.getItem() instanceof BlockItem,
                    inputChanged(58, listener), 38, 28)); inputs.add(roles[58]);
        }
        if (kind().family == AstralAdvancedMachineKind.Family.TREE) {
            roles[59] = registerLogicalSlot(helper, 59, InputInventorySlot.at(stack -> stack.is(Items.BONE_MEAL),
                    inputChanged(59, listener), 56, 28)); inputs.add(roles[59]);
        }
        inputSlot = kind().mainCount() > 0 ? (InputInventorySlot)roles[0] : null; outputSlot = kind().outputCount() > 0 ? (OutputInventorySlot)roles[47] : null; setupNativeItemIO(inputs, outputs, List.of());
    }
    private IContentsListener inputChanged(int logical, IContentsListener listener) {
        return () -> {
            inputRevision++;
            if (!restoringComponents && journal != null && !journal.isEmpty()) {
                // The actual setter may notify once or not at all (EMPTY -> EMPTY). Never infer +1.
                // A second notification, another slot, or a mismatching image is a foreign mutation.
                if (committing && journalWriteRole == logical && !journalWriteObserved
                        && ItemStack.matches(stack(logical), journalExpectedItem)) journalWriteObserved = true;
                else blockJournal();
            } else if (!restoringComponents && logical != 45) {
                materialRevision++;
                if (process != null) AstralAdvancedExecution.materialChanged(this);
            }
            listener.onContentsChanged();
        };
    }
    private void blockJournal() {
        if (journal == null || journal.isEmpty()) return;
        journal.putBoolean("blocked", true); status(Status.INPUT_CHANGED); setChanged();
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        // BlockItem restores the same physical slots again after loading BLOCK_ENTITY_DATA.
        // This is rehydration, not a player swapping an identical material between work ticks.
        boolean previous = restoringComponents; restoringComponents = true;
        try {
            var original = input.get(DataComponents.BLOCK_ENTITY_DATA);
            var raw = original == null ? new CompoundTag() : original.copyTag();
            boolean legacy = supportsInternalMode() && raw.contains(STATE_TAG, Tag.TAG_COMPOUND)
                    && !raw.getCompound(STATE_TAG).getCompound("process").contains("internal_mode");
            super.applyImplicitComponents(input);
            // BlockItem recursively merges raw legacy data into a newly saved default BE first.
            // Inspect the original component so the new default true cannot disguise an old world machine.
            if (legacy) process.putBoolean("internal_mode", false);
        } finally { restoringComponents = previous; }
    }
    @Override public void applyInventorySlots(DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        int oldSize = switch (kind().family) { case TREE -> 6; case TRANSMUTATION -> 2; default -> -1; };
        if (oldSize > 0 && attached.containers().size() == oldSize && slots.size() == oldSize + 2) {
            var expanded = new ArrayList<ItemStack>();
            for (var stack : attached.containers()) expanded.add(stack.copy());
            expanded.add(ItemStack.EMPTY); expanded.add(ItemStack.EMPTY);
            process.putBoolean("internal_mode", false);
            // Mekanism only applies an attachment when its length exactly matches the live native inventory.
            // Its unchecked restore preserves physical payloads and replaces both newly appended roles with EMPTY.
            super.applyInventorySlots(input, slots, new AttachedItems(List.copyOf(expanded)));
        } else super.applyInventorySlots(input, slots, attached);
    }
    public ServerLevel server() { return level instanceof ServerLevel server ? server : null; }
    public boolean live() {
        var server = server();
        if (server == null || isRemoved() || !server.getServer().isSameThread()) return false;
        // clearRemoved is called before a new BE is inserted into this map. A normal getBlockEntity
        // would create that BE again; even CHECK may promote pending saved NBT. Never do either here.
        var chunk = server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(worldPosition) == this;
    }
    public boolean mayWork() { return live() && canFunction(); }
    public long inputRevision() { return inputRevision; }
    public long materialRevision() { return materialRevision; }
    public long loadGeneration() { return loadGeneration; }
    public CompoundTag process() { return process; }
    public IInventorySlot role(int logical) { return logical >= 0 && logical < roles.length ? roles[logical] : null; }
    public ItemStack stack(int logical) { var role = role(logical); return role == null ? ItemStack.EMPTY : role.getStack().copy(); }
    public BasicFluidTank tank(int index) { return index >= 0 && index < tanks.length ? tanks[index] : null; }
    public List<BasicFluidTank> tanks() { return List.of(tanks); }
    public AstralLumenBuffer lumen() { return lumen; }
    public BlockPos target() { return worldPosition.relative(getDirection()); }
    public boolean hasPending() { return !pending.isEmpty() || !journal.isEmpty(); }
    public boolean hasUnsettledJournal() { return !journal.isEmpty(); }
    public boolean hasOutputSpace() { return kind().outputCount() == 0 || java.util.stream.IntStream.range(47, 47 + kind().outputCount()).anyMatch(i -> role(i).isEmpty()); }
    public void state(CompoundTag next) { process = next.copy(); setChanged(); }
    public void status(Status state) { status = state.ordinal(); }
    public void progress(int current, int total) { progress = Math.max(0, current); progressRequired = Math.max(1, total); }
    public RandomSource random() {
        if (!randomInitialized) { randomInitialized = true; randomState = server().random.nextLong(); }
        randomState += 0x9E3779B97F4A7C15L; long value = randomState;
        value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
        setChanged(); return RandomSource.create(value ^ value >>> 31);
    }
    public boolean payWork() {
        if (!mayWork()) return false;
        long generation = loadGeneration;
        long amount = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        long simulated = energyContainer.extract(amount, Action.SIMULATE, AutomationType.INTERNAL);
        if (loadGeneration != generation) { paidWork = 0; return false; }
        if (!mayWork() || simulated != amount) { setNotEnoughEnergyWarning(simulated != amount); status(Status.NO_ENERGY); return false; }
        long paid = energyContainer.extract(amount, Action.EXECUTE, AutomationType.INTERNAL);
        if (loadGeneration != generation) { paidWork = 0; return false; }
        if (!mayWork() || paid != amount) { refundProcessingEnergy(paid); status(Status.NO_ENERGY); return false; }
        paidWork = paid; paidWorkGeneration = generation; return true;
    }
    public void refundWork() {
        long value = paidWork; paidWork = 0;
        // A loaded snapshot owns its own energy balance; never add an old invocation's refund to it.
        if (value > 0 && paidWorkGeneration == loadGeneration) refundProcessingEnergy(value);
    }
    public boolean allowStart(ResourceLocation recipe) {
        long revision = inputRevision, generation = loadGeneration;
        var event = new AstralAdvancedMachineEvent(this, recipe); NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) { status(Status.CANCELED); return false; }
        return mayWork() && inputRevision == revision && loadGeneration == generation;
    }
    /** Detached exact after-images are recorded before any physical slot listener can run. */
    public boolean commit(Map<Integer, ItemStack> replacements, List<ItemStack> results,
                          Map<Lumen, Integer> lumenDebits, Map<Lumen, Integer> lumenCredits,
                          Map<Integer, Integer> fluidDebits, CompoundTag next) {
        if (committing) return false;
        boolean previousUpdate = updating; committing = true; updating = true;
        try { return acceptCommit(replacements, results, lumenDebits, lumenCredits, fluidDebits, next); }
        finally { updating = previousUpdate; committing = false; }
    }
    private boolean acceptCommit(Map<Integer, ItemStack> replacements, List<ItemStack> results,
                                 Map<Lumen, Integer> lumenDebits, Map<Lumen, Integer> lumenCredits,
                                 Map<Integer, Integer> fluidDebits, CompoundTag next) {
        if (!mayWork() || hasPending()) return false;
        CompoundTag entry = new CompoundTag(); ListTag slots = new ListTag();
        for (var change : replacements.entrySet()) {
            if (role(change.getKey()) == null) return false;
            CompoundTag item = new CompoundTag(); item.putInt("role", change.getKey());
            item.put("before", saveCountedItemStack(stack(change.getKey()), level.registryAccess()));
            item.put("after", saveCountedItemStack(change.getValue().copy(), level.registryAccess())); slots.add(item);
        }
        entry.put("slots", slots); entry.put("lumen_before", lumen.save());
        CompoundTag lumenAfter = lumen.save();
        for (var debit : lumenDebits.entrySet()) {
            var id = AstralLumenBuffer.id(debit.getKey()); if (id == null || debit.getValue() < 0 || lumenAfter.getInt(id.toString()) < debit.getValue()) return false;
            lumenAfter.putInt(id.toString(), lumenAfter.getInt(id.toString()) - debit.getValue());
        }
        for (var credit : lumenCredits.entrySet()) {
            var id = AstralLumenBuffer.id(credit.getKey()); if (id == null || credit.getValue() < 0) return false;
            long total = (long)lumenAfter.getInt(id.toString()) + credit.getValue(); if (total > LUMEN_CAPACITY) return false;
            lumenAfter.putInt(id.toString(), (int)total);
        }
        for (String key : new java.util.HashSet<>(lumenAfter.getAllKeys())) if (lumenAfter.getInt(key) <= 0) lumenAfter.remove(key);
        entry.put("lumen_after", lumenAfter); ListTag fluids = new ListTag();
        for (var debit : fluidDebits.entrySet()) {
            var tank = tank(debit.getKey()); if (tank == null || debit.getValue() < 0 || tank.getFluidAmount() < debit.getValue()) return false;
            CompoundTag fluid = new CompoundTag(); fluid.putInt("tank", debit.getKey());
            fluid.put("before", tank.getFluid().saveOptional(level.registryAccess()));
            fluid.put("after", tank.getFluid().copyWithAmount(tank.getFluidAmount() - debit.getValue()).saveOptional(level.registryAccess())); fluids.add(fluid);
        }
        entry.put("fluids", fluids); ListTag outputs = new ListTag();
        for (var result : results) if (!result.isEmpty()) outputs.add(saveCountedItemStack(result.copy(), level.registryAccess()));
        entry.put("results", outputs); entry.put("next", next.copy()); journal = entry; setChanged(); applyJournal(); return true;
    }
    private boolean applyJournal() {
        if (journal.isEmpty()) return true;
        if (journal.getBoolean("blocked")) { status(Status.INPUT_CHANGED); return false; }
        boolean previous = committing; committing = true;
        try { return replayJournal(); }
        finally { committing = previous; journalWriteRole = -1; journalWriteTank = -1; journalWriteObserved = false; }
    }
    private boolean replayJournal() {
        CompoundTag accepted = journal;
        long generation = loadGeneration;
        for (Tag tag : accepted.getList("slots", Tag.TAG_COMPOUND)) {
            if (!sameJournal(accepted, generation)) return false;
            var entry = (CompoundTag)tag; if (entry.getBoolean("done")) continue;
            int logical = entry.getInt("role"); IInventorySlot target = role(logical);
            ItemStack before = loadCountedItemStack(entry.getCompound("before"), level.registryAccess());
            ItemStack after = loadCountedItemStack(entry.getCompound("after"), level.registryAccess());
            if (target == null || !ItemStack.matches(target.getStack(), before)) { blockJournal(); return false; }
            entry.putBoolean("done", true); setChanged();
            journalWriteRole = logical; journalExpectedItem = after.copy(); journalWriteObserved = false;
            try { target.setStack(after.copy()); } finally { journalWriteRole = -1; }
            if (!sameJournal(accepted, generation)) return false;
            if (!ItemStack.matches(target.getStack(), after)) blockJournal();
            if (!live() || accepted.getBoolean("blocked")) return false;
        }
        for (Tag tag : accepted.getList("fluids", Tag.TAG_COMPOUND)) {
            if (!sameJournal(accepted, generation)) return false;
            var entry = (CompoundTag)tag; if (entry.getBoolean("done")) continue;
            var target = tank(entry.getInt("tank"));
            var before = FluidStack.parseOptional(level.registryAccess(), entry.getCompound("before"));
            var after = FluidStack.parseOptional(level.registryAccess(), entry.getCompound("after"));
            if (target == null || !FluidStack.matches(target.getFluid(), before)) { blockJournal(); return false; }
            entry.putBoolean("done", true); setChanged();
            journalWriteTank = entry.getInt("tank"); journalExpectedFluid = after.copy(); journalWriteObserved = false;
            try { target.setStack(after); } finally { journalWriteTank = -1; }
            if (!sameJournal(accepted, generation)) return false;
            if (!FluidStack.matches(target.getFluid(), after)) blockJournal();
            if (!live() || accepted.getBoolean("blocked")) return false;
        }
        if (!sameJournal(accepted, generation)) return false;
        if (!accepted.getBoolean("lumen_done")) {
            if (!lumen.save().equals(accepted.getCompound("lumen_before"))) { blockJournal(); return false; }
            accepted.putBoolean("lumen_done", true); setChanged(); lumen.load(accepted.getCompound("lumen_after"));
            if (!sameJournal(accepted, generation)) return false;
            inputRevision++;
        }
        if (!sameJournal(accepted, generation)) return false;
        process = accepted.getCompound("next").copy();
        for (Tag tag : accepted.getList("results", Tag.TAG_COMPOUND)) pending.add(loadCountedItemStack((CompoundTag)tag, level.registryAccess()));
        journal = new CompoundTag(); setChanged(); return true;
    }
    private boolean sameJournal(CompoundTag accepted, long generation) {
        return journal == accepted && loadGeneration == generation && live() && !accepted.getBoolean("blocked");
    }
    private boolean flushPaid() {
        boolean changed = false;
        List<ItemStack> accepted = pending;
        long generation = loadGeneration;
        for (int index = 0; index < accepted.size(); index++) for (int role = 47; role < 47 + kind().outputCount(); role++) {
            if (pending != accepted || generation != loadGeneration || !live()) return changed;
            var offered = accepted.get(index); if (offered.isEmpty()) break;
            IInventorySlot target = this.role(role);
            int count = offered.getCount() - target.insertItem(offered, Action.SIMULATE, AutomationType.INTERNAL).getCount();
            if (pending != accepted || generation != loadGeneration || !live()) return changed;
            if (count <= 0) continue;
            accepted.set(index, offered.copyWithCount(offered.getCount() - count)); setChanged();
            ItemStack rejected = target.insertItem(offered.copyWithCount(count), Action.EXECUTE, AutomationType.INTERNAL);
            if (pending != accepted || generation != loadGeneration || !live()) return changed;
            if (!rejected.isEmpty()) accepted.set(index, offered.copyWithCount(accepted.get(index).getCount() + rejected.getCount()));
            changed |= count > rejected.getCount();
        }
        if (pending == accepted && generation == loadGeneration) accepted.removeIf(ItemStack::isEmpty);
        return changed;
    }
    @Override protected boolean onUpdateServer() {
        if (updating || !live()) return false; updating = true;
        long generation = loadGeneration;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!live() || loadGeneration != generation) return changed;
            AstralAdvancedNetworks.ensure(this);
            if (!live() || loadGeneration != generation) return changed;
            if (role(45) instanceof FluidInventorySlot vessel) vessel.fillTank((OutputInventorySlot)role(46));
            if (!live() || loadGeneration != generation) return changed;
            if (!journal.isEmpty()) {
                boolean settled = applyJournal();
                if (!live() || loadGeneration != generation) return true;
                if (!settled) return finishServerUpdate(true, false);
            }
            AstralInternalFocalExecution.finishEvents(this);
            if (!live() || loadGeneration != generation) return changed;
            AstralDeferredEvents.flush(this);
            if (!live() || loadGeneration != generation) return changed;
            changed |= flushPaid();
            if (!live() || loadGeneration != generation) return changed;
            if (!mayWork()) { status(Status.PAUSED); return finishServerUpdate(changed, false); }
            if (!pending.isEmpty()) { status(Status.OUTPUT_FULL); return finishServerUpdate(changed, false); }
            if (lastWorkTick == server().getGameTime()) return changed;
            lastWorkTick = server().getGameTime();
            boolean worked = AstralAdvancedExecution.tick(this);
            if (live() && loadGeneration == generation) { if (worked) setChanged(); return finishServerUpdate(changed || worked, worked); }
            return changed || worked;
        } finally { receivedStarlight.clear(); receivedPackets.clear(); updating = false; paidWork = 0; }
    }
    @Override public void receiveStarlight(ServerLevel server, StarlightTransmissionPacket packet) {
        if (server != level || !mayWork() || packet == null || packet.constellation() == null || !Float.isFinite(packet.amount()) || packet.amount() <= 0) return;
        var id = hellfirepvp.astralsorcery.common.lib.RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(packet.constellation());
        if (id != null) { receivedStarlight.merge(id, packet.amount(), (a,b) -> (float)Math.min(Float.MAX_VALUE, (double)a+b)); receivedPackets.add(packet); }
    }
    public float receivedStarlight(ResourceLocation id) { return receivedStarlight.getOrDefault(id, 0F); }
    public List<StarlightTransmissionPacket> receivedPackets() { return List.copyOf(receivedPackets); }
    public ServerPlayer operator() {
        if (server() == null || operator == null) return null;
        var player = server().getServer().getPlayerList().getPlayer(operator);
        return canOperate(player) ? player : null;
    }
    /** A real, previously authorized interaction, not a synthetic/offline player instance. */
    public UUID boundOperatorId() { return operator; }
    /** Personal rewards may follow their real recipient across dimensions; world actions may not. */
    public boolean canRewardFor(Player player) {
        return player instanceof ServerPlayer actor && server() != null && live()
                && server().getServer().getPlayerList().getPlayer(actor.getUUID()) == actor
                && !(actor instanceof FakePlayer) && !actor.isRemoved() && actor.isAlive() && !actor.isSpectator()
                && IBlockSecurityUtils.INSTANCE.canAccess(actor, level, worldPosition, this);
    }
    private boolean canOperate(Player player) {
        return live() && player != null && !(player instanceof FakePlayer) && !player.isRemoved()
                && player.isAlive() && !player.isSpectator() && player.level() == level
                && IBlockSecurityUtils.INSTANCE.canAccess(player, level, worldPosition, this);
    }
    /** Paid receipts retain their original UUID even if a later idle operation has a different binding. */
    public boolean canSettleFor(Player player) {
        return player instanceof ServerPlayer actor && server() != null
                && server().getServer().getPlayerList().getPlayer(actor.getUUID()) == actor && canOperate(actor);
    }
    public boolean canUse(Player player) { return canOperate(player) && player.distanceToSqr(worldPosition.getCenter()) <= 64; }
    public boolean isInternalMode() {
        if (!supportsInternalMode()) return false;
        return level != null && level.isClientSide ? syncedInternal
                : !process.contains("internal_mode") || process.getBoolean("internal_mode");
    }
    private boolean supportsInternalMode() {
        return kind().family == AstralAdvancedMachineKind.Family.TREE || kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION
                || kind().family == AstralAdvancedMachineKind.Family.COMBINATION;
    }
    private boolean modeHasPaidWork() {
        return hasPending() || process.contains("nursery_crop") || process.contains("crop") || process.contains("focal_recipe")
                || process.contains("focal_world_receipt") || process.contains("focal_internal_receipt") || process.contains("tree_apply") || process.contains("tree_cut")
                || process.getAllKeys().stream().anyMatch(key -> key.startsWith("paid_tree_"));
    }
    private boolean boundActivity() {
        return hasPending() || process.contains("altar_recipe") || process.contains("altar_actor")
                || process.contains("altar_end") || process.contains("nursery_crop") || process.contains("focal_recipe") || process.contains("focal_internal_receipt")
                || process.contains("focal_world_receipt") || process.contains("tree_apply") || process.contains("tree_cut");
    }
    /** A first ordinary interaction may initialize authority, but opening another menu cannot replace it. */
    public void rememberOperator(Player player) {
        if (operator == null && !boundActivity() && canUse(player)) { operator = player.getUUID(); setChanged(); }
    }
    public boolean control(Player player, int command) {
        if (!canUse(player) || updating) return false;
        if (command == AstralAdvancedMachineContainer.MODE) {
            if (kind().family != AstralAdvancedMachineKind.Family.TREE && kind().family != AstralAdvancedMachineKind.Family.TRANSMUTATION
                    && kind().family != AstralAdvancedMachineKind.Family.COMBINATION
                    || modeHasPaidWork()) return false;
            boolean internal = isInternalMode();
            if (!internal && kind().family == AstralAdvancedMachineKind.Family.TREE) {
                // Releasing old claims does not destroy or move any of the player's actual world tree.
                process.remove("tree_components"); process.remove("tree_cycles");
                process.remove("tree_claim_machine"); process.remove("tree_claim_dimension");
            }
            process.putBoolean("internal_mode", !internal); setChanged(); return true;
        }
        boolean continuous = kind().family == AstralAdvancedMachineKind.Family.ALTAR || kind().family == AstralAdvancedMachineKind.Family.TREE;
        if (command == AstralAdvancedMachineContainer.STOP && continuous) {
            process.putBoolean("armed", false);
            // An already-paid journal may not restore an older ON preference when its after-image settles.
            // Keep every resource debit and deferred effect intact; only stop future starts.
            if (!journal.isEmpty()) journal.getCompound("next").putBoolean("armed", false);
            setChanged(); return true;
        }
        if (hasPending()) return false;
        if (command == AstralAdvancedMachineContainer.START && continuous) {
            if (boundActivity() && (operator == null || !operator.equals(player.getUUID())
                    || process.hasUUID("altar_actor") && !process.getUUID("altar_actor").equals(player.getUUID()))) return false;
            operator = player.getUUID(); process.putBoolean("armed", true); setChanged(); return true;
        }
        boolean crop = kind().family == AstralAdvancedMachineKind.Family.CELESTIAL || kind().family == AstralAdvancedMachineKind.Family.GEM || kind().family == AstralAdvancedMachineKind.Family.CRYSTALLIZATION;
        if (command == AstralAdvancedMachineContainer.HARVEST && crop) { rememberOperator(player); process.putBoolean("harvest_requested", true); setChanged(); return true; }
        if (command == AstralAdvancedMachineContainer.AUTO_HARVEST && crop) { rememberOperator(player); process.putBoolean("manual_harvest", !process.getBoolean("manual_harvest")); setChanged(); return true; }
        if (command == AstralAdvancedMachineContainer.NEXT_LUMEN && kind().producesLumen()
                && lumen.getContainedLumen().isEmpty() && !process.contains("active_recipe")) {
            rememberOperator(player);
            int next = (Math.max(0, LumenResources.channel(selectedLumenId())) + 1) % LumenResources.CHANNELS;
            process.putString("selected_lumen", LumenResources.IDS.get(next).toString()); setChanged(); return true;
        }
        return false;
    }
    public ResourceLocation selectedLumenId() {
        if (level != null && level.isClientSide) return LumenResources.IDS.get(Math.clamp(syncedType, 0, 13));
        var id = ResourceLocation.tryParse(process.getString("selected_lumen")); return LumenResources.contains(id) ? id : LumenResources.IDS.getFirst();
    }
    public String getStatusKey() { return "gui.mekanism_magic.astral_advanced.status." + Status.values()[Math.clamp(status, 0, Status.values().length - 1)].name().toLowerCase(java.util.Locale.ROOT); }
    public boolean manualHarvest() { return level != null && level.isClientSide ? syncedMode != 0 : process.getBoolean("manual_harvest"); }
    public List<ItemStack> pendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    @Override public long getStoredLumen(ResourceLocation id) {
        int index = LumenResources.channel(id); if (index < 0) return 0;
        if (level != null && level.isClientSide) return syncedLumen[index];
        Lumen type = AstralLumenBuffer.resolve(id); return type == null ? 0 : lumen.amount(type);
    }
    @Override public long getLumenCapacity(ResourceLocation id) { return LumenResources.contains(id) ? LUMEN_CAPACITY : 0; }
    @Override public long insertLumen(ResourceLocation id, long amount, Action action) {
        Lumen type = AstralLumenBuffer.resolve(id);
        return type == null || !live() || !canInputLumen(id, null) ? 0
                : lumen.fill(type.stack((int)Math.clamp(amount, 0, Integer.MAX_VALUE)), nativeAction(action));
    }
    @Override public long extractLumen(ResourceLocation id, long amount, Action action) {
        Lumen type = AstralLumenBuffer.resolve(id);
        return type == null || !live() || !canOutputLumen(id, null) ? 0
                : lumen.drain(type, (int)Math.clamp(amount, 0, Integer.MAX_VALUE), nativeAction(action)).getAmount();
    }
    @Override public long refundExtractedLumen(ResourceLocation id, long amount, Action action) {
        Lumen type = AstralLumenBuffer.resolve(id);
        return type == null || !live() ? 0 : lumen.fill(type.stack((int)Math.clamp(amount, 0, Integer.MAX_VALUE)), nativeAction(action));
    }
    @Override public boolean supportsLumenInput() {
        return switch (kind().family) {
            case ALTAR, ALCHEMY, CRYSTALLIZATION, TREE -> true;
            default -> false;
        };
    }
    @Override public boolean supportsLumenOutput() { return kind().producesLumen(); }
    @Override public boolean canInputLumen(ResourceLocation id, Direction side) {
        return LumenResources.contains(id) && (side == null || side == Direction.UP)
                && AstralAdvancedExecution.inputLumenTypes(this).contains(id);
    }
    @Override public boolean canOutputLumen(ResourceLocation id, Direction side) {
        return LumenResources.contains(id) && kind().producesLumen() && id.equals(selectedLumenId()) && (side == null || side == Direction.DOWN);
    }
    private static ILumenHandler.Action nativeAction(Action action) { return action == Action.EXECUTE ? ILumenHandler.Action.EXECUTE : ILumenHandler.Action.SIMULATE; }
    public ILumenHandler nativeLumenHandler(Direction side) {
        return new ILumenHandler() {
            @Override public List<LumenStack> getContainedLumen() { return lumen.getContainedLumen(); }
            @Override public Optional<LumenStack> getContainedLumen(LumenLike type) { return lumen.getContainedLumen(type); }
            @Override public int getCapacity(LumenLike type) { return lumen.getCapacity(type); }
            @Override public int fill(LumenStack offered, ILumenHandler.Action action) {
                return offered.isEmpty() || !live() || !canInputLumen(AstralLumenBuffer.id(offered.getLumen()), side) ? 0 : lumen.fill(offered, action);
            }
            @Override public LumenStack drain(LumenLike type, int amount, ILumenHandler.Action action) {
                return !live() || type == null || !canOutputLumen(AstralLumenBuffer.id(type.asLumen()), side) ? LumenStack.EMPTY : lumen.drain(type, amount, action);
            }
        };
    }
    @Override protected int energySlotX() { return 8; }
    @Override protected int energySlotY() { return kind().producesLumen() ? AstralWorkAreaLayout.LUMEN_ENERGY_Y : AstralWorkAreaLayout.COMPLEX_ENERGY_Y; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler snapshot) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return hasPending() || progress > 0 || !process.isEmpty(); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container); for (var tank : tanks) container.track(SyncableFluidStack.create(tank));
        container.track(SyncableInt.create(() -> status, value -> status = value));
        container.track(SyncableInt.create(() -> LumenResources.channel(selectedLumenId()), value -> syncedType = value));
        container.track(SyncableInt.create(() -> process.getBoolean("manual_harvest") ? 1 : 0, value -> syncedMode = value));
        if (kind().family == AstralAdvancedMachineKind.Family.TREE || kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION
                || kind().family == AstralAdvancedMachineKind.Family.COMBINATION)
            container.track(SyncableBoolean.create(this::isInternalMode, value -> syncedInternal = value));
        for (int i = 0; i < 14; i++) { final int index = i; container.track(SyncableInt.create(() -> (int)getStoredLumen(LumenResources.IDS.get(index)), value -> syncedLumen[index] = Math.clamp(value, 0, LUMEN_CAPACITY))); }
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag(); var savedProcess = process.copy();
        if (kind().family == AstralAdvancedMachineKind.Family.TREE || kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION
                || kind().family == AstralAdvancedMachineKind.Family.COMBINATION)
            savedProcess.putBoolean("internal_mode", isInternalMode());
        data.put("process", savedProcess); data.put("journal", journal.copy()); data.put("lumen", lumen.save());
        ListTag outputs = new ListTag(); for (var stack : pending) outputs.add(saveCountedItemStack(stack, registries)); data.put("paid_outputs", outputs);
        if (operator != null) data.putUUID("operator", operator); data.putBoolean("random_initialized", randomInitialized); data.putLong("random_state", randomState);
        data.putLong("last_work_tick", lastWorkTick); tag.put(STATE_TAG, data);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        // Native item NBT is sparse. A legacy prefix loaded over a live instance must also replace
        // the appended logistics roles, rather than retaining items inserted after that old save.
        int oldSize = switch (kind().family) { case TREE -> 6; case TRANSMUTATION -> 2; default -> -1; };
        if (oldSize > 0) {
            boolean[] present = new boolean[2];
            for (Tag value : tag.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
                int index = Byte.toUnsignedInt(((CompoundTag)value).getByte(SerializationConstants.SLOT)) - oldSize;
                if (index >= 0 && index < present.length) present[index] = true;
            }
            var slots = getInventorySlots(null);
            for (int i = 0; i < present.length; i++) if (!present[i])
                ((BasicInventorySlot)slots.get(oldSize + i)).setStackUnchecked(ItemStack.EMPTY);
        }
        var data = tag.getCompound(STATE_TAG); process = data.getCompound("process").copy(); journal = data.getCompound("journal").copy(); lumen.load(data.getCompound("lumen"));
        if (tag.contains(STATE_TAG, Tag.TAG_COMPOUND) && !process.contains("internal_mode")
                && (kind().family == AstralAdvancedMachineKind.Family.TREE || kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION
                || kind().family == AstralAdvancedMachineKind.Family.COMBINATION))
            process.putBoolean("internal_mode", false);
        pending = new ArrayList<>(); for (Tag entry : data.getList("paid_outputs", Tag.TAG_COMPOUND)) { var stack = loadCountedItemStack((CompoundTag)entry, registries); if (!stack.isEmpty()) pending.add(stack); }
        operator = data.hasUUID("operator") ? data.getUUID("operator") : null;
        randomInitialized = data.getBoolean("random_initialized"); randomState = data.getLong("random_state");
        lastWorkTick = data.contains("last_work_tick") ? data.getLong("last_work_tick") : Long.MIN_VALUE;
        loadGeneration++;
    }
    public enum Status { IDLE, PROCESSING, GROWING, OUTPUT_FULL, NO_FLUID, NO_LUMEN, NO_ENERGY, NO_SKY, NO_PLAYER, NO_CONSTELLATION, NO_RECIPE, INPUT_CHANGED, PAUSED, CANCELED, READY }
    private final class MainInput extends InputInventorySlot {
        MainInput(int role, IContentsListener listener) {
            super(stack -> true, stack -> kind().family != AstralAdvancedMachineKind.Family.CRYSTALLIZATION
                    || process == null || !process.contains("cluster_lumen"), listener,
                    AstralAdvancedMachineKind.slotX(role), AstralAdvancedMachineKind.slotY(role));
        }
        @Override public int getLimit(ItemStack stack) {
            return switch (kind().family) { case GENERATION, ALCHEMY, CRYSTALLIZATION, ATTUNEMENT -> 1; default -> super.getLimit(stack); };
        }
    }
}
