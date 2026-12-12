package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralAttunementExecution;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** Projects the native item swap; player attunement and its research rewards are handled by Astral Sorcery. */
final class UniversalAstralAttunement {
    private static final int TICKS = 500;

    private UniversalAstralAttunement() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var altar = new UniversalProcessRecipe.Need(Ingredient.of(BlocksAS.ATTUNEMENT_ALTAR.get()), 1);
        for (var constellation : RegistriesAS.REGISTRY_CONSTELLATIONS) {
            var key = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(constellation);
            if (key == null || constellation.getStars().isEmpty()) continue;
            var paper = DataComponentIngredient.of(false, DataComponentsAS.CONSTELLATION_PAPER.get(),
                    new ConstellationPaperComponent(constellation), ItemsAS.CONSTELLATION_PAPER.get());
            var media = List.of(altar, new UniversalProcessRecipe.Need(paper, 1));
            for (var crystal : List.of(ItemsAS.ROCK_CRYSTAL.get(), ItemsAS.CELESTIAL_CRYSTAL.get())) {
                var example = AstralAttunementExecution.attuneItem(level.registryAccess(), new ItemStack(crystal), constellation);
                if (example.isEmpty()) continue;
                var itemId = BuiltInRegistries.ITEM.getKey(crystal);
                var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic", "astral_attunement/"
                        + key.getNamespace() + "/" + key.getPath() + "/" + itemId.getPath());
                var recipe = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH,
                        List.of(new UniversalProcessRecipe.Need(Ingredient.of(crystal), 1)), media, List.of(), example,
                        FluidStack.EMPTY, TICKS, 1, true);
                out.add(new RecipeHolder<>(id, recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                    @Override public boolean supportsComponentPattern() { return true; }

                    @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                            Supplier<Optional<Map<Integer, Integer>>> reserve) {
                        return reserve.get().isPresent();
                    }

                    @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                            List<InputUse> used) {
                        if (used.size() != 1 || used.getFirst().count() != 1) return Optional.empty();
                        var item = stock.getStackInSlot(used.getFirst().slot());
                        var result = AstralAttunementExecution.attuneItem(server.registryAccess(), item, constellation);
                        return result.isEmpty() ? Optional.empty() : UniversalPaidOutcome.pack(List.of(result), TICKS, List.of());
                    }

                    @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                            List<InputUse> used, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                        return componentPatternProducts(server, stock, used);
                    }
                })));
            }
        }
    }
}
