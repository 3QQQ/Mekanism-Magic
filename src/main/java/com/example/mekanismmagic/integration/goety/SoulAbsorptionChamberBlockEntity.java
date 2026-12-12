package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.config.MainConfig;
import com.Polarice3.Goety.utils.SEHelper;
import com.Polarice3.Goety.utils.TotemFinder;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The Mekanism security owner is the embedded Arca binding, never an anonymous soul tank.
 * Owned items are reserved before one synchronous native Helper call. The native player
 * save and this block save are independent; this does not promise crash-atomic settlement.
 */
public final class SoulAbsorptionChamberBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_TICK = 50;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int SCREEN_HEIGHT = GoetyCompactLayout.ABSORPTION_HEIGHT;
    public enum BindingStatus { UNBOUND, OFFLINE, READY, NO_RECIPIENT, FULL, FAULT }
    private BindingStatus bindingStatus = BindingStatus.UNBOUND;
    private String ownerName = "";
    private int nominalSouls;
    private int transferMode;
    private boolean settlementFault;
    private long lastWorkTick = Long.MIN_VALUE;

    public SoulAbsorptionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        inputSlot = registerLogicalSlot(helper, 0, InputInventorySlot.at(
                stack -> !(stack.getItem() instanceof ITotem)
                        || stack.getCount() == 1 && inputSlot != null && inputSlot.isEmpty(),
                stack -> SoulAbsorptionRecipeBridge.isInput(level, stack), listener, 64, 38));
        setupNativeItemIO(List.of(inputSlot), List.of(), List.of());
    }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return 28; }
    @Override protected int energySlotY() { return 38; }

    @Override protected boolean onUpdateServer() {
        boolean changed = nativeBaseUpdate();
        clearNativeRecipeWarnings();
        if (!(level instanceof ServerLevel server)) return finishServerUpdate(changed, false);
        if (!server.getServer().isSameThread()) throw new IllegalStateException("Soul absorption must settle on the server thread");
        ServerPlayer owner = resolveOwner(server);
        updateBinding(owner);
        if (!canFunction() || owner == null || settlementFault || bindingStatus != BindingStatus.READY) {
            return finishServerUpdate(changed, false);
        }
        if (lastWorkTick == server.getGameTime()) return changed;
        ItemStack stack = inputSlot.getStack();
        // Soul data belongs to one physical totem. A component-enabled stack would
        // lose a soul from every unit when its shared components are decremented.
        // Preserve malformed saved/plugin-inserted stacks for manual separation.
        if (stack.getItem() instanceof ITotem && stack.getCount() != 1) {
            setInputDoesntProduceOutputWarning(true);
            return finishServerUpdate(changed, false);
        }
        var found = SoulAbsorptionRecipeBridge.find(server, stack);
        if (found.isEmpty()) {
            progress = 0;
            activeRecipe = "";
            nominalSouls = transferMode = 0;
            if (!stack.isEmpty()) setInputDoesntProduceOutputWarning(true);
            return finishServerUpdate(changed, false);
        }
        var recipe = found.get();
        String key = recipe.signature() + "|" + owner.getUUID();
        if (!activeRecipe.equals(key)) {
            progress = 0;
            activeRecipe = key;
            changed = true;
        }
        progressRequired = recipe.duration();
        nominalSouls = recipe.souls();
        transferMode = recipe.totem() ? 2 : 1;
        // This port consumes the emptied totem, exactly as the audited source work() does.
        if (recipe.totem() && ITotem.currentSouls(stack) <= 0) {
            lastWorkTick = server.getGameTime();
            inputSlot.shrinkStack(1, Action.EXECUTE);
            progress = 0;
            activeRecipe = "";
            setChanged();
            return finishServerUpdate(true, false);
        }
        long usage = MekanismUtils.getEnergyPerTick(this, BASE_ENERGY_PER_TICK);
        if (energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            setNotEnoughEnergyWarning(true);
            return finishServerUpdate(changed, false);
        }
        lastWorkTick = server.getGameTime(); // Guard re-entry through another mod's soul-gain listener.
        energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        progress++;
        setChanged();
        if (progress >= progressRequired) {
            if (recipe.totem()) {
                ItemStack reserved = inputSlot.getStack().copy();
                ITotem.decreaseSouls(reserved, 1);
                inputSlot.setStack(reserved);
            } else inputSlot.shrinkStack(1, Action.EXECUTE);
            progress = 0;
            activeRecipe = "";
            // No balance-difference retries: Gain may legally modify/cancel the award,
            // and the Helper may select the owner's inventory totem rather than the capability.
            try {
                SEHelper.increaseSouls(owner, recipe.souls());
            } catch (RuntimeException failure) {
                settlementFault = true;
                bindingStatus = BindingStatus.FAULT;
                MekanismMagic.LOGGER.error("Soul absorption settlement failed at {} for owner {}; input was reserved, automatic replay disabled",
                        worldPosition, owner.getUUID(), failure);
            }
            setChanged();
        }
        return finishServerUpdate(true, !settlementFault);
    }

    private ServerPlayer resolveOwner(ServerLevel server) {
        UUID id = getSecurity() == null ? null : getSecurity().getOwnerUUID();
        if (id == null) return null;
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(id);
        return player == null || player instanceof FakePlayer || player.isRemoved() ? null : player;
    }
    private void updateBinding(ServerPlayer owner) {
        if (settlementFault) { bindingStatus = BindingStatus.FAULT; return; }
        if (getSecurity() == null || getSecurity().getOwnerUUID() == null) {
            bindingStatus = BindingStatus.UNBOUND;
            ownerName = "";
            return;
        }
        if (owner == null) {
            bindingStatus = BindingStatus.OFFLINE;
            ownerName = getSecurity().getOwnerUUID().toString();
            return;
        }
        ownerName = owner.getGameProfile().getName();
        if (SEHelper.getSEActive(owner)) {
            bindingStatus = SEHelper.getSESouls(owner) >= MainConfig.MaxArcaSouls.get() ? BindingStatus.FULL : BindingStatus.READY;
        } else {
            ItemStack recipient = TotemFinder.FindTotem(owner);
            if (recipient == null || recipient.isEmpty() || !(recipient.getItem() instanceof ITotem)) bindingStatus = BindingStatus.NO_RECIPIENT;
            else bindingStatus = ITotem.isFull(recipient) ? BindingStatus.FULL : BindingStatus.READY;
        }
    }
    public BindingStatus getBindingStatus() { return bindingStatus; }
    public String getBoundOwnerName() {
        // Mekanism's security component already synchronizes the owner name/UUID
        // in its native update tag; do not introduce another network channel.
        if (level != null && level.isClientSide && getSecurity() != null) {
            String nativeName = getSecurity().getOwnerName();
            if (nativeName != null && !nativeName.isBlank()) return nativeName;
            UUID id = getSecurity().getOwnerUUID();
            return id == null ? "" : id.toString();
        }
        return ownerName;
    }
    public int getNominalSouls() { return nominalSouls; }
    public int getTransferMode() { return transferMode; }
    public long getLastWorkTick() { return lastWorkTick; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs,
                                                         List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> bindingStatus.ordinal(), value -> bindingStatus = BindingStatus.values()[Math.clamp(value, 0, BindingStatus.values().length - 1)]));
        container.track(SyncableInt.create(() -> nominalSouls, value -> nominalSouls = value));
        container.track(SyncableInt.create(() -> transferMode, value -> transferMode = value));
    }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("goety_absorption_last_work_tick", lastWorkTick);
        tag.putBoolean("goety_absorption_settlement_fault", settlementFault);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        lastWorkTick = tag.contains("goety_absorption_last_work_tick") ? tag.getLong("goety_absorption_last_work_tick") : Long.MIN_VALUE;
        settlementFault = tag.getBoolean("goety_absorption_settlement_fault");
    }
}
