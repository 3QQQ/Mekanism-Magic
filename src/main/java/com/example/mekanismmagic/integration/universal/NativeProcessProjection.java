package com.example.mekanismmagic.integration.universal;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.EmptyBlockGetter;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Predicate;

/** Safe catalog projection shared across native mods. */
final class NativeProcessProjection {
    static final int MAX_DURATION = 72_000;

    private NativeProcessProjection() { }

    static boolean ordinaryBlock(ItemStack stack) {
        return ordinaryBlock(stack, BlockItem.class);
    }

    static boolean ordinaryBlock(ItemStack stack, Class<? extends BlockItem> itemClass) {
        if (stack.isEmpty() || stack.getItem().getClass() != itemClass) return false;
        var item = (BlockItem) stack.getItem();
        var state = item.getBlock().defaultBlockState();
        return item.getBlock().asItem() == item && ItemStack.isSameItemSameComponents(stack, new ItemStack(item))
                && !state.isAir() && !state.hasBlockEntity()
                && state.getFluidState().isEmpty() && state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 0;
    }

    /** Require the advertised components and reject extra data instead of discarding it during a fixed transform. */
    static Ingredient strictVariants(Ingredient source, Predicate<ItemStack> allowed) {
        var variants = Arrays.stream(source.getItems()).filter(stack -> !stack.isEmpty() && source.test(stack) && allowed.test(stack))
                .map(stack -> DataComponentIngredient.of(true, stack.copyWithCount(1))).toArray(Ingredient[]::new);
        return switch (variants.length) {
            case 0 -> Ingredient.EMPTY;
            case 1 -> variants[0];
            default -> CompoundIngredient.of(variants);
        };
    }

    // The old vat can return containers used as ingredients. Keep those definitions out until the common recipe can declare that remainder.
    static boolean returnsCraftingRemainders(Ingredient ingredient) {
        return Arrays.stream(ingredient.getItems()).anyMatch(stack -> !stack.getCraftingRemainingItem().isEmpty());
    }

    static List<UniversalProcessRecipe.Need> counted(List<Ingredient> ingredients) {
        var counts = new LinkedHashMap<Ingredient, Integer>();
        for (var ingredient : ingredients) {
            if (ingredient.isEmpty()) return List.of();
            counts.merge(ingredient, 1, Integer::sum);
        }
        var needs = new ArrayList<UniversalProcessRecipe.Need>();
        for (var entry : counts.entrySet()) {
            var ingredient = entry.getKey();
            int perSlot = Math.min(64, Arrays.stream(ingredient.getItems()).filter(stack -> !stack.isEmpty())
                    .mapToInt(ItemStack::getMaxStackSize).min().orElse(0));
            if (perSlot == 0) return List.of();
            for (int left = entry.getValue(); left > 0; left -= perSlot) {
                needs.add(new UniversalProcessRecipe.Need(ingredient, Math.min(left, perSlot)));
            }
        }
        return needs;
    }

    static void add(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id,
                            UniversalMachineProfile profile, List<UniversalProcessRecipe.Need> items,
                            List<UniversalProcessRecipe.Need> media, List<UniversalProcessRecipe.Liquid> fluids,
                            ItemStack result, int ticks, int magic) {
        add(out, id, profile, items, media, fluids, result, ticks, magic, false);
    }

    static void add(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id, UniversalMachineProfile profile,
                    List<UniversalProcessRecipe.Need> items, List<UniversalProcessRecipe.Need> media,
                    List<UniversalProcessRecipe.Liquid> fluids, ItemStack result, int ticks, int magic,
                    boolean requiresEnvironment) {
        outputs(out, id, profile, items, media, fluids, List.of(result), ticks, magic, requiresEnvironment);
    }

    static void outputs(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id, UniversalMachineProfile profile,
                        List<UniversalProcessRecipe.Need> items, List<UniversalProcessRecipe.Need> media,
                        List<UniversalProcessRecipe.Liquid> fluids, List<ItemStack> outputs, int ticks, int magic,
                        boolean requiresEnvironment) {
        if (outputs.isEmpty() || outputs.size() > 2
                || outputs.stream().anyMatch(stack -> stack.isEmpty() || stack.getCount() > stack.getMaxStackSize())) return;
        if ((items.isEmpty() && fluids.isEmpty()) || items.size() > profile.stockSize()
                || items.stream().anyMatch(need -> need.ingredient().isEmpty() || need.count() < 1 || need.count() > 64)
                || fluids.size() > 2 || fluids.stream().anyMatch(f -> f.stock().isEmpty() || f.stock().getAmount() > UniversalFluidInventory.CAPACITY)
                || ticks <= 0 || ticks > MAX_DURATION || magic < 0 || magic > UniversalMagicResources.MAGIC_CAPACITY) return;
        out.add(new RecipeHolder<>(id, new UniversalProcessRecipe(profile, UniversalProcessRecipe.DEFAULT_BRANCH,
                items, media, fluids, outputs.getFirst(), FluidStack.EMPTY, ticks, magic, requiresEnvironment,
                outputs.size() == 2 ? outputs.get(1) : ItemStack.EMPTY)));
    }
}
