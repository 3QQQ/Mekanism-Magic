package com.example.mekanismmagic.integration.malum.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Actual world outcomes are display-only, never advertised as inventory/AE crafting output. */
public record MalumWorldRecipeCard(ResourceLocation id, String machine, List<List<ItemStack>> inputs,
                                  List<List<ItemStack>> catalysts, ItemStack result, boolean physicalResult) {
    public MalumWorldRecipeCard {
        inputs = inputs.stream().map(group -> group.stream().map(ItemStack::copy).toList()).toList();
        catalysts = catalysts.stream().map(group -> group.stream().map(ItemStack::copy).toList()).toList(); result = result.copy();
    }
}
