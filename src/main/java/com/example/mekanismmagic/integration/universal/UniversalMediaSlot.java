package com.example.mekanismmagic.integration.universal;

import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntSupplier;
import java.util.function.Predicate;

/** One slot-level guard for GUI clicks, number-key swaps, quick move and automation. */
public final class UniversalMediaSlot extends InputInventorySlot {
    private final IntSupplier occupied;

    UniversalMediaSlot(Predicate<ItemStack> items, IntSupplier occupied, IContentsListener listener, int x, int y) {
        super(items, stack -> true, listener, x, y);
        this.occupied = occupied;
    }

    @Override
    public ItemStack extractItem(int amount, Action action, AutomationType automation) {
        return super.extractItem(Math.min(amount, availableAmount()), action, automation);
    }

    public int reservedAmount() { return Math.clamp(occupied.getAsInt(), 0, getCount()); }

    public int availableAmount() { return getCount() - reservedAmount(); }

    /** Whole-stack operations transfer before calling the slot's removal method. */
    public static boolean permitsMenuClick(net.minecraft.world.inventory.Slot slot, ItemStack carried,
            net.minecraft.world.inventory.ClickType action) {
        if (!(slot instanceof mekanism.common.inventory.container.slot.InventoryContainerSlot inventory)
                || !(inventory.getInventorySlot() instanceof UniversalMediaSlot media) || media.reservedAmount() == 0) return true;
        return switch (action) {
            case SWAP, QUICK_MOVE, CLONE -> false;
            case PICKUP -> carried.isEmpty() || ItemStack.isSameItemSameComponents(carried, media.getStack());
            // Mek delegates these removals to extractItem, which returns only free stock.
            default -> true;
        };
    }

}
