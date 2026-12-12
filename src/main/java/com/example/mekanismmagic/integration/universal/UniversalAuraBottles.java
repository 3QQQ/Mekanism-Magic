package com.example.mekanismmagic.integration.universal;

import de.ellpeck.naturesaura.api.NaturesAuraAPI;
import de.ellpeck.naturesaura.items.ItemAuraBottle;
import de.ellpeck.naturesaura.items.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Converts the real Nature's Aura container without accessing the dimension's aura. */
public final class UniversalAuraBottles {
    public static final int CAPACITY = 20_000;
    static final int MAGIC_COST = CAPACITY / UniversalMagicResources.AURA_PER_MAGIC;
    private UniversalAuraBottles() { }

    static UniversalMagicExchangeRecipe bottleExchange(UniversalMagicExchangeRecipe original) {
        boolean filling = UniversalMagicResources.COMMON.equals(original.input());
        var aura = filling ? original.output() : original.input();
        var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                "production/bottled_aura/" + aura.getNamespace() + "/" + aura.getPath() + (filling ? "/fill" : "/empty"));
        int ticks = Math.ceilDiv(CAPACITY, filling ? original.outputAmount() : original.inputAmount()) * original.duration();
        return new UniversalMagicExchangeRecipe(id, original.input(), filling ? MAGIC_COST : CAPACITY,
                original.output(), filling ? CAPACITY : MAGIC_COST, ticks);
    }

    public static ItemStack input(UniversalMagicExchangeRecipe recipe) {
        return filling(recipe) ? empty() : filled(recipe.input());
    }

    public static ItemStack output(UniversalMagicExchangeRecipe recipe) {
        return filling(recipe) ? filled(recipe.output()) : empty();
    }

    static boolean accepts(UniversalMagicExchangeRecipe recipe, ItemStack stack) {
        return filling(recipe) ? stack.is(ModItems.BOTTLE_TWO_THE_REBOTTLING) : amount(stack, recipe.input()) == CAPACITY;
    }

    public static boolean filling(UniversalMagicExchangeRecipe recipe) {
        return UniversalMagicResources.COMMON.equals(recipe.input());
    }

    static int amount(ItemStack stack, ResourceLocation aura) {
        if (!stack.is(ModItems.AURA_BOTTLE)) return 0;
        var type = ItemAuraBottle.getType(stack);
        return type != null && aura.equals(type.getName()) ? CAPACITY : 0;
    }

    private static ItemStack empty() { return new ItemStack(ModItems.BOTTLE_TWO_THE_REBOTTLING); }

    private static ItemStack filled(ResourceLocation id) {
        var type = NaturesAuraAPI.AURA_TYPES.get(id);
        return type == null ? ItemStack.EMPTY : ItemAuraBottle.setType(new ItemStack(ModItems.AURA_BOTTLE), type);
    }
}
