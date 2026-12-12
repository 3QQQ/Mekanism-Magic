package com.example.mekanismmagic.integration.universal;

import com.Polarice3.Goety.common.blocks.ModBlocks;
import com.Polarice3.Goety.common.crafting.BrazierRecipe;
import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.crafting.CauldronSusStewRecipe;
import com.Polarice3.Goety.common.crafting.CursedInfuserRecipes;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatBlockEntity;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.NativeProcessProjection.*;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.ASSEMBLY;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.CONVERSION;

/** Imports only fixed, inventory-only native definitions into the shared executor. */
final class UniversalGoetyAdapter implements EarlyMagicSource {
    static final UniversalGoetyAdapter WORKSTATION = new UniversalGoetyAdapter();

    private UniversalGoetyAdapter() { }

    @Override
    public void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var recipes = level.getRecipeManager();
        for (var holder : recipes.getAllRecipesFor(ModRecipeSerializer.CURSED_INFUSER.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != CursedInfuserRecipes.class || recipe.getIngredients().size() != 1) continue;
            var media = recipe.isGrim()
                    ? List.of(new UniversalProcessRecipe.Need(Ingredient.of(ModBlocks.GRIM_INFUSER.get()), 1))
                    : List.<UniversalProcessRecipe.Need>of();
            add(out, holder.id(), CONVERSION, counted(recipe.getIngredients()), media, List.of(),
                    recipe.getResultItem(level.registryAccess()), recipe.getCookingTime(), 1);
        }
        for (var holder : recipes.getAllRecipesFor(ModRecipeSerializer.BRAZIER_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != BrazierRecipe.class || recipe.getIngredients().size() > 5 || recipe.getSoulCost() <= 0) continue;
            add(out, holder.id(), ASSEMBLY, counted(recipe.getIngredients()), List.of(), List.of(),
                    recipe.getResultItem(level.registryAccess()), recipe.getSoulCost(), recipe.getSoulCost());
        }
        for (var holder : recipes.getAllRecipesFor(ModRecipeSerializer.CAULDRON_TYPE.get())) {
            cauldron(level, holder, out);
        }
        pulverization(level, out);
        UniversalGoetyRitualAdapter.addProcesses(level, out);
    }

    private static void cauldron(Level level, RecipeHolder<CauldronRecipe> holder,
            List<RecipeHolder<UniversalProcessRecipe>> out) {
        var recipe = holder.value();
        boolean stew = recipe.getClass() == CauldronSusStewRecipe.class;
        var cookingInputs = List.copyOf(recipe.getIngredients());
        if (!stew && recipe.getClass() != CauldronRecipe.class || cookingInputs.isEmpty()
                || recipe.getSoulCost() < 0 || recipe.getLevelLeft() <= 0
                || cookingInputs.stream().anyMatch(NativeProcessProjection::returnsCraftingRemainders)) return;
        int portions = Math.min(3, recipe.getLevelLeft());
        var portion = recipe.getResultItem(level.registryAccess());
        if (portion.isEmpty() || portion.getCount() > portion.getMaxStackSize()) return;
        var roles = new ArrayList<>(cookingInputs);
        if (!recipe.getTakeWith().isEmpty()) {
            for (int i = 0; i < portions; i++) roles.add(recipe.getTakeWith());
        }
        var items = counted(roles);
        int soulCost = recipe.getSoulCost();
        if (items.isEmpty() || items.size() > ASSEMBLY.stockSize()
                || soulCost > MAX_DURATION - WitchBrewingVatBlockEntity.HEAT_TICKS) return;
        var water = new UniversalProcessRecipe.Liquid(
                new FluidStack(Fluids.WATER, WitchBrewingVatBlockEntity.WATER_CAPACITY), 10_000);
        int ticks = WitchBrewingVatBlockEntity.HEAT_TICKS + soulCost;
        int magic = Math.max(1, soulCost);
        var result = portion.copyWithCount(portion.getCount() * portions);
        if (!stew && result.getCount() <= result.getMaxStackSize()) {
            add(out, holder.id(), ASSEMBLY, items, List.of(), List.of(water), result, ticks, magic);
            return;
        }

        var work = new UniversalProcessRecipe(ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH, items, List.of(), List.of(water),
                result, FluidStack.EMPTY, ticks, magic);
        var nativeView = new WitchBrewingVatRecipeBridge.CraftView(holder.id(), recipe);
        out.add(new RecipeHolder<>(holder.id(), work.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean supportsFixedPattern() { return !stew; }
            @Override public boolean supportsComponentPattern() { return stew; }
            @Override public boolean acceptsPatternFocus(int index, ItemStack stack) {
                return net.minecraft.world.level.block.Block.byItem(stack.getItem()) instanceof net.minecraft.world.level.block.FlowerBlock;
            }
            @Override public boolean remembersPatternProduct() { return stew; }

            @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> paid, ItemStack declared) {
                return stew ? product(level, stock, paid) : declared;
            }

            private ItemStack product(Level world, ItemStackHandler stock, List<InputUse> paid) {
                if (!stew) return result;
                return UniversalPaidIngredients.assign(stock, paid, roles).map(actual -> {
                    var pot = new SimpleContainer(actual.subList(0, cookingInputs.size()).toArray(ItemStack[]::new));
                    var single = WitchBrewingVatRecipeBridge.craftResult(nativeView, pot, world);
                    return single.copyWithCount(single.getCount() * portions);
                }).orElse(ItemStack.EMPTY);
            }

            @Override public boolean accepts(ItemStackHandler stock, List<InputUse> paid) {
                return !stew || !product(level, stock, paid).isEmpty();
            }

            @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> paid) {
                var output = product(server, stock, paid);
                return output.isEmpty() ? Optional.empty()
                        : Optional.of(new UniversalPaidOutcome(output, ItemStack.EMPTY, ticks, List.of()));
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> paid, Map<Integer, Integer> media, UniversalFluidInventory tanks) {
                // The paid pending buffer splits one product identity across normal output slots.
                return componentPatternProducts(server, stock, paid);
            }
        })));
    }

    @Override public List<ExchangeType> exchanges() {
        return List.of(new ExchangeType(UniversalMagicResources.GOETY_SOUL, 1, UniversalMagicResources.MAGIC_CAPACITY,
                "mekanism_magic.storage.totem_souls"));
    }

    @Override public boolean supportsExactDynamicOrders() { return true; }

    @Override public void dynamicProcesses(Request request, List<com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult> results) {
        UniversalGoetyRepair.match(request, results);
    }

    @Override public void display(Level level, List<UniversalRecipeDisplay> out) {
        UniversalGoetyRepair.display(level, out);
    }

    private static void pulverization(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var spell = new PulverizeSpell();
        long ticks = (long) Math.max(1, spell.defaultCastDuration()) + Math.max(0, spell.defaultSpellCooldown());
        if (ticks > MAX_DURATION) return;
        var focus = List.of(new UniversalProcessRecipe.Need(Ingredient.of(ModItems.PULVERIZE_FOCUS.get()), 1));
        for (var view : PulverizationRecipeBridge.scan(level.getRecipeManager())) {
            var recipe = view.recipe();
            var transformed = recipe.getBlockResult();
            boolean hasBlock = !transformed.defaultBlockState().isAir();
            ItemStack product = recipe.getResultItem(level.registryAccess());
            ItemStack result = hasBlock ? new ItemStack(transformed) : product;
            if (result.isEmpty() || hasBlock && !ordinaryBlock(result)) continue;
            var input = strictVariants(recipe.ingredient, stack -> ordinaryBlock(stack)
                    && (!hasBlock || transformed.withPropertiesOf(((BlockItem) stack.getItem()).getBlock().defaultBlockState())
                            .equals(transformed.defaultBlockState())));
            if (!input.isEmpty()) {
                var products = hasBlock && !product.isEmpty() ? List.of(result, product) : List.of(result);
                outputs(out, view.id(), CONVERSION, List.of(new UniversalProcessRecipe.Need(input, 1)), focus, List.of(),
                        products, (int) ticks, Math.max(1, spell.defaultSoulCost()), false);
            }
        }
    }

}
