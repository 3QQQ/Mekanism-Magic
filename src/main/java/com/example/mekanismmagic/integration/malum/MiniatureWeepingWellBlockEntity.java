package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.sammy.malum.common.data.attachment.WeepingWellData;
import com.sammy.malum.core.handlers.GeasEffectHandler;
import com.sammy.malum.core.handlers.WeepingWellRejectionHandler;
import com.sammy.malum.registry.common.MalumAttachmentTypes;
import com.sammy.malum.registry.common.item.MalumItems;
import com.sammy.malum.registry.common.magic.MalumGeasEffectTypes;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Native LIFO whole-stack favors, rejection and the actual 4,096-gunk oath qualification. */
public final class MiniatureWeepingWellBlockEntity extends MalumWorldMachineBlockEntity {
    public static final int WIDTH = MalumWorldWorkLayout.WELL_WIDTH, HEIGHT = MalumWorldWorkLayout.WELL_HEIGHT, QUEUE_CAPACITY = 64;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    static final String CONTACT_KEY = "mekanism_magic_miniature_well";
    private InputInventorySlot feed;
    private final List<ItemStack> eaten = new ArrayList<>();
    private int streak;
    private boolean reachedStreakGoal, updating;
    public MiniatureWeepingWellBlockEntity(BlockPos pos, BlockState state) { super(MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.get().builtInRegistryHolder(), pos, state); }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var changed = transactionalListener(listener);
        feed = registerLogicalSlot(helper, 0, InputInventorySlot.at(s -> true, changed, MalumWorldWorkLayout.WELL_FEED_X, MalumWorldWorkLayout.WELL_FEED_Y)); inputSlot = feed;
        productSlots = new OutputInventorySlot[4];
        for (int i = 0; i < 4; i++) productSlots[i] = registerLogicalSlot(helper, 1 + i, OutputInventorySlot.at(changed, MalumWorldWorkLayout.wellOutputX(i), MalumWorldWorkLayout.wellOutputY(i)));
        outputSlot = productSlots[0]; setupNativeItemIO(List.of(feed), List.of(productSlots), List.of());
    }
    public AABB contactArea() { return new AABB(worldPosition.getX() + .2, worldPosition.getY() + .95, worldPosition.getZ() + .2,
            worldPosition.getX() + .8, worldPosition.getY() + 1.6, worldPosition.getZ() + .8); }
    private void touchRealEntities(ServerLevel server) {
        for (LivingEntity entity : server.getEntitiesOfClass(LivingEntity.class, contactArea())) {
            // Actual contact, real damage/progression and original per-entity rejection timer.
            WeepingWellRejectionHandler.handlePrimordialSoupContact(entity);
            if (entity instanceof Player player) player.getPersistentData().putLong(CONTACT_KEY, worldPosition.asLong());
        }
    }
    void rewardActualRejection(Player player) {
        if (!(level instanceof ServerLevel server) || !host(server) || !reachedStreakGoal
                || !contactArea().inflate(.5).intersects(player.getBoundingBox())) return;
        WeepingWellData data = player.getData(MalumAttachmentTypes.WEEPING_WELL_INFO);
        if (!data.wasJustRejected()) return;
        // Native clears its goal even when GEAS_LIMIT/duplicate rules reject the Geas.
        reachedStreakGoal = false; setChanged();
        GeasEffectHandler.addGeasEffect(player, MalumGeasEffectTypes.CREED_OF_THE_BLIGHT_EATER.get());
    }
    private boolean acceptInputs(ServerLevel server) {
        if (eaten.size() >= QUEUE_CAPACITY) return false;
        boolean changed = false;
        if (!feed.isEmpty()) {
            ItemStack owned = feed.getStack().copy(); eaten.add(owned);
            editSlots(() -> feed.setStackUnchecked(ItemStack.EMPTY)); changed = true;
        }
        for (ItemEntity entity : server.getEntitiesOfClass(ItemEntity.class, contactArea()).stream().sorted(Comparator.comparingInt(ItemEntity::getAge)).toList()) {
            if (eaten.size() >= QUEUE_CAPACITY) break;
            ItemStack stack = entity.getItem();
            if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) continue;
            eaten.add(stack.copy()); entity.setItem(ItemStack.EMPTY); entity.discard(); changed = true;
        }
        return changed;
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !host(server)) return changed;
            touchRealEntities(server);
            if (!beginWorldTick(server)) return changed;
            changed |= flushPending(server);
            if (!canFunction()) return finishWork(changed, false, Status.PAUSED);
            if (!pending.isEmpty()) return finishWork(changed, false, Status.OUTPUT_FULL);
            if (server.getGameTime() % 5 == 0) changed |= acceptInputs(server);
            if (eaten.isEmpty()) {
                if (streak != 0 || progress != 0) { streak = 0; progress = 0; changed = true; }
                return finishWork(changed, false, Status.IDLE);
            }
            ItemStack input = eaten.getLast();
            if (MalumWorldRecipeBridge.unknownFavorWinner(server, input)) return finishWork(changed, false, Status.INVALID);
            ItemStack output = ItemStack.EMPTY;
            var favored = input.is(MalumItems.BLIGHTED_GUNK) ? java.util.Optional.<net.minecraft.world.item.crafting.RecipeHolder<com.sammy.malum.common.recipe.VoidFavorRecipe>>empty()
                    : MalumWorldRecipeBridge.favor(server, input);
            if (!input.is(MalumItems.BLIGHTED_GUNK)) {
                output = favored.map(holder -> holder.value().result.copyWithCount(input.getCount())).orElseGet(input::copy);
                if (!fits(output)) return finishWork(changed, false, Status.OUTPUT_FULL);
            }
            if (!spendWork(server)) return finishWork(changed, false, workStatus);
            var fresh = input.is(MalumItems.BLIGHTED_GUNK) ? java.util.Optional.<net.minecraft.world.item.crafting.RecipeHolder<com.sammy.malum.common.recipe.VoidFavorRecipe>>empty()
                    : MalumWorldRecipeBridge.favor(server, input);
            ItemStack freshOutput = input.is(MalumItems.BLIGHTED_GUNK) ? ItemStack.EMPTY : fresh.map(holder -> holder.value().result.copyWithCount(input.getCount())).orElseGet(input::copy);
            if (!host(server) || !canFunction() || eaten.isEmpty() || !ItemStack.matches(input, eaten.getLast())
                    || favored.map(holder -> (Object) holder.value()).orElse(null) != fresh.map(holder -> (Object) holder.value()).orElse(null)
                    || !ItemStack.matches(output, freshOutput) || MalumWorldRecipeBridge.unknownFavorWinner(server, input)) {
                refundCurrentWork(); return finishWork(changed, false, Status.CHANGED);
            }
            progressRequired = 80; progress++; changed = true;
            if (progress >= 80) {
                // Queue ownership precedes any output listener. Invalid gifts are returned unchanged.
                eaten.removeLast();
                if (input.is(MalumItems.BLIGHTED_GUNK)) {
                    streak = (int) Math.min(Integer.MAX_VALUE, (long) streak + input.getCount());
                    if (streak >= 4096) reachedStreakGoal = true;
                } else if (!output.isEmpty()) pending.add(output.copy());
                progress = eaten.isEmpty() ? 0 : 60;
                setChanged(); changed |= flushPending(server);
            }
            return finishWork(changed, true, Status.WORKING);
        } finally { updating = false; }
    }
    public int getStreak() { return streak; }
    public boolean hasStreakReward() { return reachedStreakGoal; }
    public int getQueuedStacks() { return eaten.size(); }
    public List<ItemStack> getEatenItems() { return eaten.stream().map(ItemStack::copy).toList(); }
    @Override public Component getWorkValue() { return reachedStreakGoal ? Component.translatable("gui.mekanism_magic.malum_work.ready") : Component.literal(streak + " / 4096"); }
    @Override protected boolean handleWorkAction(Player player, int action) { return false; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container); container.track(SyncableInt.create(() -> streak, v -> streak = v));
        container.track(SyncableBoolean.create(() -> reachedStreakGoal, v -> reachedStreakGoal = v));
    }
    @Override protected void saveWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        data.putInt("wellProgress", progress); data.putInt("streak", streak); data.putBoolean("reachedStreakGoal", reachedStreakGoal);
        ListTag queue = new ListTag(); for (ItemStack stack : eaten) queue.add(stack.save(registries)); data.put("eaten", queue);
    }
    @Override protected void loadWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        progress = Math.clamp(data.getInt("wellProgress"), 0, 80); progressRequired = 80;
        streak = Math.max(0, data.getInt("streak")); reachedStreakGoal = data.getBoolean("reachedStreakGoal"); eaten.clear();
        for (Tag entry : data.getList("eaten", Tag.TAG_COMPOUND)) { ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) entry); if (!stack.isEmpty()) eaten.add(stack); }
    }
}
