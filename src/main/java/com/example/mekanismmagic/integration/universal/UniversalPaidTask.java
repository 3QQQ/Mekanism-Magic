package com.example.mekanismmagic.integration.universal;

import mekanism.api.inventory.IInventorySlot;
import mekanism.api.SerializerHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;


/** A paid item operation. Media reservations are references to live stock, never refundable copies. */
record UniversalPaidTask(ResourceLocation id, int ticks, long energyPerTick, int magic, List<ItemStack> paidItems,
                         Map<Integer, Integer> media, ItemStack output, ItemStack byproduct,
                         int upgradeTier, boolean spiritTrade, UniversalFluidInventory.Payment fluid,
                         List<UniversalPaidOutcome.MediaChange> mediaChanges, UniversalProcessResidues.Credit residue,
                         double experience) {
    UniversalPaidTask(ResourceLocation id, int ticks, long energyPerTick, int magic, List<ItemStack> paidItems,
                      Map<Integer, Integer> media, ItemStack output, ItemStack byproduct, int upgradeTier,
                      boolean spiritTrade, UniversalFluidInventory.Payment fluid,
                      List<UniversalPaidOutcome.MediaChange> mediaChanges, UniversalProcessResidues.Credit residue) {
        this(id, ticks, energyPerTick, magic, paidItems, media, output, byproduct, upgradeTier, spiritTrade,
                fluid, mediaChanges, residue, 0);
    }
    UniversalPaidTask(ResourceLocation id, int ticks, long energyPerTick, int magic, List<ItemStack> paidItems,
                      Map<Integer, Integer> media, ItemStack output, ItemStack byproduct, int upgradeTier, boolean spiritTrade,
                      UniversalFluidInventory.Payment fluid, List<UniversalPaidOutcome.MediaChange> mediaChanges) {
        this(id, ticks, energyPerTick, magic, paidItems, media, output, byproduct, upgradeTier, spiritTrade,
                fluid, mediaChanges, null);
    }
    UniversalPaidTask(ResourceLocation id, int ticks, long energyPerTick, int magic, List<ItemStack> paidItems,
                      Map<Integer, Integer> media, ItemStack output, ItemStack byproduct, int upgradeTier, boolean spiritTrade,
                      UniversalFluidInventory.Payment fluid) {
        this(id, ticks, energyPerTick, magic, paidItems, media, output, byproduct, upgradeTier, spiritTrade, fluid, List.of());
    }

    UniversalPaidTask(ResourceLocation id, int ticks, long energyPerTick, int magic, List<ItemStack> paidItems,
                      Map<Integer, Integer> media, ItemStack output, ItemStack byproduct, int upgradeTier, boolean spiritTrade) {
        this(id, ticks, energyPerTick, magic, paidItems, media, output, byproduct, upgradeTier, spiritTrade, UniversalFluidInventory.Payment.EMPTY);
    }
    UniversalPaidTask {
        paidItems = paidItems.stream().map(ItemStack::copy).toList();
        media = Map.copyOf(media);
        output = output.copy();
        byproduct = byproduct.copy();
        mediaChanges = List.copyOf(mediaChanges);
        if (!Double.isFinite(experience) || experience < 0) experience = 0;
    }

    /** Check the whole debit first. Slot listeners run on the same server thread as the transaction. */
    static List<ItemStack> debit(int[] counts, IntFunction<IInventorySlot> slots) {
        var paid = new ArrayList<ItemStack>();
        for (int i = 0; i < counts.length; i++) {
            int count = counts[i];
            if (count == 0) continue;
            IInventorySlot slot = slots.apply(i);
            if (count < 0 || slot == null || slot.getCount() < count) return null;
            paid.add(slot.getStack().copyWithCount(count));
        }
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) continue;
            IInventorySlot slot = slots.apply(i);
            slot.setStack(slot.getStack().copyWithCount(slot.getCount() - counts[i]));
        }
        return paid;
    }

    boolean matchesMedia(IntFunction<IInventorySlot> slots) {
        for (var change : mediaChanges) {
            var slot = slots.apply(change.slot());
            if (!(slot instanceof UniversalMediaSlot) || !ItemStack.matches(slot.getStack(), change.before())) return false;
        }
        return true;
    }

    void settleMedia(IntFunction<IInventorySlot> slots) {
        // The resulting item can be a fractured variant which the locked input would reject.
        for (var change : mediaChanges) {
            var slot = (UniversalMediaSlot) slots.apply(change.slot());
            slot.setStackUnchecked(change.after().copy());
        }
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putString("recipe", id.toString());
        tag.putInt("ticks", ticks);
        tag.putLong("fe", energyPerTick);
        tag.putInt("common_magic", magic);
        tag.put("paid_items", saveItems(paidItems, registries));
        if (!output.isEmpty()) tag.put("output", SerializerHelper.saveOversized(registries, output));
        if (!byproduct.isEmpty()) tag.put("byproduct", SerializerHelper.saveOversized(registries, byproduct));
        tag.putInt("upgrade", upgradeTier);
        tag.put("fluid", fluid.save(registries));
        if (residue != null) tag.put("residue", residue.save(registries));
        if (experience > 0) tag.putDouble("experience", experience);
        tag.putBoolean("spirit_trade", spiritTrade);
        var reservations = new ListTag();
        media.forEach((slot, amount) -> {
            var ref = UniversalMediaRef.fromLogical(slot);
            if (ref != null) reservations.add(ref.save(amount));
        });
        tag.put("reservations", reservations);
        if (!mediaChanges.isEmpty()) {
            var changes = new ListTag();
            for (var change : mediaChanges) {
                var ref = UniversalMediaRef.fromLogical(change.slot());
                if (ref == null || ref.group() != UniversalMediaRef.Group.MEDIA) throw new IllegalStateException("Invalid exclusive media slot");
                var row = ref.save(1);
                row.put("before", SerializerHelper.saveOversized(registries, change.before()));
                if (!change.after().isEmpty()) row.put("after", SerializerHelper.saveOversized(registries, change.after()));
                changes.add(row);
            }
            tag.put("media_changes", changes);
        }
        return tag;
    }

    static UniversalPaidTask load(CompoundTag tag, HolderLookup.Provider registries) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("recipe"));
        if (id == null || id.getPath().isEmpty()) return null;
        Map<Integer, Integer> media = new TreeMap<>();
        var reservations = tag.getList("reservations", Tag.TAG_COMPOUND);
        for (int i = 0; i < reservations.size(); i++) {
            var row = reservations.getCompound(i);
            var ref = UniversalMediaRef.read(row);
            if (ref != null && row.getInt("count") > 0) media.put(ref.logicalSlot(), row.getInt("count"));
        }
        // Only the previous development format used native logical indices here.
        var old = tag.getCompound("media");
        for (String key : old.getAllKeys()) {
            try {
                int slot = Integer.parseInt(key);
                int count = old.getInt(key);
                if (UniversalMediaRef.fromLogical(slot) != null && count > 0) media.putIfAbsent(slot, count);
            } catch (NumberFormatException ignored) {
                // Unrecognized reservation keys have no physical slot.
            }
        }
        var changes = new ArrayList<UniversalPaidOutcome.MediaChange>();
        var changedSlots = new java.util.HashSet<Integer>();
        var savedChanges = tag.getList("media_changes", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedChanges.size(); i++) {
            var row = savedChanges.getCompound(i);
            var ref = UniversalMediaRef.read(row);
            if (ref == null || ref.group() != UniversalMediaRef.Group.MEDIA
                    || media.getOrDefault(ref.logicalSlot(), 0) != 1 || !changedSlots.add(ref.logicalSlot())) return null;
            var before = SerializerHelper.parseOversizedOptional(registries, row.getCompound("before"));
            var after = SerializerHelper.parseOversizedOptional(registries, row.getCompound("after"));
            if (before.getCount() != 1 || after.getCount() > 1 || row.contains("after") && after.isEmpty()) return null;
            changes.add(new UniversalPaidOutcome.MediaChange(ref.logicalSlot(), before, after));
        }
        return new UniversalPaidTask(id, Math.max(1, tag.getInt("ticks")), Math.max(0, tag.getLong("fe")),
                Math.max(0, tag.getInt("common_magic")), loadItems(tag.getList("paid_items", Tag.TAG_COMPOUND), registries),
                media, SerializerHelper.parseOversizedOptional(registries, tag.getCompound("output")),
                SerializerHelper.parseOversizedOptional(registries, tag.getCompound("byproduct")),
                Math.clamp(tag.getInt("upgrade"), 0, 5), tag.getBoolean("spirit_trade"),
                UniversalFluidInventory.Payment.load(tag.getCompound("fluid"), registries), changes,
                UniversalProcessResidues.Credit.load(tag.getCompound("residue"), registries), tag.getDouble("experience"));
    }

    static ListTag saveItems(List<ItemStack> items, HolderLookup.Provider registries) {
        var saved = new ListTag();
        for (var item : items) {
            if (!item.isEmpty()) saved.add(SerializerHelper.saveOversized(registries, item));
        }
        return saved;
    }

    static List<ItemStack> loadItems(ListTag tag, HolderLookup.Provider registries) {
        var items = new ArrayList<ItemStack>();
        for (int i = 0; i < tag.size(); i++) {
            var stack = SerializerHelper.parseOversizedOptional(registries, tag.getCompound(i));
            if (!stack.isEmpty()) items.add(stack);
        }
        return items;
    }
}
