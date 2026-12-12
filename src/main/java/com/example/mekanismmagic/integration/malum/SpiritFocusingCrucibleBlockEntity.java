package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.sammy.malum.common.item.augment.MendingDiffuserItem;
import com.sammy.malum.common.item.augment.ShieldingApparatusItem;
import com.sammy.malum.common.item.augment.WarpingEngineItem;
import com.sammy.malum.common.item.augment.core.SuspiciousDeviceItem;
import com.sammy.malum.common.item.augment.core.SympathyDrive;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.core.systems.artifice.*;
import com.sammy.malum.core.systems.spirit.type.SpiritArcanaType;
import com.sammy.malum.registry.common.MalumSoundEvents;
import com.sammy.malum.registry.common.item.MalumDataComponents;
import com.sammy.malum.registry.common.MalumDataMaps;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFloat;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Real classified spirits, retained impetus, four ordinary/core augments and eight internal
 * fuel-burning catalyzers. Only the enclosure is Mekanism: native artifice math and consequences
 * are not replaced with a flat energy recipe. No temporary native BE or multiblock is constructed.
 */
public final class SpiritFocusingCrucibleBlockEntity extends NativeMagicMachineBlockEntity implements IArtificeAcceptor {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 8_000_000L;
    public static final String SAVE_KEY = "malum_focusing";
    public enum Status { IDLE, MISSING_RESOURCES, READY, OUTPUT_FULL, PAUSED, INVALID, NO_ENERGY }
    private InputInventorySlot impetusSlot;
    private InputInventorySlot[] spirits;
    private BasicInventorySlot[] augments, sourceAugments;
    private BasicInventorySlot core, catalyzers;
    private InputInventorySlot fuel;
    private OutputInventorySlot[] outputs;
    private InternalCatalyzer[] sources;
    private ArtificeAttributeData attributes = new ArtificeAttributeData();
    private final List<ItemStack> pending = new ArrayList<>();
    // A synchronous slot listener may save between two physical debits. Such a snapshot
    // replays these exact post-transaction values, never reruns the random craft.
    private List<ItemStack> settlementInputs = List.of();
    private List<ItemStack> moduleSnapshot = List.of();
    private String recipeSignature = "";
    private ItemStack preparedImpetus = ItemStack.EMPTY;
    private float focusingProgress;
    private int activeSources, queuedCracks, crackTimer;
    private long lastWorkTick = Long.MIN_VALUE;
    private long contentsRevision;
    private boolean attached, restoreAttributes, updating;
    private boolean fuelMutationInterference;
    private Status status = Status.IDLE;
    private final float[] syncedAttributes = new float[13];
    private int syncedTunedAttribute = -1;

    public SpiritFocusingCrucibleBlockEntity(BlockPos pos, BlockState state) {
        super(MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        IContentsListener inputListener = () -> { contentsRevision++; listener.onContentsChanged(); };
        Predicate<ItemStack> validImpetus = stack -> !(level instanceof ServerLevel) || SpiritFocusingRecipeBridge.acceptsImpetus(level, stack);
        impetusSlot = registerLogicalSlot(helper, 0, new InputInventorySlot(validImpetus, validImpetus, inputListener,
                SpiritFocusingLayout.IMPETUS_X, SpiritFocusingLayout.IMPETUS_Y) {
            @Override public int getLimit(ItemStack stack) { return 1; }
        });
        inputSlot = impetusSlot;
        spirits = new InputInventorySlot[4];
        List<IInventorySlot> inputs = new ArrayList<>(), outputRoles = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            spirits[i] = registerLogicalSlot(helper, i + 1, InputInventorySlot.at(stack -> stack.getItem() instanceof SpiritShardItem,
                    inputListener, SpiritFocusingLayout.spiritX(i), SpiritFocusingLayout.spiritY(i)));
            inputs.add(spirits[i]);
        }
        augments = new BasicInventorySlot[4];
        for (int i = 0; i < 4; i++) augments[i] = registerLogicalSlot(helper, 10 + i, retained(inputListener, stack -> isAugment(stack, false), 0, 0, 1));
        core = registerLogicalSlot(helper, 14, retained(inputListener, stack -> isAugment(stack, true), 0, 0, 1));
        catalyzers = registerLogicalSlot(helper, 15, retained(inputListener, stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())
                .equals(ResourceLocation.fromNamespaceAndPath("malum", "spirit_catalyzer")), 0, 0, 8));
        outputs = new OutputInventorySlot[4];
        for (int i = 0; i < 4; i++) {
            outputs[i] = registerLogicalSlot(helper, 16 + i, OutputInventorySlot.at(listener, SpiritFocusingLayout.outputX(i), SpiritFocusingLayout.outputY(i)));
            outputRoles.add(outputs[i]);
        }
        outputSlot = outputs[0];
        sourceAugments = new BasicInventorySlot[8]; sources = new InternalCatalyzer[8];
        for (int i = 0; i < 8; i++) {
            sourceAugments[i] = registerLogicalSlot(helper, 20 + i, retained(inputListener, stack -> isAugment(stack, false), 0, 0, 1));
            sources[i] = new InternalCatalyzer(i);
        }
        fuel = registerLogicalSlot(helper, 28, InputInventorySlot.at(stack -> stack.getBurnTime(RecipeType.SMELTING) > 0,
                inputListener, SpiritFocusingLayout.FUEL_X, SpiritFocusingLayout.FUEL_Y));
        inputs.add(fuel);
        var config = setupNativeItemIO(inputs, outputRoles, List.of(impetusSlot));
        addNativeItemSlotInfo(config, DataType.EXTRA, true, false, List.of(impetusSlot));
    }
    private static BasicInventorySlot retained(IContentsListener listener, Predicate<ItemStack> valid, int x, int y, int limit) {
        return new BasicInventorySlot((stack, automation) -> automation != AutomationType.EXTERNAL,
                (stack, automation) -> valid.test(stack), valid, listener, x, y) {
            @Override public int getLimit(ItemStack stack) { return Math.min(limit, super.getLimit(stack)); }
        };
    }
    private static boolean isAugment(ItemStack stack, boolean core) {
        var component = stack.get(MalumDataComponents.ARTIFICE_AUGMENT);
        return component != null && component.isCoreAugment() == core;
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate();
            clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !isHost(server)) return changed;
            if (!settlementInputs.isEmpty()) applySettlementInputs();
            if (!isHost(server)) return changed;
            changed |= flushPending(server);
            if (!isHost(server)) return changed;
            tickCracks(server);
            if (!canFunction()) return finish(changed, false, Status.PAUSED);
            if (!pending.isEmpty()) return finish(changed, false, Status.OUTPUT_FULL);
            if (lastWorkTick == server.getGameTime()) return changed;
            lastWorkTick = server.getGameTime();
            if (!validModules()) return finish(changed, false, Status.INVALID);
            var selected = SpiritFocusingRecipeBridge.find(server, impetusSlot.getStack(), spiritStacks());
            if (selected.isEmpty()) {
                focusingProgress = 0; progress = 0; recipeSignature = ""; preparedImpetus = ItemStack.EMPTY;
                return finish(changed, false, impetusSlot.isEmpty() ? Status.IDLE : Status.MISSING_RESOURCES);
            }
            var view = selected.get();
            String signature = view.id() + ":" + view.signature();
            if (!signature.equals(recipeSignature) || !ItemStack.matches(preparedImpetus, impetusSlot.getStack())) {
                focusingProgress = 0; recipeSignature = signature; preparedImpetus = impetusSlot.getStack().copy(); changed = true;
            }
            // At least one full native result must fit before new work/fuel is charged. Additional
            // fortune copies can be queued, never discarded or rerolled when the deck fills.
            long sourceRevision = contentsRevision;
            List<ItemStack> sourceInputs = inputState();
            if (!fitsResult(view.source().output)) return finish(changed, false, Status.OUTPUT_FULL);
            if (!isHost(server) || !canFunction() || contentsRevision != sourceRevision || !matchesInputState(sourceInputs, true)) return changed;
            long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
            if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
                setNotEnoughEnergyWarning(true); return finish(changed, false, Status.NO_ENERGY);
            }
            if (!isHost(server) || !canFunction() || contentsRevision != sourceRevision || !matchesInputState(sourceInputs, true)) return changed;
            long paid = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
            if (paid != usage || !isHost(server) || !canFunction() || contentsRevision != sourceRevision || !matchesInputState(sourceInputs, true)) { refundProcessingEnergy(paid); return changed; }
            var paidRecipe = SpiritFocusingRecipeBridge.find(server, impetusSlot.getStack(), spiritStacks());
            if (paidRecipe.isEmpty() || !paidRecipe.get().id().equals(view.id()) || !paidRecipe.get().signature().equals(view.signature())
                    || !fitsResult(view.source().output)) { refundProcessingEnergy(paid); return changed; }
            // Both native matching and output admission are real, reentrant callbacks. The
            // second fit must not donate this tick's paid work to a replaced/in-place edited
            // impetus (including pull-and-return of an otherwise identical physical stack).
            if (!isHost(server) || !canFunction() || contentsRevision != sourceRevision || !matchesInputState(sourceInputs, true)) { refundProcessingEnergy(paid); return changed; }
            fuelMutationInterference = false;
            if (!attached || !sameModules() || needsFreshFuel()) {
                if (restoreAttributes && sameModules()) attachSavedAttributes(); else recalibrateAccelerators(server);
                restoreAttributes = false; changed = true;
            }
            if (fuelMutationInterference || !isHost(server) || !canFunction() || !matchesInputState(sourceInputs, false)) { refundProcessingEnergy(paid); return changed; }
            float speed = attributes.focusingSpeed.getValue(attributes);
            if (!finiteAttributes() || speed <= 0) { refundProcessingEnergy(paid); return finish(changed, false, Status.INVALID); }
            // Native order intentionally captures speed BEFORE a catalyzer exhausts/recalibrates.
            int tickingSources = activeSources;
            for (int i = 0; i < 8; i++) if ((tickingSources & 1 << i) != 0) {
                sources[i].tickFocusing(attributes);
                if (!sources[i].canModifyFocusing(attributes)) recalibrateAccelerators(server);
            }
            if (fuelMutationInterference || !isHost(server) || !canFunction() || !matchesInputState(sourceInputs, false)) { refundProcessingEnergy(paid); return changed; }
            progressRequired = Math.max(1, MekanismUtils.getTicks(this, view.source().time));
            focusingProgress += speed;
            progress = (int) focusingProgress;
            if (focusingProgress >= progressRequired) complete(server, view);
            if (!isHost(server)) return true;
            setChanged();
            return finish(true, true, Status.READY);
        } finally { updating = false; }
    }
    private boolean isHost(ServerLevel server) { return !isRemoved() && server.getBlockEntity(worldPosition) == this; }
    private boolean validModules() {
        if (impetusSlot.getCount() > 1 || catalyzers.getCount() > 8 || core.getCount() > 1) return false;
        // Mek's shrinkStack clamps through setStackSize to the native slot limit. Reject
        // malformed overstacked saved inputs before it can erase unconsumed objects.
        if (fuel.getCount() > fuel.getLimit(fuel.getStack())) return false;
        for (var spirit : spirits) if (spirit.getCount() > spirit.getLimit(spirit.getStack())) return false;
        if (!core.isEmpty() && !isAugment(core.getStack(), true)) return false;
        for (var slot : augments) if (slot.getCount() > 1 || !slot.isEmpty() && !isAugment(slot.getStack(), false)) return false;
        for (var slot : sourceAugments) if (slot.getCount() > 1 || !slot.isEmpty() && !isAugment(slot.getStack(), false)) return false;
        return catalyzers.isEmpty() || BuiltInRegistries.ITEM.getKey(catalyzers.getStack().getItem()).equals(ResourceLocation.fromNamespaceAndPath("malum", "spirit_catalyzer"));
    }
    private boolean finiteAttributes() {
        for (var type : ArtificeAttributeType.CRUCIBLE_ATTRIBUTES) if (!Float.isFinite(type.getAttributeValue(attributes).getValue(attributes))) return false;
        // Above this exact float magnitude decrementing fortune by one cannot terminate.
        return attributes.fortuneChance.getValue(attributes) < 16_777_216F;
    }
    private List<ItemStack> spiritStacks() { return java.util.Arrays.stream(spirits).map(IInventorySlot::getStack).filter(stack -> !stack.isEmpty()).toList(); }
    private boolean fitsResult(ItemStack stack) {
        int remaining = stack.getCount();
        for (var slot : outputs) {
            remaining = slot.insertItem(stack.copyWithCount(remaining), Action.SIMULATE, AutomationType.INTERNAL).getCount();
            if (remaining == 0) break;
        }
        return remaining <= 0;
    }
    private boolean flushPending(ServerLevel server) {
        boolean changed = false;
        while (!pending.isEmpty()) {
            if (!isHost(server)) break;
            ItemStack stack = pending.getFirst();
            for (var slot : outputs) {
                int before = stack.getCount();
                // Own the remainder before synchronous inventory listeners can save this machine.
                ItemStack accepted = slot.insertItem(stack, Action.SIMULATE, AutomationType.INTERNAL);
                if (!isHost(server)) return changed;
                int amount = stack.getCount() - accepted.getCount();
                if (amount <= 0) continue;
                ItemStack transfer = stack.copyWithCount(amount);
                stack.shrink(amount);
                if (stack.isEmpty()) pending.removeFirst();
                ItemStack rejected = slot.insertItem(transfer, Action.EXECUTE, AutomationType.INTERNAL);
                if (!rejected.isEmpty()) { pending.addFirst(rejected); return true; }
                changed |= before != stack.getCount();
                if (!isHost(server) || stack.isEmpty()) break;
            }
            if (!isHost(server) || !stack.isEmpty()) break;
        }
        if (changed) setChanged();
        return changed;
    }
    private boolean finish(boolean changed, boolean working, Status status) {
        if (!(level instanceof ServerLevel server) || !isHost(server)) return changed;
        this.status = status;
        setInputDoesntProduceOutputWarning(status == Status.INVALID || status == Status.MISSING_RESOURCES);
        return finishServerUpdate(changed, working && canFunction());
    }
    private void complete(ServerLevel server, SpiritFocusingRecipeBridge.View view) {
        var recipe = view.source();
        var impetus = impetusSlot.getStack().copy();
        float speed = attributes.focusingSpeed.getValue(attributes);
        float instability = attributes.instability.getValue(attributes);
        float fortune = attributes.fortuneChance.getValue(attributes);
        int damage = 0;
        if (!ShieldingApparatusItem.shieldImpetus(server, worldPosition, attributes) && recipe.durabilityCost != 0 && impetus.isDamageableItem()) {
            damage = recipe.durabilityCost;
            if (instability > 0 && server.random.nextFloat() < instability) {
                damage *= 2;
                if (instability > 1) damage = Math.round(damage * instability);
            }
            queuedCracks += damage;
        }
        // Reserve every classified debit before mutating any slot. Native matching requires a
        // single sufficient stack for each spirit demand (not a fluid-equivalent total).
        int[] spent = new int[4];
        for (var demand : recipe.spirits) {
            boolean allocated = false;
            for (int i = 0; i < 4; i++) if (demand.test(spirits[i].getStack()) && spirits[i].getCount() - spent[i] >= demand.count()) {
                spent[i] += demand.count(); allocated = true; break;
            }
            if (!allocated) throw new IllegalStateException("Native focusing matched an unpayable classified spirit demand");
        }
        // Random outcomes are resolved once. Queue is part of block/item NBT, even when output
        // receives only part of a fortune batch or a subsequent data reload removes the recipe.
        List<ItemStack> plannedOutputs = new ArrayList<>();
        plannedOutputs.add(recipe.output.copy());
        boolean hazardous = core.getStack().getItem() instanceof SuspiciousDeviceItem;
        if (hazardous) FocusingSuspiciousDeviceEvent.arm(server, worldPosition);
        boolean chained = WarpingEngineItem.skipForward(server, worldPosition, attributes);
        if (chained) focusingProgress = progressRequired - 10 * speed;
        else { SympathyDrive.completeCycle(attributes, damage); focusingProgress = 0; }
        server.playSound(null, worldPosition, MalumSoundEvents.CRUCIBLE_CRAFT.get(), SoundSource.BLOCKS, 1, .75F + server.random.nextFloat() * .5F);
        for (; fortune > 0; fortune--) if (fortune >= 1 || server.random.nextFloat() < fortune) plannedOutputs.add(recipe.output.copy());
        if (damage > 0) {
            ItemStack[] fractured = {ItemStack.EMPTY};
            impetus.hurtAndBreak(damage, server, null, item -> {
                var map = item.builtInRegistryHolder().getData(MalumDataMaps.FRACTURED_IMPETUS_VARIANT);
                if (map != null) fractured[0] = map.otherImpetus().value().getDefaultInstance();
            });
            // Native mending/sympathy target the actual (possibly broken) former impetus stack,
            // not the replacement fractured impetus's unrelated durability/components.
            if (MendingDiffuserItem.repairImpetus(server, attributes, impetus)) SympathyDrive.repairImpetus(server, attributes, impetus);
            if (!fractured[0].isEmpty()) impetus = fractured[0];
        }
        preparedImpetus = impetus.copy(); progress = (int) focusingProgress;
        List<ItemStack> postInputs = new ArrayList<>(); postInputs.add(impetus.copy());
        for (int i = 0; i < 4; i++) {
            ItemStack after = spirits[i].getStack().copy(); after.shrink(spent[i]); postInputs.add(after);
        }
        settlementInputs = postInputs;
        pending.addAll(plannedOutputs);
        // All paid outcomes are now owned. Applying physical debits cannot rerun random logic.
        applySettlementInputs();
        if (!isHost(server)) return;
        // The native craft-particle receiver explicitly rejects non-native crucible BEs.
        // Use a small real server particle burst instead of sending a known no-op packet.
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, worldPosition.getX() + .5,
                worldPosition.getY() + .85, worldPosition.getZ() + .5, 8, .18, .1, .18, .05);
        setChanged();
    }
    private void applySettlementInputs() {
        if (!(level instanceof ServerLevel server) || !isHost(server)) return;
        var state = settlementInputs;
        if (state.size() != 5) throw new IllegalStateException("Malformed focusing settlement");
        impetusSlot.setStackUnchecked(state.getFirst().copy());
        if (!isHost(server)) return;
        for (int i = 0; i < 4; i++) {
            spirits[i].setStackUnchecked(state.get(i + 1).copy());
            if (!isHost(server)) return;
        }
        settlementInputs = List.of();
    }
    private List<ItemStack> modules() {
        List<ItemStack> result = new ArrayList<>();
        for (var slot : augments) result.add(slot.getStack().copy());
        result.add(core.getStack().copy()); result.add(catalyzers.getStack().copy());
        for (var slot : sourceAugments) result.add(slot.getStack().copy());
        return result;
    }
    private List<ItemStack> inputState() {
        List<ItemStack> result = new ArrayList<>();
        result.add(impetusSlot.getStack().copy());
        for (var spirit : spirits) result.add(spirit.getStack().copy());
        result.addAll(modules()); result.add(fuel.getStack().copy());
        return result;
    }
    private boolean matchesInputState(List<ItemStack> expected, boolean includeFuel) {
        var actual = inputState();
        if (actual.size() != expected.size()) return false;
        int size = includeFuel ? actual.size() : actual.size() - 1;
        for (int i = 0; i < size; i++) if (!ItemStack.matches(expected.get(i), actual.get(i))) return false;
        return true;
    }
    private boolean sameModules() {
        var current = modules();
        if (current.size() != moduleSnapshot.size()) return false;
        for (int i = 0; i < current.size(); i++) if (!ItemStack.matches(current.get(i), moduleSnapshot.get(i))) return false;
        return true;
    }
    private boolean needsFreshFuel() {
        if (attributes.fuelUsageRate.getValue(attributes) <= 0) return false;
        for (int i = 0; i < catalyzers.getCount(); i++) if ((activeSources & 1 << i) == 0 && (sources[i].burnTicks > 0 || !fuel.isEmpty())) return true;
        return false;
    }
    @Override public void recalibrateAccelerators(Level level) {
        if (!(level instanceof ServerLevel)) return;
        invalidateModifiers(level);
        var fresh = new ArtificeAttributeData(this);
        var influence = new LinkedHashSet<ArtificeModifierSourceInstance>();
        activeSources = 0;
        for (int i = 0; i < Math.min(8, catalyzers.getCount()); i++) if (sources[i].canModifyFocusing(fresh)) {
            activeSources |= 1 << i; influence.add(sources[i]);
        }
        attributes = fresh.applyModifierInfluence(new ArtificeInfluenceData(influence));
        for (var source : influence) source.bind(this);
        attached = true; moduleSnapshot = modules();
    }
    private void attachSavedAttributes() {
        var saved = attributes;
        var influence = new LinkedHashSet<ArtificeModifierSourceInstance>();
        for (int i = 0; i < 8; i++) if ((activeSources & 1 << i) != 0) influence.add(sources[i]);
        var attachedState = new ArtificeAttributeData(this).applyModifierInfluence(new ArtificeInfluenceData(influence));
        FocusingAttributeState.copyValues(saved, attachedState); attributes = attachedState;
        for (var source : influence) source.bind(this);
        attached = true;
    }
    @Override public void invalidateModifiers(Level level) { for (var source : sources) source.invalidate(); attached = false; }
    @Override public void bindModifiers(Level level) { for (int i = 0; i < 8; i++) if ((activeSources & 1 << i) != 0) sources[i].bind(this); }
    @Override public ArtificeAttributeData getAttributes() { return attributes; }
    @Override public void setAttributes(ArtificeAttributeData attributes) { this.attributes = attributes; }
    @Override public SpiritArcanaType getActiveSpiritType() {
        for (var spirit : spirits) if (spirit.getStack().getItem() instanceof SpiritShardItem shard) return shard.getSpirit();
        return null;
    }
    @Override public Vec3 getVisualAccelerationPoint() { return worldPosition.getCenter().add(0, .5, 0); }
    @Override public void applyAugments(Consumer<ItemStack> consumer) {
        for (var augment : augments) if (!augment.isEmpty()) consumer.accept(augment.getStack());
        if (!core.isEmpty()) consumer.accept(core.getStack());
    }
    public void tune(ServerLevel level) {
        if (!attached) { if (restoreAttributes && sameModules()) attachSavedAttributes(); else attributes = new ArtificeAttributeData(this).applyModifierInfluence(new ArtificeInfluenceData(new LinkedHashSet<>())); }
        attributes.applyTuningForkBuff(level, worldPosition); setChanged();
    }
    private void tickCracks(ServerLevel level) {
        if (queuedCracks <= 0) return;
        if (++crackTimer % 5 != 0) return;
        if (crackTimer >= 15) crackTimer = 0;
        level.playSound(null, worldPosition, MalumSoundEvents.IMPETUS_CRACK.get(), SoundSource.BLOCKS, .7F,
                (.9F + level.random.nextFloat() * .2F) * (.95F + (crackTimer - 8) * .015F));
        if (--queuedCracks == 0) crackTimer = 0;
        setChanged();
    }
    private final class InternalCatalyzer extends ArtificeModifierSourceInstance {
        private final int index;
        private float burnTicks;
        private InternalCatalyzer(int index) { super(ResourceLocation.fromNamespaceAndPath("malum", "spirit_catalyzer"), worldPosition, 8); this.index = index; }
        @Override public void modifyFocusing(Consumer<ArtificeModifier> consumer) {
            consumer.accept(new ArtificeModifier(ArtificeAttributeType.FOCUSING_SPEED, .5F));
            consumer.accept(new ArtificeModifier(ArtificeAttributeType.INSTABILITY, .05F));
        }
        @Override public void applyAugments(Consumer<ItemStack> consumer) { if (!sourceAugments[index].isEmpty()) consumer.accept(sourceAugments[index].getStack()); }
        @Override public void tickFocusing(ArtificeAttributeData attributes) {
            float rate = attributes.fuelUsageRate.getValue(attributes) * attributes.focusingSpeed.getValue(attributes);
            if (rate > 0) burnTicks -= rate;
        }
        @Override public boolean canModifyFocusing(ArtificeAttributeData attributes) {
            if (attributes.fuelUsageRate.getValue(attributes) <= 0 || burnTicks > 0) return true;
            if (!(level instanceof ServerLevel) || !canFunction() || fuel.isEmpty() || fuel.getCount() > fuel.getLimit(fuel.getStack())) return false;
            ItemStack stack = fuel.getStack(); int burn = stack.getBurnTime(RecipeType.SMELTING);
            if (burn <= 0) return false;
            ItemStack remainder = stack.getCraftingRemainingItem();
            if (!remainder.isEmpty()) pending.add(remainder.copy());
            burnTicks = burn / 2F;
            long expectedRevision = contentsRevision + 1;
            fuel.shrinkStack(1, Action.EXECUTE);
            if (contentsRevision != expectedRevision) fuelMutationInterference = true;
            return true;
        }
        @Override public boolean consumesFuel() { return true; }
        @Override public void addParticles(IArtificeAcceptor acceptor, SpiritArcanaType spirit) { }
    }
    public float getFocusingProgress() { return focusingProgress; }
    public double getFocusingFraction() { return Math.clamp((double) focusingProgress / Math.max(1, progressRequired), 0, 1); }
    public List<ItemStack> getPendingOutputs() { return pending.stream().map(ItemStack::copy).toList(); }
    public float getCatalyzerBurnTicks(int index) { return sources[index].burnTicks; }
    public int getActiveCatalyzerMask() { return activeSources; }
    public Status getFocusingStatus() { return status; }
    public Component getFocusingStatusText() { return Component.translatable("gui.mekanism_magic.focusing." + status.name().toLowerCase(java.util.Locale.ROOT)); }
    public List<Component> getFocusingTooltip() {
        List<Component> lines = new ArrayList<>();
        lines.add(getFocusingStatusText());
        for (int i = 0; i < ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.size(); i++) {
            var type = ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.get(i);
            float value = level != null && level.isClientSide ? syncedAttributes[i] : type.getAttributeValue(attributes).getValue(attributes);
            if (value == 0) continue;
            lines.add(Component.translatable(type.getLangKey()).append(": " + Math.round(value * 100) + "%"));
        }
        int tuned = level != null && level.isClientSide ? syncedTunedAttribute : ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.indexOf(attributes.tunedAttribute);
        if (tuned >= 0 && tuned < ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.size()) lines.add(Component.translatable("gui.mekanism_magic.focusing.tuned",
                Component.translatable(ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.get(tuned).getLangKey())));
        lines.add(Component.translatable("gui.mekanism_magic.focusing.tuning_hint"));
        return lines;
    }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return SpiritFocusingLayout.ENERGY_X; }
    @Override protected int energySlotY() { return SpiritFocusingLayout.ENERGY_Y; }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableFloat.create(() -> focusingProgress, value -> focusingProgress = value));
        container.track(SyncableInt.create(() -> status.ordinal(), value -> status = Status.values()[Math.clamp(value, 0, Status.values().length - 1)]));
        for (int i = 0; i < 13; i++) {
            final int index = i;
            container.track(SyncableFloat.create(() -> ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.get(index).getAttributeValue(attributes).getValue(attributes), value -> syncedAttributes[index] = value));
        }
        container.track(SyncableInt.create(() -> ArtificeAttributeType.CRUCIBLE_ATTRIBUTES.indexOf(attributes.tunedAttribute), value -> syncedTunedAttribute = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag root, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("progress", focusingProgress); tag.putString("recipe", recipeSignature);
        tag.put("impetus", preparedImpetus.saveOptional(registries));
        tag.put("attributes", FocusingAttributeState.save(attributes)); tag.putInt("activeSources", activeSources);
        tag.putInt("queuedCracks", queuedCracks); tag.putInt("crackTimer", crackTimer);
        ListTag burns = new ListTag();
        for (var source : sources) { CompoundTag state = new CompoundTag(); state.putFloat("burn", source.burnTicks); burns.add(state); }
        tag.put("sources", burns);
        ListTag queue = new ListTag(); for (var stack : pending) queue.add(stack.save(registries)); tag.put("pending", queue);
        ListTag modules = new ListTag(); for (var stack : moduleSnapshot) modules.add(stack.saveOptional(registries)); tag.put("modules", modules);
        ListTag settlement = new ListTag(); for (var stack : settlementInputs) settlement.add(stack.saveOptional(registries)); tag.put("settlementInputs", settlement);
        root.put(SAVE_KEY, tag);
    }
    @Override protected void loadNativeMachineData(CompoundTag root, HolderLookup.Provider registries) {
        CompoundTag tag = root.getCompound(SAVE_KEY);
        focusingProgress = tag.getFloat("progress"); if (!Float.isFinite(focusingProgress)) focusingProgress = 0;
        recipeSignature = tag.getString("recipe"); preparedImpetus = ItemStack.parseOptional(registries, tag.getCompound("impetus"));
        try { attributes = tag.contains("attributes") ? FocusingAttributeState.load(tag.getCompound("attributes")) : new ArtificeAttributeData(); }
        catch (RuntimeException invalidAttributes) {
            attributes = new ArtificeAttributeData(); focusingProgress = 0; recipeSignature = ""; preparedImpetus = ItemStack.EMPTY;
            com.example.mekanismmagic.MekanismMagic.LOGGER.warn("Rejected invalid focusing attribute state at {}", worldPosition, invalidAttributes);
        }
        activeSources = tag.getInt("activeSources") & 255; queuedCracks = Math.max(0, tag.getInt("queuedCracks")); crackTimer = tag.getInt("crackTimer");
        ListTag burns = tag.getList("sources", Tag.TAG_COMPOUND);
        for (int i = 0; i < 8; i++) { sources[i].burnTicks = i < burns.size() ? burns.getCompound(i).getFloat("burn") : 0; if (!Float.isFinite(sources[i].burnTicks)) sources[i].burnTicks = 0; }
        pending.clear(); for (var entry : tag.getList("pending", Tag.TAG_COMPOUND)) { ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) entry); if (!stack.isEmpty()) pending.add(stack); }
        List<ItemStack> modules = new ArrayList<>(); for (var entry : tag.getList("modules", Tag.TAG_COMPOUND)) modules.add(ItemStack.parseOptional(registries, (CompoundTag) entry));
        moduleSnapshot = modules; attached = false; restoreAttributes = true; lastWorkTick = Long.MIN_VALUE;
        List<ItemStack> settlement = new ArrayList<>(); for (var entry : tag.getList("settlementInputs", Tag.TAG_COMPOUND)) settlement.add(ItemStack.parseOptional(registries, (CompoundTag) entry));
        settlementInputs = settlement;
    }
}
