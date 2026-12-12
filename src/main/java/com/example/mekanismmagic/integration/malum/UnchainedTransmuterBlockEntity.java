package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.sammy.malum.registry.common.MalumTags;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import team.lodestar.lodestone.helpers.block.BlockStateHelper;

import java.util.List;
import java.util.function.Predicate;

/** Explicit inventory conversion of ordinary blocks; old saves retain their real-world target mode. */
public final class UnchainedTransmuterBlockEntity extends MalumWorldMachineBlockEntity {
    public static final int WIDTH = MalumWorldWorkLayout.TRANSMUTER_WIDTH, HEIGHT = MalumWorldWorkLayout.TRANSMUTER_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    private BasicInventorySlot catalyst;
    private InputInventorySlot material;
    private OutputInventorySlot product;
    private boolean internalMode = true;
    private boolean restoringItems, settlementWriting, settlementNotified;
    private ItemStack settlementExpected = ItemStack.EMPTY;
    private ItemStack preparedMaterial = ItemStack.EMPTY;
    private CompoundTag internalSettlement = new CompoundTag();
    private long loadEpoch;
    private boolean enabled, updating;
    private BlockState preparedState;
    private String definition = "";
    public UnchainedTransmuterBlockEntity(BlockPos pos, BlockState state) { super(MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.get().builtInRegistryHolder(), pos, state); }
    public static boolean isCatalyst(ItemStack stack) { return stack.getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().is(MalumTags.BlockTags.UNCHAINED_RITE_CATALYST); }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var changed = transactionalListener(listener); Predicate<ItemStack> valid = UnchainedTransmuterBlockEntity::isCatalyst;
        catalyst = registerLogicalSlot(helper, 0, new BasicInventorySlot((s, automation) -> automation != AutomationType.EXTERNAL,
                (s, automation) -> valid.test(s), valid, internalListener(0, changed), MalumWorldWorkLayout.TRANSMUTER_CATALYST_X, MalumWorldWorkLayout.TRANSMUTER_SLOT_Y) { @Override public int getLimit(ItemStack stack) { return 1; } });
        // Append after energy/catalyst. Their native indices 0/1 and logical catalyst 0 never move.
        material = registerLogicalSlot(helper, 1, InputInventorySlot.at(stack -> stack.getItem() instanceof BlockItem,
                internalListener(1, changed), MalumWorldWorkLayout.TRANSMUTER_INPUT_X, MalumWorldWorkLayout.TRANSMUTER_SLOT_Y));
        product = registerLogicalSlot(helper, 2, OutputInventorySlot.at(internalListener(2, changed), MalumWorldWorkLayout.TRANSMUTER_OUTPUT_X, MalumWorldWorkLayout.TRANSMUTER_SLOT_Y));
        inputSlot = material; outputSlot = product; productSlots = new OutputInventorySlot[]{product};
        setupNativeItemIO(List.of(material), List.of(product), List.of(catalyst));
    }
    private IContentsListener internalListener(int role, IContentsListener changed) {
        return () -> {
            if (!restoringItems) {
                if (settlementWriting) {
                    if (role == 1 && !settlementNotified && ItemStack.matches(material.getStack(), settlementExpected)) settlementNotified = true;
                    else if (!internalSettlement.isEmpty()) internalSettlement.putBoolean("blocked", true);
                } else if (role != 2) { progress = 0; definition = ""; preparedState = null; }
            }
            changed.onContentsChanged();
        };
    }
    @Override protected boolean handleWorkAction(Player player, int action) {
        if (!canUse(player) || updating) return false;
        if (action == 1) {
            if (!internalSettlement.isEmpty() || !pending.isEmpty()) return false;
            internalMode = !internalMode; progress = 0; definition = ""; preparedState = null; preparedMaterial = ItemStack.EMPTY;
            setChanged(); return true;
        }
        if (action != 0) return false;
        operatorId = player.getUUID(); enabled = !enabled; setChanged(); return true;
    }
    public BlockPos getTargetPos() { return worldPosition.relative(getDirection()); }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !beginWorldTick(server)) return changed;
            if (!internalSettlement.isEmpty()) {
                applyInternalSettlement(server);
                if (!host(server)) return changed;
                if (!internalSettlement.isEmpty()) return finishWork(true, false, Status.CHANGED);
                changed = true;
            }
            changed |= flushPending(server);
            if (!enabled) return finishWork(changed, false, Status.IDLE);
            if (!canFunction()) return finishWork(changed, false, Status.PAUSED);
            if (internalMode) return tickInternal(server, changed);
            // Inventory conversion has no player effect: real stock, catalyst and power are sufficient.
            // Keep the real actor/permission boundary exclusively around the world-facing branch.
            var player = operator(server); BlockPos target = getTargetPos();
            if (player == null) return finishWork(changed, false, Status.NO_OPERATOR);
            if (!permitted(player, target) || catalyst.getCount() != 1 || !isCatalyst(catalyst.getStack())) return finishWork(changed, false, Status.MISSING_INPUT);
            BlockState state = server.getBlockState(target);
            var selected = MalumWorldRecipeBridge.transmutation(server, state.getBlock().asItem().getDefaultInstance());
            if (selected.isEmpty() || !(selected.get().value().output.getItem() instanceof BlockItem result)) return finishWork(changed, false, Status.MISSING_INPUT);
            String signature = selected.get().id() + ":" + MalumWorldRecipeBridge.transmutationSignature(selected.get().value(), server.registryAccess());
            if (!signature.equals(definition) || state != preparedState) { progress = 0; preparedState = state; definition = signature; changed = true; }
            BlockState newState = result.getBlock().defaultBlockState();
            var existingEntity = server.getBlockEntity(target);
            // The native transform can replace arbitrary blocks. This enclosure additionally refuses
            // an incompatible occupied BE, rather than destroying somebody's inventory as a conversion.
            if (existingEntity != null && !existingEntity.getType().isValid(newState)) return finishWork(changed, false, Status.INVALID);
            if (!spendWork(server)) return finishWork(changed, false, workStatus);
            if (!host(server) || !permitted(operator(server), target) || server.getBlockState(target) != state) { refundCurrentWork(); return finishWork(changed, false, Status.CHANGED); }
            var fresh = MalumWorldRecipeBridge.transmutation(server, state.getBlock().asItem().getDefaultInstance());
            if (fresh.isEmpty() || fresh.get().value() != selected.get().value()
                    || !signature.equals(fresh.get().id() + ":" + MalumWorldRecipeBridge.transmutationSignature(fresh.get().value(), server.registryAccess()))) {
                refundCurrentWork(); return finishWork(changed, false, Status.CHANGED);
            }
            progressRequired = 100; progress++; changed = true;
            if (progress >= progressRequired) {
                CompoundTag retained = existingEntity == null ? null : existingEntity.saveWithFullMetadata(server.registryAccess());
                progress = 0; definition = ""; preparedState = null; setChanged();
                BlockState placed = BlockStateHelper.setBlockStateWithExistingProperties(server, target, newState, 3);
                var after = server.getBlockEntity(target);
                if (retained != null && after != null && after.getClass() == existingEntity.getClass()) after.loadWithComponents(retained, server.registryAccess());
                server.levelEvent(2001, target, Block.getId(placed));
            }
            return finishWork(changed, true, Status.WORKING);
        } finally { updating = false; }
    }
    private boolean tickInternal(ServerLevel server, boolean changed) {
        if (!pending.isEmpty()) return finishWork(changed, false, Status.OUTPUT_FULL);
        if (catalyst.getCount() != 1 || !isCatalyst(catalyst.getStack()) || material.isEmpty())
            return finishWork(changed, false, Status.MISSING_INPUT);
        ItemStack input = material.getStack().copy();
        if (!ordinaryBlock(input)) return finishWork(changed, false, Status.INVALID);
        var selected = MalumWorldRecipeBridge.transmutation(server, input.copyWithCount(1));
        if (selected.isEmpty()) return finishWork(changed, false, Status.MISSING_INPUT);
        // The original world effect places exactly one default output block. Template count/data are not copied.
        if (!(selected.get().value().output.getItem() instanceof BlockItem item)) return finishWork(changed, false, Status.INVALID);
        ItemStack result = new ItemStack(item.getBlock().asItem());
        if (!ordinaryBlock(result)) return finishWork(changed, false, Status.INVALID);
        if (!fits(result)) return finishWork(changed, false, Status.OUTPUT_FULL);
        String current = selected.get().id() + ":" + MalumWorldRecipeBridge.transmutationSignature(selected.get().value(), server.registryAccess());
        if (!current.equals(definition) || !ItemStack.matches(preparedMaterial, input)) {
            progress = 0; definition = current; preparedMaterial = input.copy(); changed = true;
        }
        var before = inventorySnapshot(); long beforeRevision = revision, epoch = loadEpoch;
        if (!spendWork(server)) return finishWork(changed, false, workStatus);
        var fresh = MalumWorldRecipeBridge.transmutation(server, input.copyWithCount(1));
        if (!host(server) || !canFunction() || epoch != loadEpoch || beforeRevision != revision
                || !sameInventory(before) || fresh.isEmpty() || fresh.get().value() != selected.get().value()
                || !current.equals(fresh.get().id() + ":" + MalumWorldRecipeBridge.transmutationSignature(fresh.get().value(), server.registryAccess()))
                || !fits(result)) {
            refundCurrentWork(); return finishWork(changed, false, Status.CHANGED);
        }
        progressRequired = 100; progress++; setChanged();
        if (progress >= 100) {
            var after = input.copy(); after.shrink(1);
            CompoundTag receipt = new CompoundTag();
            receipt.put("before", saveCountedItemStack(input, server.registryAccess()));
            receipt.put("after", saveCountedItemStack(after, server.registryAccess()));
            receipt.put("result", saveCountedItemStack(result, server.registryAccess()));
            internalSettlement = receipt; progress = 0; definition = ""; setChanged();
            applyInternalSettlement(server);
        }
        return finishWork(true, true, internalSettlement.isEmpty() ? Status.WORKING : Status.CHANGED);
    }
    /** Conservative, component-free ordinary solid blocks only. No item placement, hidden world or fake player. */
    public static boolean ordinaryBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)
                || item.getBlock().asItem() != stack.getItem()
                || !stack.getComponents().equals(new ItemStack(stack.getItem()).getComponents())
                || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.BLOCK_STATE)
                || stack.has(DataComponents.CUSTOM_DATA) || stack.has(DataComponents.ENTITY_DATA)) return false;
        Block block = item.getBlock(); BlockState state = block.defaultBlockState();
        if (block instanceof EntityBlock || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        try {
            return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    && state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 0;
        } catch (RuntimeException unsupportedWorldDependentBlock) { return false; }
    }
    private void applyInternalSettlement(ServerLevel server) {
        var receipt = internalSettlement; long epoch = loadEpoch;
        if (receipt.isEmpty() || receipt.getBoolean("blocked")) return;
        ItemStack before = loadCountedItemStack(receipt.getCompound("before"), server.registryAccess());
        ItemStack after = loadCountedItemStack(receipt.getCompound("after"), server.registryAccess());
        ItemStack result = loadCountedItemStack(receipt.getCompound("result"), server.registryAccess());
        if (!ordinaryBlock(before) || before.getCount() > before.getMaxStackSize() || result.isEmpty()
                || before.getCount() != after.getCount() + 1
                || !after.isEmpty() && !ItemStack.isSameItemSameComponents(before, after)
                || !ordinaryBlock(result) || result.getCount() != 1) { receipt.putBoolean("blocked", true); setChanged(); return; }
        ItemStack actual = material.getStack();
        if (!ItemStack.matches(actual, before) && !ItemStack.matches(actual, after)) {
            receipt.putBoolean("blocked", true); setChanged(); return;
        }
        if (!ItemStack.matches(actual, after)) {
            receipt.putBoolean("input_applied", true); setChanged();
            settlementExpected = after.copy(); settlementNotified = false; settlementWriting = true;
            try { editSlots(() -> material.setStackUnchecked(after.copy())); }
            finally { settlementWriting = false; settlementExpected = ItemStack.EMPTY; }
            if (!host(server) || epoch != loadEpoch || internalSettlement != receipt) return;
            if (!ItemStack.matches(material.getStack(), after)) receipt.putBoolean("blocked", true);
            if (receipt.getBoolean("blocked")) { setChanged(); return; }
        }
        // No external callback occurs between transferring receipt ownership and clearing the journal.
        pending.add(result.copy()); internalSettlement = new CompoundTag(); setChanged();
    }
    public IInventorySlot getMaterialInput() { return material; }
    public IInventorySlot getProductOutput() { return product; }
    public boolean isInternalMode() { return internalMode; }
    public Component getModeText() { return Component.translatable("gui.mekanism_magic.unchained.mode." + (internalMode ? "internal" : "world")); }
    @Override public List<IInventorySlot> mekanismMagicPatternOutputs() {
        return product != null && (internalMode || !product.isEmpty() || !pending.isEmpty()) ? List.of(product) : List.of();
    }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableBoolean.create(() -> internalMode, value -> internalMode = value));
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        boolean previous = restoringItems; restoringItems = true;
        try {
            // BlockItem merges old custom NBT into a new BE's default save before calling this method.
            // Inspect the original item data as well: absence must not inherit the new inventory-mode default.
            var original = input.get(DataComponents.BLOCK_ENTITY_DATA);
            boolean legacy = original != null && original.copyTag().contains("malum_world_work")
                    && !original.copyTag().getCompound("malum_world_work").contains("internal_mode");
            super.applyImplicitComponents(input);
            if (legacy) {
                internalMode = false;
                material.setStackUnchecked(ItemStack.EMPTY); product.setStackUnchecked(ItemStack.EMPTY);
            }
        } finally { restoringItems = previous; }
    }
    @Override public void applyInventorySlots(DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        boolean previous = restoringItems; restoringItems = true;
        try {
            if (slots.size() == 4 && attached.containers().size() == 2) {
                internalMode = false;
                for (int i = 0; i < slots.size(); i++) {
                    ItemStack stack = i < 2 ? attached.containers().get(i).copy() : ItemStack.EMPTY;
                    if (slots.get(i) instanceof BasicInventorySlot basic) basic.setStackUnchecked(stack); else slots.get(i).setStack(stack);
                }
            } else super.applyInventorySlots(input, slots, attached);
        } finally { restoringItems = previous; }
    }
    public boolean isEnabled() { return enabled; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected void saveWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        data.putBoolean("enabled", enabled); data.putInt("transmutationProgress", progress); data.putString("definition", definition);
        data.putBoolean("internal_mode", internalMode);
        data.putBoolean("material_present", !material.isEmpty()); data.putBoolean("product_present", !product.isEmpty());
        data.put("internal_settlement", internalSettlement.copy());
        data.put("prepared_material", saveCountedItemStack(preparedMaterial, registries));
        if (preparedState != null) data.put("targetState", net.minecraft.nbt.NbtUtils.writeBlockState(preparedState));
    }
    @Override protected void loadWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        loadEpoch++;
        // Old saves have no mode and keep their previous real-world behavior. Sparse omitted new roles are authoritative empties.
        internalMode = data.contains("internal_mode") && data.getBoolean("internal_mode");
        internalSettlement = data.getCompound("internal_settlement").copy();
        preparedMaterial = loadCountedItemStack(data.getCompound("prepared_material"), registries);
        boolean previous = restoringItems; restoringItems = true;
        try {
            if (!data.getBoolean("material_present")) material.setStackUnchecked(ItemStack.EMPTY);
            if (!data.getBoolean("product_present")) product.setStackUnchecked(ItemStack.EMPTY);
        } finally { restoringItems = previous; }
        enabled = data.getBoolean("enabled"); progress = Math.clamp(data.getInt("transmutationProgress"), 0, 100); progressRequired = 100;
        definition = data.getString("definition"); preparedState = data.contains("targetState")
                ? net.minecraft.nbt.NbtUtils.readBlockState(registries.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), data.getCompound("targetState")) : null;
    }
}
