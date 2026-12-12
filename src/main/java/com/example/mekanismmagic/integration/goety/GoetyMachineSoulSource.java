package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.SEHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.Optional;

/** Real cage source plan. Callers commit their physical journal before the foreign void Loss event. */
public final class GoetyMachineSoulSource {
    private GoetyMachineSoulSource() { }
    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ITotem || stack.is(ModItems.SOUL_TRANSFER.get()));
    }
    public static int souls(ServerLevel level, ItemStack stack) {
        if (stack.getCount() != 1 || !accepts(stack)) return 0;
        if (stack.getItem() instanceof ITotem) {
            var data = stack.get(DataComponents.CUSTOM_DATA);
            return data == null ? 0 : Math.max(0, data.copyTag().getInt("Souls"));
        }
        ServerPlayer owner = owner(level, stack);
        return owner != null && SEHelper.getSEActive(owner) ? Math.max(0, SEHelper.getSESouls(owner)) : 0;
    }
    public static ServerPlayer owner(ServerLevel level, ItemStack stack) {
        if (!stack.is(ModItems.SOUL_TRANSFER.get()) || stack.getCount() != 1) return null;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.copyTag().hasUUID("owner")) return null;
        var player = level.getServer().getPlayerList().getPlayer(data.copyTag().getUUID("owner"));
        return player == null || player instanceof FakePlayer || player.isRemoved() || player.level() != level ? null : player;
    }
    public static Optional<Debit> plan(ServerLevel level, ItemStack stack, int amount, boolean strictCandle) {
        if (amount < 0 || stack.getCount() != 1 || !accepts(stack)) return Optional.empty();
        int available = souls(level, stack);
        if (available <= 0 || (strictCandle ? available <= amount : available < amount)) return Optional.empty();
        ItemStack replacement = stack.copy();
        ServerPlayer owner = null;
        if (replacement.getItem() instanceof ITotem) {
            CustomData.update(DataComponents.CUSTOM_DATA, replacement, tag -> tag.putInt("Souls", available - amount));
        } else {
            owner = owner(level, stack);
            if (owner == null || !SEHelper.getSEActive(owner)) return Optional.empty();
        }
        return Optional.of(new Debit(stack.copy(), replacement, owner, amount));
    }
    public record Debit(ItemStack original, ItemStack replacement, ServerPlayer owner, int amount) {
        public boolean matches(ItemStack current) { return ItemStack.matches(original, current); }
        public void notifyOwner() {
            if (owner != null) SEHelper.decreaseSoulsNoDiscount(owner, amount);
        }
    }
}
