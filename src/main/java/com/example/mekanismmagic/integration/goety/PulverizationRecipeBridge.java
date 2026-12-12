package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.crafting.PulverizeRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Original recipe order; native world semantics intentionally do not carry preview result components. */
public final class PulverizationRecipeBridge {
    private static final Map<RecipeManager, List<View>> CACHE = new WeakHashMap<>();
    private PulverizationRecipeBridge() { }
    public static synchronized List<View> scan(RecipeManager manager) {
        return CACHE.computeIfAbsent(manager, key -> key.getAllRecipesFor(ModRecipeSerializer.PULVERIZE_TYPE.get()).stream()
                .filter(h -> h.value().getClass() == PulverizeRecipe.class).map(h -> new View(h.id(), h.value())).toList());
    }
    public static synchronized void refresh(RecipeManager manager) { CACHE.remove(manager); scan(manager); }
    public static Optional<View> find(Level level, BlockState state) {
        var first = level.getRecipeManager().getRecipeFor(ModRecipeSerializer.PULVERIZE_TYPE.get(),
                new SingleRecipeInput(new ItemStack(state.getBlock())), level);
        if (first.isEmpty()) return Optional.empty();
        return scan(level.getRecipeManager()).stream().filter(view -> view.id.equals(first.get().id()) && view.recipe == first.get().value()).findFirst();
    }
    public record View(ResourceLocation id, PulverizeRecipe recipe) {
        public BlockState targetState(BlockState before) {
            return recipe.getBlockResult() == Blocks.CAVE_AIR ? Blocks.CAVE_AIR.defaultBlockState() : recipe.getBlockResult().withPropertiesOf(before);
        }
        public ItemStack product(Level level) {
            ItemStack preview = recipe.getResultItem(level.registryAccess());
            return preview == null || preview.isEmpty() ? ItemStack.EMPTY : new ItemStack(preview.getItem(), preview.getCount());
        }
    }
}
