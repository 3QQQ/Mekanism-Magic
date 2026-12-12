package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.config.MainConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Exact native repair/charge amounts, with invalid overflowing configuration rejected. */
public final class SoulMendingPolicy {
    public static final ResourceLocation TRANSFER_GEM = ResourceLocation.fromNamespaceAndPath("goety", "soul_transfer");
    private SoulMendingPolicy() { }
    public static boolean isTarget(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ITotem || stack.isDamaged() && stack.isRepairable());
    }
    public static boolean isSource(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ITotem || isTransferGem(stack));
    }
    public static boolean isTransferGem(ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(TRANSFER_GEM);
    }
    public static int threshold(ServerLevel level, ItemStack target) {
        return threshold((Level) level, target);
    }
    public static int threshold(Level level, ItemStack target) {
        int enchantments = target.getAllEnchantments(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)).size();
        long threshold = (long) MainConfig.SoulMenderCost.get() * (1L + enchantments);
        return threshold < 0 || threshold > Integer.MAX_VALUE ? -1 : (int) threshold;
    }
    public static int period() {
        float ticks = MainConfig.SoulMenderSeconds.get().floatValue() * 20F;
        return !Float.isFinite(ticks) || ticks < 0 || ticks >= Integer.MAX_VALUE ? -1 : (int) ticks + 1;
    }
    public static boolean complete(ItemStack target) {
        return target.getItem() instanceof ITotem ? ITotem.isFull(target) : !target.isDamaged();
    }
    public static ItemStack applyOneStep(ItemStack original) {
        if (original.getCount() != 1) throw new IllegalArgumentException("Soul mending only mutates one physical target");
        ItemStack result = original.copy();
        if (result.getItem() instanceof ITotem) ITotem.increaseSouls(result, 1);
        else result.setDamageValue(Math.max(0, result.getDamageValue() - 1));
        return result;
    }
}
