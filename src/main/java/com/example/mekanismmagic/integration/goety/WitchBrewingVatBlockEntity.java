package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.BrewUtils;
import com.Polarice3.Goety.utils.ModPotionUtil;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableInt;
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
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Objects;
import java.util.UUID;

/** One internal full cauldron plus real candlestick/cage source. No fake native BE or fake player. */
public final class WitchBrewingVatBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 4_000_000;
    public static final int HEAT_TICKS = 100, WATER_CAPACITY = 1_000;
    public static final String STATE_TAG = "goety_witch_brewing_vat";
    private BasicFluidTank waterTank;
    private InputInventorySlot feed, takeWith, soulSource;
    private InputInventorySlot[] poles;
    private FluidInventorySlot waterVessel;
    private OutputInventorySlot returns;
    private WitchBrewingVatBatch batch = new WitchBrewingVatBatch();
    private ItemStack preparedPortion = ItemStack.EMPTY, pendingOutput = ItemStack.EMPTY;
    private Ingredient preparedTakeWith = Ingredient.EMPTY;
    private final List<ItemStack> pendingReturns = new ArrayList<>();
    private int waterLevel, heatTicks, syncedStatus;
    private UUID operator;
    private long lastWorkTick = Long.MIN_VALUE, validatedRevision = Long.MIN_VALUE;
    private boolean updating, interacting;
    private boolean recipeChanged;
    private boolean invalidSavedState;
    private boolean automaticCraftJob;
    private long loadEpoch;

    public WitchBrewingVatBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected EnumSet<TransmissionType> nativeTransmissions() { return EnumSet.of(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID); }
    private void ensureTank(IContentsListener listener) {
        if (waterTank == null) waterTank = BasicFluidTank.input(WATER_CAPACITY, stack -> stack.getFluid() == Fluids.WATER, listener);
    }
    @Override protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        ensureTank(listener); var helper = FluidTankHelper.forSideWithConfig(this); helper.addTank(waterTank);
        var config = configComponent.getConfig(TransmissionType.FLUID);
        config.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, waterTank)); config.setCanEject(false);
        for (var side : RelativeSide.values()) config.setDataType(DataType.NONE, side);
        config.setDataType(DataType.INPUT, RelativeSide.TOP); return helper.build();
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        ensureTank(listener);
        feed = registerLogicalSlot(helper, WitchBrewingVatLayout.FEED, InputInventorySlot.at(listener, 52, 30));
        takeWith = registerLogicalSlot(helper, WitchBrewingVatLayout.TAKE_WITH, InputInventorySlot.at(listener, 80, 30));
        waterVessel = registerLogicalSlot(helper, WitchBrewingVatLayout.WATER_VESSEL, FluidInventorySlot.fill(waterTank, listener, 52, 68));
        soulSource = registerLogicalSlot(helper, WitchBrewingVatLayout.SOUL_SOURCE, new SingleRetainedSlot(true, listener, 8, 64));
        poles = new InputInventorySlot[3];
        for (int i = 0; i < 3; i++) poles[i] = registerLogicalSlot(helper, WitchBrewingVatLayout.FIRST_POLE + i,
                new SingleRetainedSlot(false, listener, WitchBrewingVatLayout.poleX(i), 68));
        outputSlot = registerLogicalSlot(helper, WitchBrewingVatLayout.PRODUCT, OutputInventorySlot.at(listener, 146, 30));
        returns = registerLogicalSlot(helper, WitchBrewingVatLayout.RETURN, OutputInventorySlot.at(listener, 80, 68));
        inputSlot = feed;
        setupNativeItemIO(List.of(feed, takeWith, waterVessel, soulSource, poles[0], poles[1], poles[2]), List.of(outputSlot, returns), List.of());
    }
    @Override protected boolean onUpdateServer() {
        if (updating || interacting || !(level instanceof ServerLevel server) || !live(server)) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!live(server)) return changed;
            waterVessel.fillTank(returns);
            if (!live(server)) return changed;
            changed |= flushPaid(server);
            if (!live(server)) return changed;
            if (!canFunction()) return finish(changed, false, Status.PAUSED);
            if (lastWorkTick == server.getGameTime()) return changed;
            lastWorkTick = server.getGameTime();
            if (waterLevel == 0 && batch.mode == WitchBrewingVatBatch.Mode.IDLE && pendingOutput.isEmpty()
                    && waterTank.getFluidAmount() >= WATER_CAPACITY && waterTank.getFluid().getFluid() == Fluids.WATER) {
                var expected = waterTank.getFluid().copyWithAmount(WATER_CAPACITY);
                var water = waterTank.extract(WATER_CAPACITY, Action.SIMULATE, AutomationType.INTERNAL);
                if (!mayWork(server)) return changed;
                if (water.getAmount() == WATER_CAPACITY && water.getFluid() == Fluids.WATER
                        && FluidStack.isSameFluidSameComponents(expected, waterTank.getFluid())) {
                    var consumed = waterTank.extract(WATER_CAPACITY, Action.EXECUTE, AutomationType.INTERNAL);
                    if (consumed.getAmount() == WATER_CAPACITY && consumed.getFluid() == Fluids.WATER
                            && FluidStack.isSameFluidSameComponents(expected, consumed)) { waterLevel = 3; changed = true; }
                    else if (!consumed.isEmpty()) {
                        // Preserve even an invalid loaded/reentrant fluid rather than deleting it
                        // through the water-only admission validator during an attempted refund.
                        if (waterTank.isEmpty()) waterTank.setStackUnchecked(consumed);
                        else waterTank.insert(consumed, Action.EXECUTE, AutomationType.INTERNAL);
                    }
                }
            }
            if (!mayWork(server)) return changed;
            if (invalidSavedState) return finish(changed, false, Status.RECIPE_CHANGED);
            if (waterLevel <= 0) return finish(changed, false, Status.NO_WATER);
            // Native heat is 100 world ticks, not an invented recipe duration or speed-upgradable soul source.
            if (heatTicks < HEAT_TICKS) {
                long fee = payTick(server);
                if (fee < 0) return finish(changed, false, Status.NO_ENERGY);
                heatTicks++; changed = true;
                return finish(changed, true, Status.HEATING);
            }
            if (!batch.stirring && waterLevel == 3 && (batch.mode == WitchBrewingVatBatch.Mode.IDLE
                    || batch.mode == WitchBrewingVatBatch.Mode.BREWING || batch.mode == WitchBrewingVatBatch.Mode.CRAFTING) && !feed.isEmpty()) {
                changed |= feedOne(server, feed.getStack(), feed::getStack, () -> feed.shrinkStack(1, Action.EXECUTE));
                if (!live(server)) return changed;
            }
            if (!batch.stirring && batch.mode == WitchBrewingVatBatch.Mode.CRAFTING && waterLevel == 3
                    && !invalidSavedState && pendingOutput.isEmpty()
                    && WitchBrewingVatRecipeBridge.findCraft(server, batch.craftInputs(), batch.craftRecipe, false).isPresent()) {
                changed |= prepareStir(server, null, true);
                if (!live(server)) return changed;
            }
            if (batch.stirring) {
                long workEpoch = loadEpoch; var workingBatch = batch;
                boolean valid = definitionValid(server);
                if (loadEpoch != workEpoch || batch != workingBatch || !live(server)) return true;
                if (!valid) return finish(changed, false, Status.RECIPE_CHANGED);
                if (batch.soulTime < batch.totalCost) {
                    ItemStack source = soulSource.getStack();
                    if (source.getCount() != 1 || !WitchBrewingVatSoulSource.accepts(source)) return finish(changed, false, Status.INVALID_SOURCE);
                    if (WitchBrewingVatSoulSource.souls(server, source) <= 1) return finish(changed, false, Status.NO_SOULS);
                    ItemStack identity = source.copy();
                    long fee = payTick(server);
                    if (loadEpoch != workEpoch || batch != workingBatch || !live(server)) return true;
                    if (fee < 0) return finish(changed, false, Status.NO_ENERGY);
                    if (!mayWork(server) || !ItemStack.matches(identity, soulSource.getStack())
                            || WitchBrewingVatSoulSource.souls(server, soulSource.getStack()) <= 1) {
                        refundProcessingEnergy(fee); return live(server) ? finish(changed, false, Status.NO_SOULS) : changed;
                    }
                    // Request accounting is reserved before the native void Loss hook, so a cancelled
                    // or modified event cannot reenter and repeat this same requested soul operation.
                    workingBatch.soulTime++; setChanged();
                    boolean requested = WitchBrewingVatSoulSource.drainOne(server, soulSource.getStack());
                    if (loadEpoch != workEpoch || batch != workingBatch || !live(server)) return true;
                    if (!requested) { workingBatch.soulTime--; refundProcessingEnergy(fee); }
                    changed = true;
                    if (!live(server)) return changed;
                    if (!canFunction()) return finish(changed, false, Status.PAUSED);
                }
                if (batch.soulTime >= batch.totalCost) {
                    batch.stirring = false;
                    batch.mode = batch.mode == WitchBrewingVatBatch.Mode.CRAFTING ? WitchBrewingVatBatch.Mode.CRAFTED : WitchBrewingVatBatch.Mode.COMPLETED;
                    if (batch.mode == WitchBrewingVatBatch.Mode.CRAFTED) {
                        var view = WitchBrewingVatRecipeBridge.findCraft(server, batch.craftInputs(), batch.craftRecipe, false).orElseThrow();
                        waterLevel = Math.min(waterLevel, view.source().getLevelLeft());
                    }
                    changed = true;
                } else return finish(changed, true, Status.RUNNING);
            }
            if (!pendingOutput.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            if (batch.mode == WitchBrewingVatBatch.Mode.COMPLETED || batch.mode == WitchBrewingVatBatch.Mode.CRAFTED) {
                changed |= automaticServing(server);
                return finish(changed, false, pendingOutput.isEmpty() ? Status.READY : Status.OUTPUT_FULL);
            }
            return finish(changed, false, batch.mode == WitchBrewingVatBatch.Mode.FAILED ? Status.FAILED
                    : batch.mode == WitchBrewingVatBatch.Mode.IDLE ? Status.IDLE : Status.READY_TO_STIR);
        } finally { updating = false; }
    }

    private long payTick(ServerLevel server) {
        long cost = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (!mayWork(server)) return -1;
        long simulated = energyContainer.extract(cost, Action.SIMULATE, AutomationType.INTERNAL);
        if (!mayWork(server) || simulated != cost) { setNotEnoughEnergyWarning(true); return -1; }
        long paid = energyContainer.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (!mayWork(server) || paid != cost) { refundProcessingEnergy(paid); setNotEnoughEnergyWarning(true); return -1; }
        return paid;
    }
    private boolean feedOne(ServerLevel server, ItemStack source, java.util.function.Supplier<ItemStack> current, java.util.function.IntSupplier consume) {
        if (!mayWork(server) || waterLevel != 3 || source.isEmpty() || batch.stirring) return false;
        ItemStack identity = source.copy(), unit = source.copyWithCount(1);
        ItemStack remainder = unit.is(Items.POWDER_SNOW_BUCKET) ? new ItemStack(Items.BUCKET) : unit.getCraftingRemainingItem();
        if (!remainder.isEmpty() && !returns.insertItem(remainder, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) return false;
        var candidate = WitchBrewingVatBatch.load(batch.save(server.registryAccess()), server.registryAccess());
        if (!candidate.feed(unit, server, getPoleCount(), server.getBiome(worldPosition).is(BiomeTags.HAS_SWAMP_HUT)) || !mayWork(server)
                || !ItemStack.matches(identity, current.get())) return false;
        // Candidate state becomes owned immediately before the physical item's post-shrink listener.
        var previous = batch; batch = candidate;
        int queuedBefore = pendingReturns.size();
        if (!remainder.isEmpty()) pendingReturns.add(remainder.copy());
        if (consume.getAsInt() != 1) { batch = previous; while (pendingReturns.size() > queuedBefore) pendingReturns.removeLast(); return false; }
        preparedPortion = ItemStack.EMPTY; recipeChanged = false; setChanged(); return true;
    }
    public boolean feedWorldItem(ItemStack physical) {
        if (!(level instanceof ServerLevel server) || updating || interacting) return false;
        interacting = true;
        try { return feedOne(server, physical, () -> physical, () -> { int old = physical.getCount(); physical.shrink(1); return old - physical.getCount(); }); }
        finally { interacting = false; }
    }
    public boolean recordSacrifice(Entity actualEntity) {
        if (!(level instanceof ServerLevel server) || !mayWork(server) || waterLevel != 3 || batch.stirring || actualEntity.isAlive()
                || updating || interacting || batch.mode != WitchBrewingVatBatch.Mode.BREWING) return false;
        interacting = true;
        try {
            var candidate = WitchBrewingVatBatch.load(batch.save(server.registryAccess()), server.registryAccess());
            if (!candidate.sacrifice(actualEntity.getType(), server, getPoleCount(), server.getBiome(worldPosition).is(BiomeTags.HAS_SWAMP_HUT)) || !mayWork(server)) return false;
            batch = candidate; preparedPortion = ItemStack.EMPTY; setChanged(); return true;
        } finally { interacting = false; }
    }
    public boolean stir(Player actualPlayer) {
        if (!(level instanceof ServerLevel server) || !mayWork(server) || updating || interacting
                || (actualPlayer == null ? batch.mode != WitchBrewingVatBatch.Mode.CRAFTING : !canUse(actualPlayer))
                || invalidSavedState || batch.stirring || waterLevel <= 0 || !pendingOutput.isEmpty()) return false;
        if (batch.mode != WitchBrewingVatBatch.Mode.CRAFTING && batch.mode != WitchBrewingVatBatch.Mode.BREWING) return false;
        return prepareStir(server, actualPlayer, false);
    }
    private boolean prepareStir(ServerLevel server, Player actualPlayer, boolean automatic) {
        if (interacting || automatic && batch.mode != WitchBrewingVatBatch.Mode.CRAFTING) return false;
        if (automatic) return prepareAutomaticCraft(server);
        interacting = true;
        try {
            ItemStack result;
            if (batch.mode == WitchBrewingVatBatch.Mode.CRAFTING) {
                var selected = WitchBrewingVatRecipeBridge.findCraft(server, batch.craftInputs(), batch.craftRecipe, false).orElse(null);
                if (selected == null) return false;
                result = WitchBrewingVatRecipeBridge.craftResult(selected, batch.craftInputs(), server);
                if (result.isEmpty()) return false;
                batch.craftRecipe = selected.id().toString(); preparedTakeWith = selected.source().getTakeWith();
                // Native CRAFTING compares soulTime to the original recipe soulCost, not the
                // discounted display total used by BREWING. Do not silently discount this branch.
                batch.totalCost = selected.source().getSoulCost();
            } else result = batch.brew(server);
            if (!mayWork(server) || result.isEmpty() || result.getCount() > result.getMaxStackSize()) return false;
            batch.definition = batch.currentDefinition(server);
            if (batch.definition.equals("unsupported")) return false;
            preparedPortion = result.copy(); batch.stirring = true; recipeChanged = false; automaticCraftJob = automatic;
            validatedRevision = WitchBrewingVatRecipeBridge.catalog(server.getRecipeManager()).revision();
            // Stirring is explicit authorization; opening a public menu is not a transfer of an existing owner's batch.
            if (actualPlayer != null) operator = actualPlayer.getUUID();
            setChanged(); return true;
        } finally { interacting = false; }
    }
    /** Only the new automatic branch uses detached candidates; legacy manual brewing remains unchanged. */
    private boolean prepareAutomaticCraft(ServerLevel server) {
        var original = batch; UUID owner = operator; long epoch = loadEpoch;
        if (interacting || original.mode != WitchBrewingVatBatch.Mode.CRAFTING
                || original.stirring || invalidSavedState || waterLevel != 3 || !pendingOutput.isEmpty()) return false;
        CompoundTag before = original.save(server.registryAccess());
        var candidate = WitchBrewingVatBatch.load(before.copy(), server.registryAccess());
        interacting = true;
        try {
            var selected = WitchBrewingVatRecipeBridge.findCraft(server, candidate.craftInputs(), candidate.craftRecipe, false).orElse(null);
            if (selected == null || !sameAutomaticBatch(server, original, owner, epoch, before)) return false;
            String definition = WitchBrewingVatRecipeBridge.signature(selected.source(), server);
            ItemStack result = WitchBrewingVatRecipeBridge.craftResult(selected, candidate.craftInputs(), server);
            if (!sameAutomaticBatch(server, original, owner, epoch, before) || result.isEmpty()
                    || result.getCount() > result.getMaxStackSize()) return false;
            candidate.craftRecipe = selected.id().toString();
            candidate.totalCost = selected.source().getSoulCost();
            candidate.definition = candidate.currentDefinition(server);
            if (candidate.definition.equals("unsupported") || !sameAutomaticBatch(server, original, owner, epoch, before)) return false;
            var current = WitchBrewingVatRecipeBridge.findCraft(server, candidate.craftInputs(), candidate.craftRecipe, false).orElse(null);
            if (current == null || current.source() != selected.source() || !current.id().equals(selected.id())
                    || !definition.equals(WitchBrewingVatRecipeBridge.signature(current.source(), server))
                    || !sameAutomaticBatch(server, original, owner, epoch, before)) return false;
            Ingredient take = selected.source().getTakeWith();
            long revision = WitchBrewingVatRecipeBridge.catalog(server.getRecipeManager()).revision();
            if (!sameAutomaticBatch(server, original, owner, epoch, before)) return false;
            candidate.stirring = true;
            // All callbacks and owner/definition checks have finished; publish the new batch together.
            batch = candidate; preparedPortion = result.copy(); preparedTakeWith = take;
            automaticCraftJob = true; recipeChanged = false; validatedRevision = revision;
            setChanged(); return true;
        } finally { interacting = false; }
    }
    private boolean sameAutomaticBatch(ServerLevel server, WitchBrewingVatBatch expected, UUID owner, long epoch, CompoundTag before) {
        return loadEpoch == epoch && batch == expected && Objects.equals(owner, operator) && mayWork(server)
                && batch.mode == WitchBrewingVatBatch.Mode.CRAFTING
                && !batch.stirring && !invalidSavedState && waterLevel == 3 && pendingOutput.isEmpty()
                && before.equals(batch.save(server.registryAccess()));
    }
    public boolean discard(Player player) {
        if (!(level instanceof ServerLevel) || !canUse(player) || updating || interacting || !pendingOutput.isEmpty()) return false;
        resetWorkingPot(); setChanged(); return true;
    }
    private boolean definitionValid(ServerLevel server) {
        long revision = WitchBrewingVatRecipeBridge.catalog(server.getRecipeManager()).revision();
        if (validatedRevision != revision) {
            long epoch = loadEpoch; var expected = batch;
            boolean changed = expected.definition.isEmpty() || !expected.definition.equals(expected.currentDefinition(server));
            if (epoch != loadEpoch || batch != expected || !live(server)) return false;
            recipeChanged = changed;
            validatedRevision = revision;
        }
        return !recipeChanged;
    }
    private boolean automaticServing(ServerLevel server) {
        if (takeWith.isEmpty() && !(batch.mode == WitchBrewingVatBatch.Mode.CRAFTED && preparedTakeWith.isEmpty())) return false;
        // Machine servings never borrow the bound player's gear, pet, effects or bottling skill;
        // this remains the same baseline whether that player is online, offline or elsewhere.
        return reserveServing(server, takeWith.getStack(), takeWith::getStack, null, () -> preparedTakeWith.isEmpty() && takeWith.isEmpty()
                ? 0 : takeWith.shrinkStack(1, Action.EXECUTE), true);
    }
    private boolean reserveServing(ServerLevel server, ItemStack tool, java.util.function.Supplier<ItemStack> current, Player actor, java.util.function.IntSupplier consume, boolean requireFunction) {
        if (!live(server) || invalidSavedState || requireFunction && !canFunction() || !pendingOutput.isEmpty() || waterLevel <= 0 || preparedPortion.isEmpty()) return false;
        long epoch = loadEpoch; var expectedBatch = batch; int expectedWater = waterLevel;
        var expectedPortion = preparedPortion; var expectedTakeWith = preparedTakeWith;
        boolean crafted = batch.mode == WitchBrewingVatBatch.Mode.CRAFTED;
        if (crafted ? preparedTakeWith.isEmpty() ? !tool.isEmpty() : !preparedTakeWith.test(tool)
                : batch.mode != WitchBrewingVatBatch.Mode.COMPLETED || !requireFunction && actor == null
                        || !tool.is(Items.GLASS_BOTTLE) && !BrewUtils.brewableFood(tool)) return false;
        ItemStack identity = tool.copy(); ItemStack result = preparedPortion.copy();
        if (!crafted && BrewUtils.brewableFood(tool)) result = BrewUtils.setCustomEffects(tool.copyWithCount(1),
                ModPotionUtil.getCustomEffects(preparedPortion), BrewUtils.getBrewEffects(preparedPortion));
        if (!outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty() || !live(server)
                || requireFunction && !canFunction() || !ItemStack.matches(identity, current.get())
                || !sameServing(server, expectedBatch, epoch, expectedWater, expectedPortion, expectedTakeWith)) return false;
        int oldTake = batch.takeBrew;
        int nextLevel = crafted || actor == null ? waterLevel - 1 : WitchBrewingVatBottling.completedTargetLevel(batch, waterLevel, tool, actor);
        if (!sameServing(server, expectedBatch, epoch, expectedWater, expectedPortion, expectedTakeWith)) return false;
        if (requireFunction && !canFunction() || !ItemStack.matches(identity, current.get())) { batch.takeBrew = oldTake; return false; }
        int expected = crafted && preparedTakeWith.isEmpty() ? 0 : 1;
        var oldBatch = batch; int oldWater = waterLevel; var oldPortion = preparedPortion; var oldTakeWith = preparedTakeWith;
        pendingOutput = result.copy();
        waterLevel = Math.max(0, nextLevel);
        if (waterLevel == 0) resetWorkingPot();
        int consumed = consume.getAsInt();
        if (!live(server) || loadEpoch != epoch) return true;
        if (consumed != expected) { pendingOutput = ItemStack.EMPTY; batch = oldBatch; batch.takeBrew = oldTake; waterLevel = oldWater; preparedPortion = oldPortion; preparedTakeWith = oldTakeWith; return false; }
        setChanged();
        // These native player counters are not inferred from a later balance and never retried.
        if (actor != null && (!crafted || identity.is(Items.GLASS_BOTTLE))) SEHelper.increaseBottling(actor);
        return true;
    }
    private boolean sameServing(ServerLevel server, WitchBrewingVatBatch expected, long epoch, int water,
                                ItemStack portion, Ingredient take) {
        return loadEpoch == epoch && live(server) && batch == expected && waterLevel == water
                && preparedPortion == portion && preparedTakeWith == take && pendingOutput.isEmpty() && !invalidSavedState;
    }
    /** Manual take_with still uses the physical held item; paid output uses the machine's conserved output queue. */
    public boolean takeHeld(Player actor, ItemStack physical) {
        if (!(level instanceof ServerLevel server) || !canUse(actor) || updating || interacting) return false;
        interacting = true;
        try { return reserveServing(server, physical, () -> physical, actor, () -> { if (physical.isEmpty()) return 0; int old = physical.getCount(); physical.shrink(1); return old - physical.getCount(); }, false); }
        finally { interacting = false; }
    }
    private boolean flushPaid(ServerLevel server) {
        boolean changed = false;
        if (!pendingOutput.isEmpty()) {
            ItemStack offered = pendingOutput;
            int accepted = offered.getCount() - outputSlot.insertItem(offered, Action.SIMULATE, AutomationType.INTERNAL).getCount();
            if (!live(server)) return false;
            if (accepted > 0) {
                pendingOutput = offered.copyWithCount(offered.getCount() - accepted);
                var rejected = outputSlot.insertItem(offered.copyWithCount(accepted), Action.EXECUTE, AutomationType.INTERNAL);
                if (!rejected.isEmpty()) pendingOutput = offered.copyWithCount(pendingOutput.getCount() + rejected.getCount());
                changed = accepted > rejected.getCount();
            }
        }
        if (!live(server)) return changed;
        if (!pendingReturns.isEmpty()) {
            ItemStack offered = pendingReturns.getFirst();
            int accepted = offered.getCount() - returns.insertItem(offered, Action.SIMULATE, AutomationType.INTERNAL).getCount();
            if (!live(server)) return changed;
            if (accepted > 0) {
                var rest = offered.copyWithCount(offered.getCount() - accepted);
                if (rest.isEmpty()) pendingReturns.removeFirst(); else pendingReturns.set(0, rest);
                var rejected = returns.insertItem(offered.copyWithCount(accepted), Action.EXECUTE, AutomationType.INTERNAL);
                if (!rejected.isEmpty()) pendingReturns.addFirst(rejected);
                changed |= accepted > rejected.getCount();
            }
        }
        if (changed) setChanged(); return changed;
    }
    private void resetWorkingPot() { batch = new WitchBrewingVatBatch(); waterLevel = 0; preparedPortion = ItemStack.EMPTY; preparedTakeWith = Ingredient.EMPTY; recipeChanged = invalidSavedState = automaticCraftJob = false; validatedRevision = Long.MIN_VALUE; }
    boolean live(ServerLevel server) { return level == server && !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    private boolean mayWork(ServerLevel server) { return live(server) && canFunction(); }
    public boolean canUse(Player player) { return level != null && player != null && !(player instanceof FakePlayer) && !player.isRemoved() && player.level() == level && player.distanceToSqr(worldPosition.getCenter()) <= 64
            && IBlockSecurityUtils.INSTANCE.canAccess(player, level, worldPosition, this); }
    public void rememberOperator(Player player) { if (operator == null && canUse(player)) { operator = player.getUUID(); setChanged(); } }
    private boolean finish(boolean changed, boolean working, Status status) {
        if (!(level instanceof ServerLevel server) || !live(server)) return changed;
        if (syncedStatus != status.ordinal()) { syncedStatus = status.ordinal(); changed = true; }
        progress = heatTicks < HEAT_TICKS ? heatTicks : batch.soulTime;
        progressRequired = heatTicks < HEAT_TICKS ? HEAT_TICKS : Math.max(1, batch.totalCost);
        if (changed) setChanged(); return finishServerUpdate(changed, working && canFunction());
    }
    public IInventorySlot getFeedSlot() { return feed; }
    public IInventorySlot getTakeWithSlot() { return takeWith; }
    public IInventorySlot getWaterVesselSlot() { return waterVessel; }
    public IInventorySlot getSoulSourceSlot() { return soulSource; }
    public IInventorySlot getReturnSlot() { return returns; }
    public IInventorySlot getPoleSlot(int index) { WitchBrewingVatLayout.poleX(index); return poles[index]; }
    public BasicFluidTank getWaterTank() { return waterTank; }
    public int getWaterLevel() { return waterLevel; }
    public int getHeatTicks() { return heatTicks; }
    public int getSoulTime() { return batch.soulTime; }
    public int getSoulCost() { return batch.totalCost; }
    public WitchBrewingVatBatch.Mode getMode() { return batch.mode; }
    public int getBatchCapacity() { return batch.capacity; }
    public int getBatchCapacityUsed() { return batch.capacityUsed(); }
    public ItemStack getPreparedPortion() { return preparedPortion.copy(); }
    public ItemStack getPendingOutput() { return pendingOutput.copy(); }
    public int getPoleCount() { int count = 0; for (var pole : poles) if (pole.getCount() == 1 && pole.getStack().is(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("goety", "witch_pole")))) count++; return count; }
    public String getStatusKey() { return "gui.mekanism_magic.witch_vat.status." + Status.values()[Math.clamp(syncedStatus, 0, Status.values().length - 1)].name().toLowerCase(Locale.ROOT); }
    public boolean canStir() { return !batch.stirring && (batch.mode == WitchBrewingVatBatch.Mode.BREWING || batch.mode == WitchBrewingVatBatch.Mode.CRAFTING); }
    public boolean isHeated() { return heatTicks == HEAT_TICKS; }
    public void fillOneWaterLevel() { if (waterLevel < 3 && (batch.mode == WitchBrewingVatBatch.Mode.IDLE || batch.mode == WitchBrewingVatBatch.Mode.FAILED)) { waterLevel++; setChanged(); } }
    public void fillFullWater() { if (batch.mode == WitchBrewingVatBatch.Mode.IDLE || batch.mode == WitchBrewingVatBatch.Mode.FAILED) { waterLevel = 3; setChanged(); } }
    public void drainRawWater() { if (batch.mode == WitchBrewingVatBatch.Mode.IDLE || batch.mode == WitchBrewingVatBatch.Mode.FAILED) { resetWorkingPot(); setChanged(); } }
    public void takeRawWaterLevel() { if (waterLevel > 0 && (batch.mode == WitchBrewingVatBatch.Mode.IDLE || batch.mode == WitchBrewingVatBatch.Mode.FAILED)) { waterLevel--; if (waterLevel == 0) resetWorkingPot(); setChanged(); } }
    public boolean acceptsTakeWith(ItemStack stack) { return batch.mode == WitchBrewingVatBatch.Mode.CRAFTED && (preparedTakeWith.isEmpty() ? stack.isEmpty() : preparedTakeWith.test(stack)); }
    public ItemStack beginRemoteUse(Player player) {
        if (!(level instanceof ServerLevel server) || !live(server) || updating || interacting || !canUse(player)
                || invalidSavedState || waterLevel < 3 || batch.mode != WitchBrewingVatBatch.Mode.COMPLETED || preparedPortion.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = preparedPortion.copy();
        // The entire full pot is reserved before a native world-effect callback can reenter.
        interacting = true; resetWorkingPot(); setChanged(); return result;
    }
    public void endRemoteUse() { interacting = false; }

    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container); container.track(SyncableFluidStack.create(waterTank));
        container.track(SyncableInt.create(() -> waterLevel, value -> waterLevel = Math.clamp(value, 0, 3)));
        container.track(SyncableInt.create(() -> heatTicks, value -> heatTicks = Math.clamp(value, 0, HEAT_TICKS)));
        container.track(SyncableInt.create(() -> batch.mode.ordinal(), value -> batch.mode = WitchBrewingVatBatch.Mode.values()[Math.clamp(value, 0, 5)]));
        container.track(SyncableInt.create(() -> batch.soulTime, value -> batch.soulTime = value));
        container.track(SyncableInt.create(() -> batch.totalCost, value -> batch.totalCost = value));
        container.track(SyncableInt.create(() -> batch.capacity, value -> batch.capacity = value));
        container.track(SyncableInt.create(() -> batch.capacityExtra, value -> batch.capacityExtra = value));
        container.track(SyncableInt.create(() -> syncedStatus, value -> syncedStatus = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag state = new CompoundTag(); state.put("batch", batch.save(registries)); state.putInt("water_level", waterLevel); state.putInt("heat", heatTicks);
        state.put("prepared_portion", saveCountedItemStack(preparedPortion, registries)); state.put("paid_output", saveCountedItemStack(pendingOutput, registries));
        state.put("take_with", Ingredient.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), preparedTakeWith).getOrThrow());
        ListTag queuedReturns = new ListTag(); for (var stack : pendingReturns) queuedReturns.add(saveCountedItemStack(stack, registries)); state.put("returns", queuedReturns);
        if (operator != null) state.putUUID("operator", operator); state.putLong("last_tick", lastWorkTick); state.putBoolean("recipe_changed", recipeChanged);
        state.putBoolean("invalid_saved_state", invalidSavedState); state.putBoolean("automatic_craft_job", automaticCraftJob); tag.put(STATE_TAG, state);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        loadEpoch++;
        CompoundTag state = tag.getCompound(STATE_TAG);
        batch = state.contains("batch") ? WitchBrewingVatBatch.load(state.getCompound("batch"), registries) : new WitchBrewingVatBatch();
        waterLevel = Math.clamp(state.getInt("water_level"), 0, 3); heatTicks = Math.clamp(state.getInt("heat"), 0, HEAT_TICKS);
        preparedPortion = loadCountedItemStack(state.getCompound("prepared_portion"), registries); pendingOutput = loadCountedItemStack(state.getCompound("paid_output"), registries);
        var decodedTakeWith = state.contains("take_with") ? Ingredient.CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, registries), state.get("take_with")).result() : Optional.<Ingredient>empty();
        preparedTakeWith = decodedTakeWith.orElse(Ingredient.EMPTY);
        invalidSavedState = state.getBoolean("invalid_saved_state") || !batch.validPhysicalUnits()
                || batch.mode == WitchBrewingVatBatch.Mode.CRAFTED && decodedTakeWith.isEmpty();
        pendingReturns.clear(); for (var raw : state.getList("returns", Tag.TAG_COMPOUND)) { var stack = loadCountedItemStack((CompoundTag)raw, registries); if (!stack.isEmpty()) pendingReturns.add(stack); }
        operator = state.hasUUID("operator") ? state.getUUID("operator") : null; lastWorkTick = state.contains("last_tick") ? state.getLong("last_tick") : Long.MIN_VALUE;
        recipeChanged = state.getBoolean("recipe_changed"); validatedRevision = Long.MIN_VALUE;
        automaticCraftJob = state.getBoolean("automatic_craft_job");
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return WitchBrewingVatLayout.ENERGY_X; }
    @Override protected int energySlotY() { return WitchBrewingVatLayout.ENERGY_Y; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public boolean mekanismMagicIsBusy() { return batch.mode != WitchBrewingVatBatch.Mode.IDLE || !pendingOutput.isEmpty() || !pendingReturns.isEmpty() || !feed.isEmpty(); }
    private static final class SingleRetainedSlot extends InputInventorySlot {
        private SingleRetainedSlot(boolean soul, IContentsListener listener, int x, int y) {
            super(stack -> soul ? stack.getCount() == 1 && WitchBrewingVatSoulSource.accepts(stack)
                    : stack.is(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("goety", "witch_pole"))), stack -> true, listener, x, y);
        }
        @Override public int getLimit(ItemStack stack) { return 1; }
    }
    private enum Status { IDLE, HEATING, READY_TO_STIR, RUNNING, READY, PAUSED, NO_WATER, NO_ENERGY, NO_SOULS, OUTPUT_FULL, RECIPE_CHANGED, INVALID_SOURCE, OFFLINE_OPERATOR, FAILED }
}
