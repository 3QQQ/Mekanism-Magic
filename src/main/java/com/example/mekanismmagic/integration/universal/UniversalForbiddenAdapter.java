package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.forbiddenarcanus.ClibanoRecipeSelector;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanus261Bridge;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog.ClibanoRecipeView;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog.FireType;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenRecipeDisplayCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Role;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Slot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** No native F&A classes occur outside this gated adapter or its existing compatibility facade. */
final class UniversalForbiddenAdapter {
    private static final int CONTEXT_SLOT = NativeMagicMachineBlockEntity.CONTAINMENT_SLOT;
    private static final int FUEL_SLOT = NativeMagicMachineBlockEntity.SACRIFICE_SLOT;

    private UniversalForbiddenAdapter() {
    }

    static Optional<MachineRecipeResult> findConversion(Level level, ItemStackHandler inventory) {
        if (!(level instanceof ServerLevel server)) return Optional.empty();
        return findConversion(server, inventory, ItemStack.EMPTY);
    }

    static final EarlyMagicSource WORKSTATION = new EarlyMagicSource() {
        @Override public int retainedSlot(Level level, UniversalMachineProfile profile, ItemStack item, boolean contextFree, boolean auxiliaryFree) {
            if (!isEnhancer(level, item)) return -1;
            if (contextFree) return CONTEXT_SLOT;
            return profile == UniversalMachineProfile.ASSEMBLY && auxiliaryFree ? FUEL_SLOT : -1;
        }
        public List<ExchangeType> exchanges() {
            return com.example.mekanismmagic.integration.common.resource.EssenceResources.IDS.stream()
                    .map(id -> new ExchangeType(id, 1, UniversalMagicResources.capacity(id),
                            "mekanism_magic.storage.essence." + id.getPath().substring("essence_".length()))).toList();
        }
        public Candidates match(Request r) {
            return Candidates.ordinary(workstationChoices(r.level(), r.stock(), r.profile() == UniversalMachineProfile.ASSEMBLY, r.tier()));
        }
        public void display(Level level, List<UniversalRecipeDisplay> out) { addDisplayRecipes(level, out); }
        @Override public void processes(Level level, List<net.minecraft.world.item.crafting.RecipeHolder<UniversalProcessRecipe>> out) {
            UniversalClibanoProcesses.append(level, out);
        }

    };

    static List<MachineRecipeResult> workstationChoices(Level level, ItemStackHandler inventory, boolean assembly, int tier) {
        return assembly && level instanceof ServerLevel server
                ? UniversalForbiddenForgeAdapter.forgeChoices(server, inventory, tier, UniversalForbiddenForgeAdapter.installedEnhancers(level, inventory))
                : List.of();
    }

    static List<MachineRecipeResult> choices(Level level, ItemStackHandler inventory, boolean assembly, int tier) {
        if (!(level instanceof ServerLevel server)) return List.of();
        var enhancer = inventory.getStackInSlot(CONTEXT_SLOT);
        var extra = inventory.getStackInSlot(FUEL_SLOT);
        if (!enhancer.isEmpty() && !isEnhancer(level, enhancer) || !extra.isEmpty() && !isEnhancer(level, extra)) return List.of();
        List<Integer> stock = new ArrayList<>();
        for (int i = 0; i < (assembly ? 9 : 2); i++) if (!inventory.getStackInSlot(i).isEmpty()) stock.add(i);
        List<MachineRecipeResult> result = new ArrayList<>();
        if (extra.isEmpty() && (!assembly || stock.size() == 2)) {
            for (int first : stock) {
                int second = assembly ? stock.get(1 - stock.indexOf(first)) : -1;
                var a = inventory.getStackInSlot(first);
                var b = second < 0 ? ItemStack.EMPTY : inventory.getStackInSlot(second);
                for (var view : ForbiddenArcanusRecipeCatalog.snapshot(server.getServer()).clibanoById().values()) {
                    if (!supports(view) || view.doubleInput() != assembly
                            || !ForbiddenArcanusRecipeCatalog.matchesClibano(server, view.id(), a, b, FireType.FIRE, enhancer)) continue;
                    ForbiddenArcanusRecipeCatalog.assembleClibano(server, view.id(), a, b, FireType.FIRE, enhancer)
                            .filter(output -> !output.isEmpty()).ifPresent(output -> result.add(new MachineRecipeResult(
                                    view.id(), output, view.cookingTimes().fire(), second < 0 ? List.of(new InputUse(first, 1))
                                    : List.of(new InputUse(first, 1), new InputUse(second, 1)), -1)));
                }
            }
        }
        if (assembly) result.addAll(UniversalForbiddenForgeAdapter.forgeChoices(server, inventory, tier, List.of(enhancer, extra)));
        return result;
    }

    static Optional<MachineRecipeResult> findLegacyConversion(Level level, ItemStackHandler inventory) {
        if (!(level instanceof ServerLevel server) || !inventory.getStackInSlot(FUEL_SLOT).isEmpty()) {
            return Optional.empty();
        }
        ItemStack enhancer = inventory.getStackInSlot(CONTEXT_SLOT);
        if (!enhancer.isEmpty() && !isEnhancer(level, enhancer)) return Optional.empty();
        return findConversion(server, inventory, enhancer);
    }

    private static Optional<MachineRecipeResult> findConversion(ServerLevel server, ItemStackHandler inventory,
            ItemStack enhancer) {
        for (int slot = 0; slot < 2; slot++) {
            Optional<MachineRecipeResult> found = find(server, inventory, slot, -1, enhancer);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    static Optional<MachineRecipeResult> findAssembly(Level level, ItemStackHandler inventory) {
        if (!(level instanceof ServerLevel server)) return Optional.empty();
        return findAssembly(server, inventory, ItemStack.EMPTY);
    }

    static Optional<MachineRecipeResult> findLegacyAssembly(Level level, ItemStackHandler inventory,
            int forgeTier) {
        if (!(level instanceof ServerLevel server)) return Optional.empty();
        ItemStack enhancer = inventory.getStackInSlot(CONTEXT_SLOT);
        if (!enhancer.isEmpty() && !isEnhancer(level, enhancer)) return Optional.empty();
        ItemStack secondEnhancer = inventory.getStackInSlot(FUEL_SLOT);
        if (secondEnhancer.isEmpty()) {
            var combustion = findAssembly(server, inventory, enhancer);
            if (combustion.isPresent()) return combustion;
        } else if (!isEnhancer(level, secondEnhancer)) {
            return Optional.empty();
        }
        return UniversalForbiddenForgeAdapter.findForge(server, inventory, forgeTier,
                List.of(enhancer, secondEnhancer));
    }

    private static Optional<MachineRecipeResult> findAssembly(ServerLevel server, ItemStackHandler inventory,
            ItemStack enhancer) {
        List<Integer> occupied = new ArrayList<>(2);
        for (int slot = 0; slot < 9; slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) {
                if (occupied.size() == 2) return Optional.empty();
                occupied.add(slot);
            }
        }
        return occupied.size() != 2 ? Optional.empty()
                : findEitherOrder(server, inventory, occupied.getFirst(), occupied.getLast(), enhancer);
    }

    static boolean isEnhancer(Level level, ItemStack stack) {
        return level != null && ForbiddenArcanus261Bridge.isEnhancerItem(level.registryAccess(), stack);
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            UniversalForbiddenForgeAdapter.registerCapabilities(event);
        }
    }

    private static Optional<MachineRecipeResult> findEitherOrder(ServerLevel server, ItemStackHandler inventory,
            int first, int second, ItemStack enhancer) {
        Optional<MachineRecipeResult> found = find(server, inventory, first, second, enhancer);
        return found.isPresent() ? found : find(server, inventory, second, first, enhancer);
    }

    static void addDisplayRecipes(Level level, List<UniversalRecipeDisplay> recipes) {
        var display = ForbiddenRecipeDisplayCatalog.read(level.getRecipeManager(), level.registryAccess());
        for (var entry : display.clibano()) {
            ClibanoRecipeView recipe = entry.recipe();
            int count = recipe.doubleInput() ? 2 : 1;
            if (!supports(recipe) || recipe.ingredients().size() != count || recipe.output().isEmpty()) continue;
            List<Slot> slots = new ArrayList<>();
            for (int index = 0; index < count; index++) {
                slots.add(new Slot(index, Role.CONSUMED,
                        UniversalRecipeCatalog.limitExamples(recipe.ingredients().get(index).examples())));
            }
            if (recipe.requiredEnhancer().isPresent()) {
                var enhancers = UniversalRecipeCatalog.limitExamples(entry.enhancerExamples());
                if (enhancers.isEmpty()) continue;
                slots.add(new Slot(CONTEXT_SLOT, Role.RETAINED, enhancers));
            }
            recipes.add(new UniversalRecipeDisplay(recipe.id(),
                    recipe.doubleInput() ? UniversalMachineProfile.ASSEMBLY : UniversalMachineProfile.CONVERSION,
                    slots, recipe.output(), recipe.cookingTimes().fire(), Map.of(), Map.of(), recipe.requiredEnhancer().isEmpty()));
        }
        UniversalForbiddenForgeAdapter.addDisplayRecipes(display.rituals(), recipes);
    }

    private static boolean supports(ClibanoRecipeView recipe) {
        return recipe.requiredFire() == FireType.FIRE;
    }

    private static Optional<MachineRecipeResult> find(
            ServerLevel server, ItemStackHandler inventory, int firstSlot, int secondSlot, ItemStack enhancer) {
        ItemStack first = inventory.getStackInSlot(firstSlot);
        if (first.isEmpty()) return Optional.empty();
        ItemStack second = secondSlot < 0 ? ItemStack.EMPTY : inventory.getStackInSlot(secondSlot);
        var selected = new ClibanoRecipeSelector()
                .select(server, first, second, FireType.FIRE, enhancer, ItemStack.EMPTY)
                .orElse(null);
        if (selected == null || selected.firstInputSlot() != 0
                || selected.view().doubleInput() != (secondSlot >= 0)
                || !supports(selected.view())) {
            return Optional.empty();
        }
        return ForbiddenArcanusRecipeCatalog.assembleClibano(server, selected.id(),
                        first, second, FireType.FIRE, enhancer)
                .filter(output -> !output.isEmpty())
                .map(output -> {
                    var inputs = new ArrayList<InputUse>();
                    inputs.add(new InputUse(firstSlot, selected.firstAmount()));
                    if (secondSlot >= 0) inputs.add(new InputUse(secondSlot, selected.secondAmount()));
                    return new MachineRecipeResult(selected.id(), output,
                            selected.view().cookingTimes().fire(), inputs, -1);
                });
    }
}
