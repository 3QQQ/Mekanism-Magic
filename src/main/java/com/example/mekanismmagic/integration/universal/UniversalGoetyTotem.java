package com.example.mekanismmagic.integration.universal;

import com.Polarice3.Goety.api.items.magic.ITotem;
import net.minecraft.world.item.ItemStack;

/** Only a real carried totem's components participate in resource-machine exchanges. */
final class UniversalGoetyTotem {
    private UniversalGoetyTotem() { }

    static boolean accepts(ItemStack stack) { return !stack.isEmpty() && stack.getItem() instanceof ITotem; }

    static int stored(ItemStack stack) {
        return accepts(stack) && stack.getCount() == 1 ? Math.max(0, ITotem.currentSouls(stack)) : 0;
    }

    static int capacity(ItemStack stack) {
        if (stack.getCount() != 1 || !(stack.getItem() instanceof ITotem totem)) return 0;
        var data = ITotem.tag(stack);
        return Math.max(0, data.contains(ITotem.MAX_SOUL_AMOUNT) ? ITotem.maximumSouls(stack) : totem.getMaxSouls());
    }

    static ItemStack withSouls(ItemStack stack, int amount) {
        ItemStack copy = stack.copy();
        if (!ITotem.tag(copy).contains(ITotem.MAX_SOUL_AMOUNT)) ITotem.setMaxSoulAmount(copy, capacity(stack));
        ITotem.setSoulsamount(copy, amount);
        return copy;
    }
}
