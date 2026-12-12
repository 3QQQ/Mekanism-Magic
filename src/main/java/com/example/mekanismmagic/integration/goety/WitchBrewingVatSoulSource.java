package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.SEHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Inbuilt candlestick/cage assembly; its source is a real single item, not a synthetic soul tank. */
public final class WitchBrewingVatSoulSource {
    private WitchBrewingVatSoulSource() { }
    public static boolean accepts(ItemStack stack) { return !stack.isEmpty() && (stack.getItem() instanceof ITotem || stack.is(ModItems.SOUL_TRANSFER.get())); }
    public static Player owner(ServerLevel level, ItemStack stack) {
        // A transfer item is a link to a real live native account, not a portable soul reserve.
        // An entity left in the level during logout must not act as an offline account cache.
        return GoetyMachineSoulSource.owner(level, stack);
    }
    public static int souls(ServerLevel level, ItemStack stack) {
        if (stack.getCount() != 1 || !accepts(stack)) return 0;
        Player owner = owner(level, stack);
        if (owner != null && SEHelper.getSEActive(owner)) return SEHelper.getSESouls(owner);
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return stack.getItem() instanceof ITotem && data != null ? data.copyTag().getInt("Souls") : 0;
    }
    /** Strict >1 matches SoulCandlestick.drainSouls, including the real cage's native Loss event route. */
    public static boolean drainOne(ServerLevel level, ItemStack stack) {
        if (souls(level, stack) <= 1) return false;
        if (stack.getItem() instanceof ITotem) {
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null && data.copyTag().getInt("Souls") > 0) CustomData.update(DataComponents.CUSTOM_DATA, stack,
                    tag -> tag.putInt("Souls", tag.getInt("Souls") - 1));
        }
        Player owner = owner(level, stack);
        if (owner != null && SEHelper.getSEActive(owner) && SEHelper.getSESouls(owner) > 0)
            SEHelper.decreaseSoulsNoDiscount(owner, 1);
        // Native Loss returns void and may be modified/cancelled. One requested native step is
        // one accounted cauldron step, never inferred/retried from a player's observed balance.
        return true;
    }
}
