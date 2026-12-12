package com.example.mekanismmagic.integration.universal;

import mekanism.api.inventory.IInventorySlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;

/** Outputs and exclusive tool mutations resolved once from actual stock when a job is paid. */
record UniversalPaidOutcome(ItemStack output, ItemStack byproduct, int duration, List<MediaChange> mediaChanges,
                            UniversalProcessResidues.Credit residue, List<UniversalFluidInventory.Portion> fluidPlan,
                            double experience) {
    UniversalPaidOutcome(ItemStack output, ItemStack byproduct, int duration, List<MediaChange> mediaChanges,
            UniversalProcessResidues.Credit residue, List<UniversalFluidInventory.Portion> fluidPlan) {
        this(output, byproduct, duration, mediaChanges, residue, fluidPlan, 0);
    }
    UniversalPaidOutcome(ItemStack output, ItemStack byproduct, int duration, List<MediaChange> mediaChanges,
            UniversalProcessResidues.Credit residue) {
        this(output, byproduct, duration, mediaChanges, residue, List.of());
    }
    UniversalPaidOutcome(ItemStack output, ItemStack byproduct, int duration, List<MediaChange> mediaChanges) {
        this(output, byproduct, duration, mediaChanges, null);
    }
    UniversalPaidOutcome {
        output = output.copy();
        byproduct = byproduct.copy();
        mediaChanges = List.copyOf(mediaChanges);
        fluidPlan = List.copyOf(fluidPlan);
    }

    static Optional<UniversalPaidOutcome> pack(List<ItemStack> products, int duration, List<MediaChange> changes) {
        var stacks = new ArrayList<ItemStack>();
        for (var item : products) {
            if (item.isEmpty()) continue;
            int remainder = item.getCount();
            for (var existing : stacks) {
                if (!ItemStack.isSameItemSameComponents(existing, item)) continue;
                int moved = Math.min(remainder, Math.max(0, existing.getMaxStackSize() - existing.getCount()));
                existing.grow(moved);
                remainder -= moved;
            }
            while (remainder > 0) {
                if (stacks.size() == 2 || item.getMaxStackSize() < 1) return Optional.empty();
                int moved = Math.min(remainder, item.getMaxStackSize());
                stacks.add(item.copyWithCount(moved));
                remainder -= moved;
            }
        }
        return Optional.of(new UniversalPaidOutcome(stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst(),
                stacks.size() == 2 ? stacks.get(1) : ItemStack.EMPTY, duration, changes));
    }

    boolean matchesReservation(ItemStackHandler stock, Map<Integer, Integer> media) {
        var seen = new java.util.HashSet<Integer>();
        for (var change : mediaChanges) {
            var ref = UniversalMediaRef.fromLogical(change.slot());
            if (ref == null || ref.group() != UniversalMediaRef.Group.MEDIA || !seen.add(change.slot())
                    || media.getOrDefault(change.slot(), 0) != 1 || change.before().getCount() != 1
                    || change.after().getCount() > 1 || !ItemStack.matches(stock.getStackInSlot(change.slot()), change.before())) return false;
        }
        return duration > 0 && duration <= NativeProcessProjection.MAX_DURATION;
    }

    static boolean unchanged(ItemStackHandler snapshot, int[] debit, IntFunction<IInventorySlot> inputs,
                             Map<Integer, Integer> media, IntFunction<IInventorySlot> mediaSlots) {
        for (int slot = 0; slot < debit.length; slot++) {
            if (debit[slot] == 0) continue;
            var actual = inputs.apply(slot);
            if (actual == null || !ItemStack.matches(actual.getStack(), snapshot.getStackInSlot(slot))) return false;
        }
        for (int slot : media.keySet()) {
            var actual = mediaSlots.apply(slot);
            if (actual == null || !ItemStack.matches(actual.getStack(), snapshot.getStackInSlot(slot))) return false;
        }
        return true;
    }

    record MediaChange(int slot, ItemStack before, ItemStack after) {
        MediaChange {
            before = before.copy();
            after = after.copy();
        }
    }
}
