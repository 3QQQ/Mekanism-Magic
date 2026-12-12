package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.core.handlers.GeasEffectHandler;
import com.sammy.malum.registry.common.MalumDamageTypes;
import com.sammy.malum.registry.common.item.MalumItems;
import mekanism.api.Action;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import team.lodestar.lodestone.helpers.DamageTypeHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Genuine Geas participants, blood and failure damage; never manufactures a Geas item. */
public final class SoulbindingFurnaceBlockEntity extends MalumWorldMachineBlockEntity {
    public static final int WIDTH = MalumWorldWorkLayout.BINDING_WIDTH, HEIGHT = MalumWorldWorkLayout.BINDING_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.ADVANCED_RITUAL;
    private InputInventorySlot[] materials, spirits;
    private InputInventorySlot igniter;
    private final List<UUID> sacrifices = new ArrayList<>();
    private String boundRecipe = "", boundSignature = "";
    private int mode; // 0 idle, 1 binding, 2 unbinding. Native completion is progress > 600.
    private boolean updating;
    public SoulbindingFurnaceBlockEntity(BlockPos pos, BlockState state) { super(MalumRegistries.SOULBINDING_FURNACE_BLOCK.get().builtInRegistryHolder(), pos, state); }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var changed = transactionalListener(listener); materials = new InputInventorySlot[9]; spirits = new InputInventorySlot[9];
        List<mekanism.api.inventory.IInventorySlot> inputs = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            materials[i] = registerLogicalSlot(helper, i, InputInventorySlot.at(s -> !(s.getItem() instanceof SpiritShardItem), changed, MalumWorldWorkLayout.bindingMaterialX(i), MalumWorldWorkLayout.bindingY(i))); inputs.add(materials[i]);
            spirits[i] = registerLogicalSlot(helper, 9 + i, InputInventorySlot.at(s -> s.getItem() instanceof SpiritShardItem, changed, MalumWorldWorkLayout.bindingSpiritX(i), MalumWorldWorkLayout.bindingY(i))); inputs.add(spirits[i]);
        }
        igniter = registerLogicalSlot(helper, 18, InputInventorySlot.at(s -> s.is(MalumItems.ETHER) || s.is(MalumItems.PARACAUSAL_FLAME), changed, MalumWorldWorkLayout.BINDING_IGNITER_X, MalumWorldWorkLayout.BINDING_IGNITER_Y)); inputs.add(igniter);
        inputSlot = materials[0]; setupNativeItemIO(inputs, List.of(), List.of());
    }
    private java.util.Optional<MalumWorldRecipeBridge.Binding> recipe() {
        return MalumWorldRecipeBridge.binding(level, Arrays.stream(materials).map(InputInventorySlot::getStack).toList(), Arrays.stream(spirits).map(InputInventorySlot::getStack).toList());
    }
    @Override protected boolean handleWorkAction(Player player, int action) {
        if (!canUse(player) || !(level instanceof ServerLevel server) || updating) return false;
        if (action == 2) return mode != 0 && canFunction() && addSacrifice(server, player);
        if (action == 3 && mode != 0) { mode = 0; progress = 0; sacrifices.clear(); boundRecipe = ""; boundSignature = ""; setChanged(); return true; }
        if (action != 0 && action != 1 || mode != 0 || !canFunction()) return false;
        var selected = recipe(); if (selected.isEmpty()) return false;
        if (!(action == 0 ? igniter.getStack().is(MalumItems.ETHER) : igniter.getStack().is(MalumItems.PARACAUSAL_FLAME))) return false;
        operatorId = player.getUUID(); mode = action + 1; progress = 0; progressRequired = 601;
        sacrifices.clear(); boundRecipe = selected.get().holder().id().toString(); boundSignature = selected.get().signature();
        editSlots(() -> igniter.shrinkStack(1, Action.EXECUTE)); setChanged(); return true;
    }
    public boolean addSacrifice(ServerLevel server, LivingEntity entity) {
        if (mode == 0 || sacrifices.contains(entity.getUUID()) || !entity.isAlive() || entity.isSpectator()
                || !new AABB(worldPosition).inflate(4).intersects(entity.getBoundingBox())) return false;
        // Native brazier records this UUID before invoking the real, cancellable KARMIC hurt path.
        sacrifices.add(entity.getUUID()); setChanged();
        entity.hurt(DamageTypeHelper.create(server, MalumDamageTypes.KARMIC), entity.getMaxHealth() / 4F); return true;
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !beginWorldTick(server)) return changed;
            if (mode == 0) return finishWork(changed, false, Status.IDLE);
            if (!canFunction()) return finishWork(changed, false, Status.PAUSED);
            if (operator(server) == null) return finishWork(changed, false, Status.NO_OPERATOR);
            var selected = recipe();
            if (selected.isEmpty() || !selected.get().holder().id().toString().equals(boundRecipe) || !selected.get().signature().equals(boundSignature))
                return finishWork(changed, false, Status.CHANGED);
            if (!spendWork(server)) return finishWork(changed, false, workStatus);
            var stillSelected = recipe();
            if (stillSelected.isEmpty() || !stillSelected.get().signature().equals(boundSignature) || !host(server) || operator(server) == null) {
                refundCurrentWork(); return finishWork(changed, false, Status.CHANGED);
            }
            progressRequired = 601; progress++; changed = true;
            if (progress % 20 == 0) for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(4)))
                if (target.hasEffect(MobEffects.WEAKNESS)) addSacrifice(server, target);
            if (progress > 600) {
                var before = inventorySnapshot(); long beforeRevision = revision; var committed = recipe();
                if (committed.isEmpty() || !committed.get().signature().equals(boundSignature) || !host(server)
                        || beforeRevision != revision || !sameInventory(before)) return finishWork(changed, false, Status.CHANGED);
                var binding = committed.get(); var targets = List.copyOf(sacrifices); int completionMode = mode;
                // Mark the operation completed before any external Geas/damage callback can save or reenter.
                mode = 0; progress = 0; sacrifices.clear(); boundRecipe = ""; boundSignature = "";
                editSlots(() -> { for (int i = 0; i < 18; i++) if (binding.debits()[i] > 0) getLogicalSlot(i).shrinkStack(binding.debits()[i], Action.EXECUTE); });
                setChanged();
                for (UUID targetId : targets) if (server.getEntity(targetId) instanceof LivingEntity target && target.isAlive()) {
                    boolean success = completionMode == 1 ? GeasEffectHandler.addGeasEffect(target, binding.holder().value().result)
                            : GeasEffectHandler.removeGeasEffect(target, binding.holder().value().result);
                    if (!success) target.hurt(DamageTypeHelper.create(server, MalumDamageTypes.KARMIC), target.getMaxHealth() / 2F);
                }
            }
            return finishWork(changed, mode != 0, mode == 0 ? Status.READY : Status.WORKING);
        } finally { updating = false; }
    }
    public int getBindingMode() { return mode; }
    public int getParticipantCount() { return sacrifices.size(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override public void addContainerTrackers(MekanismContainer container) { super.addContainerTrackers(container); container.track(SyncableInt.create(() -> mode, v -> mode = Math.clamp(v, 0, 2))); }
    @Override protected void saveWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        data.putInt("mode", mode); data.putInt("bindingProgress", progress); data.putString("recipe", boundRecipe); data.putString("signature", boundSignature);
        ListTag participants = new ListTag(); for (UUID uuid : sacrifices) participants.add(NbtUtils.createUUID(uuid)); data.put("participants", participants);
    }
    @Override protected void loadWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        mode = Math.clamp(data.getInt("mode"), 0, 2); progress = Math.clamp(data.getInt("bindingProgress"), 0, 601); progressRequired = 601;
        boundRecipe = data.getString("recipe"); boundSignature = data.getString("signature"); sacrifices.clear();
        for (Tag entry : data.getList("participants", Tag.TAG_INT_ARRAY)) { UUID uuid = NbtUtils.loadUUID(entry); if (!sacrifices.contains(uuid)) sacrifices.add(uuid); }
    }
}
