package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.items.WaystoneItem;
import com.Polarice3.Goety.common.ritual.Ritual;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.resource.EnvironmentFluidHost;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.SerializationConstants;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.FluidInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.attachments.containers.fluid.AttachedFluids;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Complete six-family ritual plan, real operator/targets, paid structure profiles and staged costs. */
public final class DarkRitualMatrixBlockEntity extends NativeMagicMachineBlockEntity implements GameEventListener, EnvironmentFluidHost {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.ADVANCED_RITUAL;
    public static final long ENERGY_CAPACITY = 8_000_000L;
    public static final int MODULE_LIBRARY_SIZE = 14;
    private InputInventorySlot activation, source, module, book, igniter;
    private InputInventorySlot[] materials;
    private InputInventorySlot[] moduleLibrary;
    private OutputInventorySlot[] products;
    private FluidInventorySlot vessel;
    private OutputInventorySlot returns;
    private BasicFluidTank medium, secondaryMedium;
    private UUID operator, conversionTarget;
    private List<ItemStack> pending = new ArrayList<>(), expectedState = List.of(), settlement = List.of(), assemblyAfter = List.of();
    private List<Integer> allocation = List.of();
    private ItemStack preparedOutput = ItemStack.EMPTY;
    private String recipeId = "", signature = "";
    private BlockPos locatedStructure;
    private boolean assemblyMode, assembling, updating, fault, sacrifice, searchComplete, completionInFlight, restoring, syncedBusy;
    private long lastTick = Long.MIN_VALUE, contentsRevision, expectedRevision;
    private int selectedProfile, seconds, consumed, experienceTaken, syncedStatus, displayedSoulCost;
    private boolean automaticCrafting, automaticJob;
    private long lastAutomaticAttempt = Long.MIN_VALUE;
    private Status automaticWait = Status.NO_RECIPE;
    private final PositionSource eventSource = new BlockPositionSource(worldPosition);
    private enum Status { IDLE, RUNNING, ASSEMBLING, PAUSED, OFFLINE_OPERATOR, NO_RECIPE, NO_MODULE, ENVIRONMENT, NEED_LIGHT, NEED_SACRIFICE, NO_SOULS, NO_ENERGY, NO_XP, NO_TARGET, OUTPUT_FULL, RECIPE_CHANGED, INVALID_CONFIG, FAULT, MANUAL_REQUIRED }

    public DarkRitualMatrixBlockEntity(BlockPos pos, BlockState state) { super(GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get().builtInRegistryHolder(), pos, state); }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() { return EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID); }
    private void ensureTank(IContentsListener listener) {
        // Keep the original mixed tank at native index 0, including old lava saves/items.
        // The second reserve accepts the other fluid, never a duplicate second bucket of the same type.
        // An unused second tank cannot claim capacity during a multi-tank SIMULATE pass before tank 0 is filled.
        if (medium == null) medium = BasicFluidTank.input(1_000, s -> validMedium(s, secondaryMedium), listener);
        if (secondaryMedium == null) secondaryMedium = BasicFluidTank.input(1_000,
                s -> (!medium.isEmpty() || secondaryMedium != null && !secondaryMedium.isEmpty()) && validMedium(s, medium), listener);
    }
    private static boolean validMedium(FluidStack stack, BasicFluidTank other) {
        return (stack.getFluid() == Fluids.WATER || stack.getFluid() == Fluids.LAVA)
                && (other == null || other.isEmpty() || other.getFluid().getFluid() != stack.getFluid());
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTank(listener); var helper = FluidTankHelper.forSideWithConfig(this); helper.addTank(medium); helper.addTank(secondaryMedium);
        var config = configComponent.getConfig(TransmissionType.FLUID); config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, List.of(medium, secondaryMedium))); config.setCanEject(false);
        for (var side : RelativeSide.values()) config.setDataType(DataType.NONE, side); config.setDataType(DataType.INPUT, RelativeSide.TOP); return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTank(listener); IContentsListener watched = () -> { contentsRevision++; listener.onContentsChanged(); };
        activation = registerLogicalSlot(helper, 0, new SingleInput(0, watched, DarkRitualLayout.ACTIVATION_X, DarkRitualLayout.ACTIVATION_Y));
        materials = new InputInventorySlot[12]; products = new OutputInventorySlot[4];
        List<IInventorySlot> inputs = new ArrayList<>(), outputs = new ArrayList<>(); inputs.add(activation);
        for (int i = 0; i < 12; i++) { materials[i] = registerLogicalSlot(helper, i+1, InputInventorySlot.at(watched, DarkRitualLayout.materialX(i), DarkRitualLayout.materialY(i))); inputs.add(materials[i]); }
        for (int i = 0; i < 4; i++) { products[i] = registerLogicalSlot(helper, 16+i, OutputInventorySlot.at(listener, DarkRitualLayout.productX(i), DarkRitualLayout.productY(i))); outputs.add(products[i]); }
        source = registerLogicalSlot(helper, 20, new SingleInput(1, watched, 8, 44));
        module = registerLogicalSlot(helper, 21, new SingleInput(2, watched, 8, 66));
        book = registerLogicalSlot(helper, 22, new SingleInput(3, watched, 8, 88));
        igniter = registerLogicalSlot(helper, 23, new SingleInput(4, watched, 42, 91));
        vessel = registerLogicalSlot(helper, 24, new EnvironmentVessel(medium, secondaryMedium, listener, 96, 91)); inputs.add(vessel);
        returns = registerLogicalSlot(helper, 25, OutputInventorySlot.at(listener, 114, 91)); outputs.add(returns);
        // Append after every original native slot: old 24-slot block items keep their physical prefix.
        moduleLibrary = new InputInventorySlot[MODULE_LIBRARY_SIZE];
        List<IInventorySlot> retained = new ArrayList<>(List.of(source, module, book, igniter));
        for (int i = 0; i < moduleLibrary.length; i++) {
            moduleLibrary[i] = registerLogicalSlot(helper, 26 + i, new SingleInput(2, watched, 0, 0));
            retained.add(moduleLibrary[i]);
        }
        inputSlot = activation; outputSlot = products[0];
        var config = setupNativeItemIO(inputs, outputs, retained);
        addNativeItemSlotInfo(config, DataType.EXTRA, true, false, retained);
    }
    public boolean canUse(Player actor) { return actor != null && !(actor instanceof FakePlayer) && !actor.isRemoved() && actor.level() == level && actor.distanceToSqr(worldPosition.getCenter()) <= 64 && IBlockSecurityUtils.INSTANCE.canAccess(actor, level, worldPosition, this); }
    private boolean canOperate(ServerPlayer actor, boolean automatic) {
        if (!automatic) return canUse(actor);
        // Opt-in item crafting may run away from the menu, never under a fake/offline/substitute owner.
        return actor != null && actor.getUUID().equals(operator) && !(actor instanceof FakePlayer) && actor.isAlive()
                && !actor.isSpectator() && actor.level() == level
                && IBlockSecurityUtils.INSTANCE.canAccess(actor, level, worldPosition, this);
    }
    private ServerPlayer actor(ServerLevel level) { var actor = operator == null ? null : level.getServer().getPlayerList().getPlayer(operator); return canOperate(actor, automaticJob) ? actor : null; }
    public boolean configure(Player actor, int button) {
        if (!(level instanceof ServerLevel server) || !live(server) || updating || !canUse(actor)) return false;
        if (button == DarkRitualMatrixContainer.CANCEL) { automaticCrafting = false; clearJob(); fault = completionInFlight = false; setChanged(); return true; }
        if (button == DarkRitualMatrixContainer.AUTO) {
            if (!automaticCrafting && busy()) return false;
            automaticCrafting = !automaticCrafting;
            if (automaticCrafting) operator = actor.getUUID();
            setChanged(); return true;
        }
        if (busy()) return false;
        if (!automaticCrafting || button == DarkRitualMatrixContainer.START) {
            // A settings click is not consent to become somebody else's automatic crafting actor.
            if (automaticCrafting && !actor.getUUID().equals(operator)) automaticCrafting = false;
            operator = actor.getUUID();
        }
        if (button == DarkRitualMatrixContainer.MODE) { assemblyMode = !assemblyMode; setChanged(); return true; }
        if (button == DarkRitualMatrixContainer.PREVIOUS || button == DarkRitualMatrixContainer.NEXT) { selectedProfile = Math.floorMod(selectedProfile + (button == DarkRitualMatrixContainer.NEXT ? 1 : -1), DarkRitualStructureModules.Profile.values().length); setChanged(); return true; }
        if (button == DarkRitualMatrixContainer.BIND) return bindTarget((ServerPlayer)actor, server);
        if (button == DarkRitualMatrixContainer.LIGHT) return lightOne((ServerPlayer)actor, server);
        if (button != DarkRitualMatrixContainer.START || !canFunction() || fault) return false;
        updating = true;
        try { return assemblyMode ? startAssembly(server) : startRitual(server, (ServerPlayer)actor); }
        finally { updating = false; }
    }
    private boolean startAssembly(ServerLevel server) {
        var before = physicalState(); long revision = contentsRevision;
        var plan = DarkRitualStructureModules.assemble(getSelectedProfile(), materialState());
        if (plan.isEmpty() || !live(server) || revision != contentsRevision || !matches(before)) return false;
        ItemStack result = DarkRitualStructureModules.create(getSelectedProfile());
        if (!fits(result)) return false;
        assembling = true; assemblyAfter = plan.get(); expectedState = before; expectedRevision = contentsRevision;
        preparedOutput = result; progress = 0; progressRequired = 20; setChanged(); return true;
    }
    private boolean startRitual(ServerLevel server, ServerPlayer actor) { return startRitual(server, actor, false); }
    private boolean startRitual(ServerLevel server, ServerPlayer actor, boolean automatic) {
        if (Ritual.range() < 0 || Ritual.range() > 32 || !pending.isEmpty()) return false;
        var before = physicalState(); long revision = contentsRevision;
        var selected = DarkRitualRecipeBridge.find(server, actor, activation.getStack(), materialState());
        if (selected.isEmpty() || revision != contentsRevision || !live(server) || !matches(before)) return false;
        var view = selected.get(); var assigned = DarkRitualRecipeBridge.allocate(view, materialState());
        if (automatic && !DarkRitualAutomationPolicy.isSafe(view, server)) { automaticWait = Status.MANUAL_REQUIRED; return false; }
        int moduleIndex = matchingModule(view.profile(), server);
        if (moduleIndex < 0) { automaticWait = Status.NO_MODULE; return false; }
        ItemStack selectedModule = before.get(moduleIndex);
        if (assigned.isEmpty() || !DarkRitualExecution.validActivation(server, actor, view, activation.getStack())
                || !DarkRitualExecution.canCreateWorldTarget(server, actor, view)
                || view.kind() == DarkRitualRecipeBridge.Kind.CONVERT && target(server, view) == null) return false;
        if (!DarkRitualEnvironment.qualifies(view.profile(), server, worldPosition, selectedModule, book.getStack(), getRitualMedium(view.profile()))) { automaticWait = Status.ENVIRONMENT; return false; }
        if (GoetyMachineSoulSource.plan(server, source.getStack(), 0, false).isEmpty()) { automaticWait = Status.NO_SOULS; return false; }
        String selectedSignature = DarkRitualRecipeBridge.signature(view, server);
        ItemStack result = DarkRitualExecution.itemResult(server, view, activation.getStack().copy());
        if (!live(server) || !canOperate(actor, automatic) || revision != contentsRevision || !matches(before)) return false;
        if (!fits(result)) { automaticWait = Status.OUTPUT_FULL; return false; }
        long firstTickFee = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (automatic && energyContainer.extract(firstTickFee, Action.SIMULATE, AutomationType.INTERNAL) != firstTickFee) { automaticWait = Status.NO_ENERGY; return false; }
        if (!DarkRitualExecution.acknowledgeApostle(server, actor, view)) return false;
        if (moduleIndex != 14) {
            var after = new ArrayList<>(before);
            after.set(14, selectedModule.copy()); after.set(moduleIndex, before.get(14).copy());
            commitState(server, after);
            if (!live(server) || !settlement.isEmpty() || !matches(after) || !canOperate(actor, automatic)) return false;
            before = physicalState(); revision = contentsRevision;
        }
        automaticJob = automatic;
        recipeId = view.id().toString(); signature = selectedSignature; allocation = assigned.get(); expectedState = before; expectedRevision = contentsRevision;
        preparedOutput = result; seconds = consumed = experienceTaken = 0; sacrifice = searchComplete = false; locatedStructure = null;
        progress = 0; progressRequired = Math.max(1, view.recipe().getDuration()); displayedSoulCost = view.recipe().getSoulCost(); setChanged(); return true;
    }
    private int matchingModule(DarkRitualStructureModules.Profile profile, ServerLevel server) {
        int firstMatching = -1;
        var state = physicalState();
        for (int slot = 14; slot < state.size(); slot++) {
            if (slot == 15 || slot == 16 || DarkRitualStructureModules.profile(state.get(slot)).filter(value -> value == profile).isEmpty()) continue;
            if (firstMatching < 0) firstMatching = slot;
            if (DarkRitualEnvironment.qualifies(profile, server, worldPosition, state.get(slot), book.getStack(), getRitualMedium(profile))) return slot;
        }
        return firstMatching;
    }
    private boolean bindTarget(ServerPlayer actor, ServerLevel server) {
        int range = Ritual.range(); if (range < 0 || range > 32) return false;
        Vec3 start = actor.getEyePosition(), end = start.add(actor.getLookAngle().scale(range + 8D));
        Mob selected = null; double closest = Double.POSITIVE_INFINITY;
        for (var mob : server.getEntitiesOfClass(Mob.class, new AABB(worldPosition).inflate(range))) {
            var hit = mob.getBoundingBox().inflate(.15D).clip(start, end);
            if (hit.isPresent() && actor.hasLineOfSight(mob) && hit.get().distanceToSqr(start) < closest) { selected = mob; closest = hit.get().distanceToSqr(start); }
        }
        if (selected == null) return false; conversionTarget = selected.getUUID(); setChanged(); return true;
    }
    private boolean lightOne(ServerPlayer actor, ServerLevel server) {
        var profile = DarkRitualStructureModules.profile(module.getStack());
        if (profile.isEmpty() || !profile.get().usesLamps() || !igniter.getStack().is(Items.FLINT_AND_STEEL) || igniter.getCount() != 1) return false;
        int lights = DarkRitualStructureModules.lights(module.getStack()); if (lights == 15) return false;
        var before = physicalState(); long revision = contentsRevision; var tool = igniter.getStack().copy();
        updating = true;
        try {
            // One lamp per native durability call. A final-durability tool cannot ignite four lamps for one break.
            tool.hurtAndBreak(1, server, actor, ignored -> { });
            if (!live(server) || revision != contentsRevision || !matches(before) || !canUse(actor)) return false;
            int index = Integer.numberOfTrailingZeros(~lights & 15);
            var after = new ArrayList<>(before); after.set(14, DarkRitualStructureModules.withLights(module.getStack(), lights | 1 << index)); after.set(16, tool);
            settlement = List.copyOf(after); setChanged(); applySettlement(server); return true;
        } finally { updating = false; }
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !live(server)) return changed;
            if (!settlement.isEmpty()) applySettlement(server);
            if (!live(server)) return changed;
            vessel.fillTank(returns); if (!live(server)) return changed;
            changed |= flush(server); if (!live(server)) return changed;
            if (restoring) { restoring = false; expectedRevision = contentsRevision; if (busy() && !matches(expectedState)) { clearJob(); return finish(true, false, Status.RECIPE_CHANGED); } }
            if (fault || completionInFlight) return finish(changed, false, Status.FAULT);
            if (!canFunction()) return finish(changed, false, Status.PAUSED);
            if (!busy()) {
                if (!automaticCrafting || assemblyMode) return finish(changed, false, Status.IDLE);
                if (!pending.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
                var bound = operator == null ? null : server.getServer().getPlayerList().getPlayer(operator);
                if (!canOperate(bound, true)) return finish(changed, false, Status.OFFLINE_OPERATOR);
                if (lastAutomaticAttempt == server.getGameTime()) return changed;
                lastAutomaticAttempt = server.getGameTime(); automaticWait = Status.NO_RECIPE;
                if (!startRitual(server, bound, true)) return finish(changed, false, automaticWait);
                changed = true;
            }
            if (contentsRevision != expectedRevision || !matches(expectedState)) { clearJob(); return finish(true, false, Status.RECIPE_CHANGED); }
            if (!pending.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            if (lastTick == server.getGameTime()) return changed; lastTick = server.getGameTime();
            if (assembling) return tickAssembly(server);
            ServerPlayer actor = actor(server); if (actor == null) return finish(changed, false, Status.OFFLINE_OPERATOR);
            if (Ritual.range() < 0 || Ritual.range() > 32) return finish(changed, false, Status.INVALID_CONFIG);
            var current = DarkRitualRecipeBridge.byId(server.getRecipeManager(), recipeId);
            if (current.isEmpty() || !signature.equals(DarkRitualRecipeBridge.signature(current.get(), server))) { clearJob(); return finish(true, false, Status.RECIPE_CHANGED); }
            if (!mayWork(server, actor)) return changed;
            var view = current.get();
            if (automaticJob && !DarkRitualAutomationPolicy.isSafe(view, server)) { clearJob(); return finish(true, false, Status.MANUAL_REQUIRED); }
            if (!DarkRitualExecution.validActivation(server, actor, view, activation.getStack())) { clearJob(); return finish(true, false, Status.RECIPE_CHANGED); }
            if (!DarkRitualEnvironment.qualifies(view.profile(), server, worldPosition, module.getStack(), book.getStack(), getRitualMedium(view.profile()))) {
                // A real prerequisite has gone away, not a reason to refund already consumed ingredients/souls/XP.
                clearJob(); return finish(true, false, Status.ENVIRONMENT);
            }
            if (view.kind() == DarkRitualRecipeBridge.Kind.LOCATE && !searchComplete) {
                // Native radius is 100. Use the real server-thread locator, no synthetic map or permanent chunk ticket.
                locatedStructure = server.findNearestMapStructure(view.recipe().getStructureTag(), worldPosition, 100, true); searchComplete = true;
                if (!mayWork(server, actor)) return changed;
                if (locatedStructure == null) { clearJob(); return finish(true, false, Status.NO_TARGET); }
                setChanged();
            }
            if (view.recipe().requiresSacrifice() && !sacrifice) return finish(changed, false, Status.NEED_SACRIFICE);
            if (view.kind() == DarkRitualRecipeBridge.Kind.CONVERT && target(server, view) == null) { clearJob(); return finish(true, false, Status.NO_TARGET); }
            if (seconds >= view.recipe().getDuration() && experienceTaken >= DarkRitualExecution.levelCost(view, activation.getStack())) {
                // A save inside the last soul-slot listener can precede its due material debits.
                // Resume those local debits before completion, without buying the last soul step again.
                if(!consumeDue(server,actor,view))return true;
                return complete(server, actor, view);
            }
            var debit = server.getGameTime() % 20 == 0 ? GoetyMachineSoulSource.plan(server, source.getStack(), view.recipe().getSoulCost(), false) : Optional.<GoetyMachineSoulSource.Debit>empty();
            if (GoetyMachineSoulSource.souls(server, source.getStack()) <= 0 || server.getGameTime() % 20 == 0 && debit.isEmpty()) { clearJob(); return finish(true, false, Status.NO_SOULS); }
            if (view.kind() == DarkRitualRecipeBridge.Kind.ENCHANT && experienceTaken < DarkRitualExecution.levelCost(view, activation.getStack()) && actor.experienceLevel <= 1) { clearJob(); return finish(true, false, Status.NO_XP); }
            if (!pay(server, BASE_ENERGY_PER_TICK)) return finish(changed, false, Status.NO_ENERGY);
            if (!mayWork(server, actor)) return changed;
            if (debit.isPresent()) {
                if (!debit.get().matches(source.getStack())) { clearJob(); return finish(true, false, Status.RECIPE_CHANGED); }
                seconds++; progress = seconds; var after = physicalState(); var mutable = new ArrayList<>(after); mutable.set(13, debit.get().replacement().copy());
                commitState(server, mutable);
                try { debit.get().notifyOwner(); } catch (RuntimeException failure) { fault = true; MekanismMagic.LOGGER.error("Dark ritual soul settlement failed at {}; replay disabled", worldPosition, failure); }
                if (!mayWork(server, actor)) return true;
            }
            int levelCost = DarkRitualExecution.levelCost(view, activation.getStack());
            if (experienceTaken < levelCost && server.getGameTime() % 10 == 0) {
                experienceTaken++; setChanged(); actor.giveExperienceLevels(-1); if (!mayWork(server, actor)) return true;
            }
            if(!consumeDue(server,actor,view))return true;
            if (seconds >= view.recipe().getDuration() && experienceTaken >= levelCost) return complete(server, actor, view);
            return finish(true, true, Status.RUNNING);
        } finally { updating = false; }
    }
    private boolean consumeDue(ServerLevel server,ServerPlayer actor,DarkRitualRecipeBridge.View view){
        int total=allocation.size();float interval=view.recipe().getDurationPerIngredient();
        int due=interval<=0?total:Math.min(total,(int)Math.floor(seconds/(double)interval));
        while(consumed<due){
            int slot=allocation.get(consumed);ItemStack item=materials[slot].getStack().copyWithCount(1);
            ItemStack remainder=item.getCraftingRemainingItem();
            if(!mayWork(server,actor))return false;
            var after=new ArrayList<>(physicalState());var material=after.get(1+slot).copy();material.shrink(1);after.set(1+slot,material);
            consumed++;if(!remainder.isEmpty())pending.add(remainder.copy());commitState(server,after);
            if(!mayWork(server,actor))return false;
        }
        return true;
    }
    private boolean tickAssembly(ServerLevel server) {
        if (!fits(preparedOutput)) return finish(false, false, Status.OUTPUT_FULL);
        if (!pay(server, MagicMachineEnergyProfiles.ASSEMBLY)) return finish(false, false, Status.NO_ENERGY);
        if (!live(server) || !matches(expectedState)) return false;
        if (++progress < 20) return finish(true, true, Status.ASSEMBLING);
        var after = new ArrayList<>(physicalState()); for (int i = 0; i < 12; i++) after.set(i+1, assemblyAfter.get(i).copy());
        pending.add(preparedOutput.copy()); clearJob(); commitState(server, after); return finish(true, true, Status.ASSEMBLING);
    }
    private boolean complete(ServerLevel server, ServerPlayer actor, DarkRitualRecipeBridge.View view) {
        if (!mayWork(server, actor) || !fits(preparedOutput) || !DarkRitualExecution.canCreateWorldTarget(server, actor, view)) return finish(false, false, Status.OUTPUT_FULL);
        if (consumed != allocation.size()) { fault = true; return finish(true, false, Status.FAULT); }
        var convert = target(server, view);
        if (view.kind() == DarkRitualRecipeBridge.Kind.CONVERT && convert == null) return finish(false, false, Status.NO_TARGET);
        if (view.kind() == DarkRitualRecipeBridge.Kind.TELEPORT) { var destination = WaystoneItem.getPosition(activation.getStack()); if (destination == null || destination.dimension() != server.dimension() || !server.hasChunkAt(destination.pos())) return finish(false, false, Status.NO_TARGET); }
        if (view.kind() == DarkRitualRecipeBridge.Kind.LOCATE) {
            if (locatedStructure == null || java.util.Arrays.stream(products).noneMatch(IInventorySlot::isEmpty)) return finish(false, false, Status.OUTPUT_FULL);
            preparedOutput = DarkRitualExecution.locationResult(server, view, locatedStructure);
            if (!mayWork(server, actor) || !matches(expectedState)) return true;
        }
        ItemStack activationPaid = activation.getStack().copyWithCount(1), outputPaid = preparedOutput.copy();
        boolean wasAutomatic = automaticJob;
        var after = new ArrayList<>(physicalState()); after.set(0, ItemStack.EMPTY);
        if (view.profile().usesLamps()) after.set(14, DarkRitualStructureModules.withLights(module.getStack(), 0));
        // Reserve paid physical items and all debits before callbacks, then arm a no-replay marker for world effects.
        if (!outputPaid.isEmpty()) pending.add(outputPaid);
        completionInFlight = true; clearJob(); commitState(server, after);
        if (!live(server)) return true;
        try {
            if (!outputPaid.isEmpty()) outputPaid.onCraftedBy(server, actor, 1);
            if (live(server) && DarkRitualExecution.finishEffects(server, worldPosition, actor, view, () -> live(server) && canOperate(actor, wasAutomatic)))
                DarkRitualExecution.worldResult(server, worldPosition, actor, view, activationPaid, convert);
            completionInFlight = false;
        } catch (RuntimeException failure) { fault = true; MekanismMagic.LOGGER.error("Dark ritual completion failed at {}; world callback will not replay", worldPosition, failure); }
        setChanged(); return finish(true, !fault, fault ? Status.FAULT : Status.RUNNING);
    }
    private Mob target(ServerLevel server, DarkRitualRecipeBridge.View view) {
        if (view.kind() != DarkRitualRecipeBridge.Kind.CONVERT || conversionTarget == null) return null;
        var entity = server.getEntity(conversionTarget); int range = Ritual.range();
        return entity instanceof Mob mob && mob.isAlive() && !mob.isRemoved() && new AABB(worldPosition).inflate(range).intersects(mob.getBoundingBox())
                && DarkRitualExecution.validConversionTarget(view,mob) ? mob : null;
    }
    private boolean pay(ServerLevel server, int base) {
        long fee = MekanismUtils.getEnergyPerTick(this, base);
        if (energyContainer.extract(fee, Action.SIMULATE, AutomationType.INTERNAL) != fee || !live(server) || !matches(expectedState)) return false;
        long paid = energyContainer.extract(fee, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid != fee) { refundProcessingEnergy(paid); return false; } return true;
    }
    private boolean fits(ItemStack stack) {
        if (stack.isEmpty()) return true;
        ItemStack remaining = stack.copy(); for (var slot : products) remaining = slot.insertItem(remaining, Action.SIMULATE, AutomationType.INTERNAL); return remaining.isEmpty();
    }
    private boolean flush(ServerLevel server) {
        boolean changed = false;
        while (!pending.isEmpty() && live(server)) {
            ItemStack current = pending.getFirst(); boolean advanced = false;
            for (var output : products) {
                ItemStack rejected = output.insertItem(current, Action.SIMULATE, AutomationType.INTERNAL); int accepted = current.getCount()-rejected.getCount();
                if (accepted <= 0 || !live(server)) continue;
                if (accepted == current.getCount()) pending.removeFirst(); else pending.set(0, current.copyWithCount(current.getCount()-accepted));
                var leftover = output.insertItem(current.copyWithCount(accepted), Action.EXECUTE, AutomationType.INTERNAL); if (!leftover.isEmpty()) pending.addFirst(leftover.copy());
                changed = advanced = true; break;
            }
            if (!advanced) break;
        }
        return changed;
    }
    private void commitState(ServerLevel server, List<ItemStack> after) { settlement = List.copyOf(after); expectedState = List.copyOf(after.stream().map(ItemStack::copy).toList()); setChanged(); applySettlement(server); }
    private void applySettlement(ServerLevel server) {
        if (settlement.size() != 17 + MODULE_LIBRARY_SIZE) { fault = true; return; }
        var after = settlement; var slots = physicalSlots();
        for (int i = 0; i < slots.size(); i++) { slots.get(i).setStackUnchecked(after.get(i).copy()); if (!live(server)) return; }
        settlement = List.of(); expectedRevision = contentsRevision;
    }
    private List<InputInventorySlot> physicalSlots() { List<InputInventorySlot> slots = new ArrayList<>(); slots.add(activation); java.util.Collections.addAll(slots,materials); slots.add(source); slots.add(module); slots.add(book); slots.add(igniter); java.util.Collections.addAll(slots,moduleLibrary); return slots; }
    private List<ItemStack> physicalState() { return physicalSlots().stream().map(slot -> slot.getStack().copy()).toList(); }
    private List<ItemStack> materialState() { return java.util.Arrays.stream(materials).map(slot -> slot.getStack().copy()).toList(); }
    private boolean matches(List<ItemStack> expected) { var actual = physicalSlots(); if (expected.size() != actual.size()) return false; for (int i=0;i<actual.size();i++) if (!ItemStack.matches(expected.get(i), actual.get(i).getStack())) return false; return true; }
    private boolean live(ServerLevel server) { return !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    private boolean mayWork(ServerLevel server, ServerPlayer actor) { return live(server) && canFunction() && canOperate(actor, automaticJob) && !fault && matches(expectedState) && expectedRevision == contentsRevision; }
    private boolean busy() { return assembling || !recipeId.isEmpty(); }
    private void clearJob() { recipeId = signature = ""; automaticJob = false; assembling = sacrifice = searchComplete = false; seconds = consumed = experienceTaken = progress = 0; progressRequired = 1; allocation = List.of(); assemblyAfter = expectedState = List.of(); preparedOutput = ItemStack.EMPTY; locatedStructure = null; }
    private boolean finish(boolean changed, boolean active, Status next) { if (syncedStatus != next.ordinal()) { syncedStatus = next.ordinal(); changed = true; } if(changed)setChanged(); return finishServerUpdate(changed, active); }
    @Override public PositionSource getListenerSource() { return eventSource; }
    @Override public int getListenerRadius() { int range = Ritual.sacrificeDetectionRange(); return range < 0 || range > 32 ? 0 : range; }
    @Override public DeliveryMode getDeliveryMode() { return DeliveryMode.BY_DISTANCE; }
    @Override public boolean handleGameEvent(ServerLevel server, Holder<GameEvent> event, GameEvent.Context context, Vec3 pos) {
        if (!live(server) || recipeId.isEmpty() || sacrifice || !event.is(GameEvent.ENTITY_DIE) || !(context.sourceEntity() instanceof LivingEntity entity) || entity.isAlive()) return false;
        var current = DarkRitualRecipeBridge.byId(server.getRecipeManager(), recipeId);
        if (current.isPresent() && current.get().recipe().requiresSacrifice() && entity.getType().is(current.get().recipe().getEntityToSacrifice())
                && pos.distanceToSqr(worldPosition.getCenter()) <= (double)getListenerRadius()*getListenerRadius()) { sacrifice = true; setChanged(); return true; } return false;
    }
    public IInventorySlot getMaterialSlot(int index) { return materials[index]; }
    public IInventorySlot getActivationSlot() { return activation; }
    public IInventorySlot getSoulSourceSlot() { return source; }
    public IInventorySlot getStructureModuleSlot() { return module; }
    public IInventorySlot getModuleLibrarySlot(int index) { return moduleLibrary[index]; }
    public int getModuleLibrarySize() { return MODULE_LIBRARY_SIZE; }
    public boolean isAutomaticCraftingEnabled() { return automaticCrafting; }
    public IInventorySlot getBookSlot() { return book; }
    public IInventorySlot getIgniterSlot() { return igniter; }
    public BasicFluidTank getWorkingMedium() { return medium; }
    public BasicFluidTank getSecondaryMedium() { return secondaryMedium; }
    @Override public List<IExtendedFluidTank> getEnvironmentFluidTanks() { return List.of(medium, secondaryMedium); }
    public FluidStack getRitualMedium(DarkRitualStructureModules.Profile profile) {
        var required = switch (profile) { case FORGE -> Fluids.LAVA; case DEEP -> Fluids.WATER; default -> Fluids.EMPTY; };
        if (required == Fluids.EMPTY) return FluidStack.EMPTY;
        for (var tank : getEnvironmentFluidTanks()) if (tank.getFluid().getFluid() == required) return tank.getFluid().copy();
        return FluidStack.EMPTY;
    }
    @Override public void applyFluidTanks(DataComponentInput input, List<IExtendedFluidTank> tanks, AttachedFluids attached) {
        if (tanks.size() == 2 && attached.containers().size() == 1) {
            // Old block items carry one implicit native fluid component, sometimes without BE data.
            // Treat it as authoritative, not additive, so repeated component application cannot duplicate it.
            tanks.get(1).setStack(FluidStack.EMPTY);
            tanks.getFirst().setStackUnchecked(attached.containers().getFirst().copy());
        } else super.applyFluidTanks(input, tanks, attached);
    }
    @Override public void applyInventorySlots(DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        if (slots.size() == 24 + MODULE_LIBRARY_SIZE && attached.containers().size() == 24) {
            for (int i = 0; i < slots.size(); i++) {
                var restored = i < 24 ? attached.containers().get(i).copy() : ItemStack.EMPTY;
                if (slots.get(i) instanceof mekanism.common.inventory.slot.BasicInventorySlot nativeSlot) nativeSlot.setStackUnchecked(restored);
                else slots.get(i).setStack(restored);
            }
        } else super.applyInventorySlots(input, slots, attached);
    }
    public List<ItemStack> getPendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    public boolean isAssemblyMode() { return assemblyMode; }
    public boolean isBusy() { return level != null && level.isClientSide ? syncedBusy : busy(); }
    public int getSoulCost() { return displayedSoulCost; }
    public int getConsumedMaterials() { return consumed; }
    public int getExperienceTaken() { return experienceTaken; }
    public boolean isSacrificeProvided() { return sacrifice; }
    public DarkRitualStructureModules.Profile getSelectedProfile() { return DarkRitualStructureModules.Profile.values()[Math.clamp(selectedProfile,0,DarkRitualStructureModules.Profile.values().length-1)]; }
    public String getStatusKey() { return "gui.mekanism_magic.dark_ritual.status."+Status.values()[Math.clamp(syncedStatus,0,Status.values().length-1)].name().toLowerCase(Locale.ROOT); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container); container.track(SyncableFluidStack.create(medium)); container.track(SyncableFluidStack.create(secondaryMedium));
        container.track(SyncableBoolean.create(() -> assemblyMode, value -> assemblyMode=value)); container.track(SyncableBoolean.create(this::busy, value -> syncedBusy=value));
        container.track(SyncableBoolean.create(() -> automaticCrafting, value -> automaticCrafting=value));
        container.track(SyncableInt.create(() -> selectedProfile,value -> selectedProfile=value)); container.track(SyncableInt.create(() -> syncedStatus,value -> syncedStatus=value)); container.track(SyncableInt.create(() -> displayedSoulCost,value -> displayedSoulCost=value));
        container.track(SyncableInt.create(() -> consumed,value -> consumed=value)); container.track(SyncableInt.create(() -> experienceTaken,value -> experienceTaken=value)); container.track(SyncableBoolean.create(() -> sacrifice,value -> sacrifice=value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag state=new CompoundTag(); if(operator!=null)state.putUUID("operator",operator); if(conversionTarget!=null)state.putUUID("target",conversionTarget);
        state.putBoolean("assembly_mode",assemblyMode);state.putBoolean("assembling",assembling);state.putInt("profile",selectedProfile);state.putBoolean("fault",fault);state.putBoolean("completion_in_flight",completionInFlight);
        state.putBoolean("automatic_crafting",automaticCrafting);state.putBoolean("automatic_job",automaticJob);
        state.putString("recipe",recipeId);state.putString("signature",signature);state.putInt("seconds",seconds);state.putInt("consumed",consumed);state.putInt("xp_taken",experienceTaken);state.putBoolean("sacrifice",sacrifice);state.putBoolean("search_complete",searchComplete);
        if(locatedStructure!=null)state.putLong("located_structure",locatedStructure.asLong());state.putLong("last_tick",lastTick);state.putInt("progress",progress);state.putInt("required",progressRequired);
        state.put("prepared",saveCountedItemStack(preparedOutput,registries));state.put("expected",saveItems(expectedState,registries));state.put("settlement",saveItems(settlement,registries));state.put("pending",saveItems(pending,registries));state.put("assembly_after",saveItems(assemblyAfter,registries));state.putIntArray("allocation",allocation.stream().mapToInt(Integer::intValue).toArray());tag.put("goety_dark_ritual",state);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        // Native sparse tank NBT does not clear missing indices on an already live instance.
        // Loading a single-reserve/empty snapshot must replace, not merge with later fluid contents.
        boolean[] stored = new boolean[2];
        for (var value : tag.getList(SerializationConstants.FLUID_TANKS, Tag.TAG_COMPOUND)) {
            var tankTag = (CompoundTag)value;
            int index = tankTag.getInt(SerializationConstants.TANK);
            if (index >= 0 && index < stored.length && tankTag.contains(SerializationConstants.STORED, Tag.TAG_COMPOUND)) stored[index] = true;
        }
        if (!stored[0]) medium.setStackUnchecked(FluidStack.EMPTY);
        if (!stored[1]) secondaryMedium.setStackUnchecked(FluidStack.EMPTY);
        boolean[] libraryStored = new boolean[MODULE_LIBRARY_SIZE];
        for (var value : tag.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
            int nativeIndex = Byte.toUnsignedInt(((CompoundTag)value).getByte(SerializationConstants.SLOT));
            if (nativeIndex >= 24 && nativeIndex < 24 + MODULE_LIBRARY_SIZE) libraryStored[nativeIndex - 24] = true;
        }
        for (int i = 0; i < MODULE_LIBRARY_SIZE; i++) if (!libraryStored[i]) moduleLibrary[i].setStackUnchecked(ItemStack.EMPTY);
        var state=tag.getCompound("goety_dark_ritual");operator=state.hasUUID("operator")?state.getUUID("operator"):null;conversionTarget=state.hasUUID("target")?state.getUUID("target"):null;
        assemblyMode=state.getBoolean("assembly_mode");assembling=state.getBoolean("assembling");selectedProfile=Math.clamp(state.getInt("profile"),0,DarkRitualStructureModules.Profile.values().length-1);fault=state.getBoolean("fault");completionInFlight=state.getBoolean("completion_in_flight");
        automaticCrafting=state.getBoolean("automatic_crafting");automaticJob=state.getBoolean("automatic_job");
        recipeId=state.getString("recipe");signature=state.getString("signature");seconds=Math.max(0,state.getInt("seconds"));consumed=Math.max(0,state.getInt("consumed"));experienceTaken=Math.max(0,state.getInt("xp_taken"));sacrifice=state.getBoolean("sacrifice");searchComplete=state.getBoolean("search_complete");locatedStructure=state.contains("located_structure")?BlockPos.of(state.getLong("located_structure")):null;lastTick=state.contains("last_tick")?state.getLong("last_tick"):Long.MIN_VALUE;progress=Math.max(0,state.getInt("progress"));progressRequired=Math.max(1,state.getInt("required"));
        preparedOutput=loadCountedItemStack(state.getCompound("prepared"),registries);expectedState=readItems(state.getList("expected",Tag.TAG_COMPOUND),registries);settlement=readItems(state.getList("settlement",Tag.TAG_COMPOUND),registries);pending=new ArrayList<>(readItems(state.getList("pending",Tag.TAG_COMPOUND),registries));assemblyAfter=readItems(state.getList("assembly_after",Tag.TAG_COMPOUND),registries);allocation=java.util.Arrays.stream(state.getIntArray("allocation")).boxed().toList();restoring=true;
        expectedState=extendLegacyState(expectedState);settlement=extendLegacyState(settlement);
        if(busy()&&expectedState.size()!=17+MODULE_LIBRARY_SIZE||!settlement.isEmpty()&&settlement.size()!=17+MODULE_LIBRARY_SIZE||assembling&&assemblyAfter.size()!=12||allocation.size()>12||allocation.stream().anyMatch(i->i<0||i>=12)||allocation.stream().distinct().count()!=allocation.size()||consumed>allocation.size())fault=true;
    }
    private List<ItemStack> extendLegacyState(List<ItemStack> saved) {
        if (saved.size() != 17) return saved;
        var extended = new ArrayList<>(saved);
        for (var slot : moduleLibrary) extended.add(slot.getStack().copy());
        return List.copyOf(extended);
    }
    private static ListTag saveItems(List<ItemStack> items,HolderLookup.Provider registries){ListTag result=new ListTag();for(var stack:items)result.add(saveCountedItemStack(stack,registries));return result;}
    private static List<ItemStack> readItems(ListTag tags,HolderLookup.Provider registries){List<ItemStack> result=new ArrayList<>();for(var tag:tags)result.add(loadCountedItemStack((CompoundTag)tag,registries));return List.copyOf(result);}
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory){return Optional.empty();}
    @Override protected int baseEnergyPerTick(){return BASE_ENERGY_PER_TICK;}
    @Override protected int energySlotX(){return 8;}
    @Override protected int energySlotY(){return 22;}
    @Override public boolean mekanismMagicSupportsPatternAutomation(){return false;}
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs,List<IMekanismMagicAutomation.PatternStack> outputs){return Optional.empty();}
    @Override public boolean mekanismMagicIsBusy(){return busy()||!pending.isEmpty();}
    /** One real container slot; pin each native container transaction to one reserve throughout its callbacks. */
    private static final class EnvironmentVessel extends FluidInventorySlot {
        private final IExtendedFluidTank first, second;
        private IExtendedFluidTank active;
        EnvironmentVessel(IExtendedFluidTank first, IExtendedFluidTank second, IContentsListener listener, int x, int y) {
            super(first, stack -> false, getFillPredicate(first).or(getFillPredicate(second)), listener, x, y);
            this.first = first; this.second = second;
        }
        @Override public IExtendedFluidTank getFluidTank() { return active == null ? first : active; }
        @Override public void fillTank(IInventorySlot output) {
            if (active != null) return;
            try {
                for (var tank : List.of(first, second)) {
                    if (isEmpty()) break;
                    active = tank;
                    super.fillTank(output);
                }
            } finally { active = null; }
        }
    }
    private static final class SingleInput extends InputInventorySlot {
        SingleInput(int role,IContentsListener listener,int x,int y){super(stack->switch(role){case 1->GoetyMachineSoulSource.accepts(stack);case 2->DarkRitualStructureModules.profile(stack).isPresent();case 3->stack.is(ItemTags.LECTERN_BOOKS);case 4->stack.is(Items.FLINT_AND_STEEL);default->true;},stack->true,listener,x,y);}
        @Override public int getLimit(ItemStack stack){return 1;}
    }
}
