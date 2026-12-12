package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe.Demand;
import com.example.mekanismmagic.integration.malum.MalumRecipeCatalog;
import com.example.mekanismmagic.integration.malum.UnchainedTransmuterBlockEntity;
import com.sammy.malum.common.recipe.UnchainedTransmutationRecipe;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The native resolver needs the component-bearing primary item. The player can put it in any material slot.
 */
final class UniversalMalumAdapter implements EarlyMagicSource {
    static final UniversalMalumAdapter WORKSTATION = new UniversalMalumAdapter();

    private UniversalMalumAdapter() {
    }

    @Override public List<CollectorProgram> collectors() { return List.of(UniversalMalumHarvest.PROGRAM); }

    @Override
    public void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        UniversalMalumMaterialProcesses.append(level, out);
        UniversalMalumVoidFavor.append(level, out);
        UniversalMalumFocusing.append(level, out);
        var catalysts = Ingredient.of(BuiltInRegistries.ITEM.stream().map(ItemStack::new)
                .filter(UnchainedTransmuterBlockEntity::isCatalyst));
        if (catalysts.isEmpty()) return;
        var media = List.of(new UniversalProcessRecipe.Need(catalysts, 1));
        for (var holder : level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.UNCHAINED_TRANSMUTATION.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != UnchainedTransmutationRecipe.class) continue;
            var input = NativeProcessProjection.strictVariants(recipe.ingredient, UnchainedTransmuterBlockEntity::ordinaryBlock);
            var result = recipe.output.copyWithCount(1);
            if (!input.isEmpty() && UnchainedTransmuterBlockEntity.ordinaryBlock(result)) {
                NativeProcessProjection.add(out, holder.id(), UniversalMachineProfile.CONVERSION,
                        List.of(new UniversalProcessRecipe.Need(input, 1)), media, List.of(), result, 100, 1);
            }
        }
    }

    @Override public boolean supportsExactDynamicOrders() { return true; }

    static Optional<UniversalRepair> repair(Level level, ResourceLocation id) {
        return MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess()).repairRecipes().stream()
                .filter(recipe -> recipe.id().equals(id) && !recipe.examples().isEmpty())
                .findFirst().map(recipe -> new UniversalRepair(recipe::result, recipe::acceptsAuxiliary));
    }

    @Override
    public void dynamicProcesses(Request request, List<MachineRecipeResult> out) {
        if (request.profile() != UniversalMachineProfile.CONVERSION) return;
        var catalog = MalumRecipeCatalog.snapshot(request.level().getRecipeManager(), request.level().registryAccess());
        for (int primary = 0; primary < 9; primary++) {
            var target = request.stock().getStackInSlot(primary);
            if (target.isEmpty() || target.getCount() != 1) continue;
            ItemStackHandler view = null;
            int selected = primary;
            for (var repair : catalog.repairRecipes()) {
                if (request.choice() != null && !request.choice().equals(repair.id()) || !repair.acceptsTarget(target)) continue;
                if (view == null) {
                    view = new ItemStackHandler(16);
                    for (int i = 0; i < 9; i++) view.setStackInSlot(i, request.stock().getStackInSlot(swap(i, selected)));
                }
                repair.prepare(view).ifPresent(result -> out.add(new MachineRecipeResult(result.id(), result.output(),
                        result.duration(), result.inputs().stream().map(use -> new InputUse(swap(use.slot(), selected), use.count())).toList(),
                        -1, -1, null, null, Map.of(UniversalMagicResources.COMMON, 1))));
            }
        }
    }

    private static int swap(int index, int primary) {
        return index == 0 ? primary : index == primary ? 0 : index;
    }

    @Override
    public void display(Level level, List<UniversalRecipeDisplay> out) {
        var catalog = MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
        for (var recipe : catalog.repairRecipes()) {
            if (recipe.examples().isEmpty()) continue;
            var example = recipe.examples().getFirst();
            var materials = new ArrayList<Demand>();
            materials.add(recipe.material());
            materials.addAll(recipe.spirits());
            var needs = new ArrayList<UniversalRecipeDisplay.Slot>();
            needs.add(new UniversalRecipeDisplay.Slot(0, UniversalRecipeDisplay.Role.CONSUMED, List.of(example.input())));
            for (var demand : materials) {
                needs.add(new UniversalRecipeDisplay.Slot(needs.size(), UniversalRecipeDisplay.Role.CONSUMED, demand.examples()));
            }
            out.add(new UniversalRecipeDisplay(recipe.id(), UniversalMachineProfile.CONVERSION, needs, example.output(),
                    com.example.mekanismmagic.integration.malum.MalumRepairRecipe.DURATION,
                    Map.of(UniversalMagicResources.COMMON, 1), Map.of(), false, List.of(), 0,
                    List.of(), FluidStack.EMPTY, true));
        }
    }
}
