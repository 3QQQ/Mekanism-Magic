package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.BoundedSlotMatcher;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.OUTPUT_SLOT;
import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.SACRIFICE_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;

/** Shared recipe catalog projection for counted prefix detection and item intake filters. */
final class UniversalIntake {
    private static final WeakHashMap<Level, List<UniversalRecipeDisplay>> CATALOGS = new WeakHashMap<>();
    private static long generation;

    private UniversalIntake() {}

    static boolean hasExactRequest(ItemStackHandler stock, UniversalMachineProfile profile) {
        return (ModCompatibility.arsNouveauMachineContentEnabled() && UniversalArsAdapter.hasPatternRequest(stock, profile.inputCount()))
                || (ModCompatibility.naturesAuraLoaded() && UniversalNatureAdapter.hasPatternRequest(stock, profile.inputCount()));
    }

    private static synchronized List<UniversalRecipeDisplay> catalog(Level level) {
        return CATALOGS.computeIfAbsent(level, UniversalRecipeCatalog::read);
    }

    static synchronized void invalidate() { CATALOGS.clear(); generation++; }
    static synchronized long generation() { return generation; }

    static ResourceLocation branch(Level level, ResourceLocation id) {
        return UniversalProcessRecipe.find(level, id).map(UniversalProcessRecipe::branch).orElse(UniversalProcessRecipe.DEFAULT_BRANCH);
    }

    static boolean validLock(Level level, UniversalRecipeSelection selection) {
        return !selection.locked() || selection.accepts(selection.lockId(), branch(level, selection.lockId()));
    }

    static boolean catalogContains(Level level, UniversalMachineProfile profile, ResourceLocation id, ResourceLocation branch) {
        return branch(level, id).equals(branch) && catalog(level).stream().anyMatch(recipe ->
                recipe.profile() == profile && recipe.id().equals(id) && UniversalRecipeCatalog.canLock(level, recipe));
    }

    static ItemStack preview(Level level, UniversalMachineProfile profile, ResourceLocation id) {
        if (id == null || level == null) return ItemStack.EMPTY;
        return catalog(level).stream().filter(row -> row.profile() == profile && row.id().equals(id))
                .map(UniversalRecipeDisplay::output).findFirst().orElse(ItemStack.EMPTY);
    }

    static boolean acceptsFluid(Level level, UniversalMachineProfile profile, ResourceLocation locked, FluidStack stack) {
        if (stack.isEmpty() || level == null) return false;
        if (locked == null) return true;
        return UniversalProcessRecipe.find(level, locked).filter(recipe -> recipe.profile() == profile)
                .stream().flatMap(recipe -> recipe.fluids().stream())
                .anyMatch(need -> FluidStack.isSameFluidSameComponents(need.stock(), stack));
    }

    static boolean acceptsMedium(Level level, UniversalMachineProfile profile, ResourceLocation locked, ItemStack stack) {
        if (level == null || level.isClientSide()) return true;
        var declaration = locked == null ? null : UniversalProcessRecipe.find(level, locked).orElse(null);
        if (profile == UniversalMachineProfile.ASSEMBLY && ModCompatibility.forbiddenArcanusIntegrationEnabled()
                && (locked == null || UniversalForbiddenForgeAdapter.isForgeRecipe(level, locked))
                && UniversalForbiddenAdapter.isEnhancer(level, stack)) return true;
        if (declaration != null && declaration.profile() == profile && declaration.paidResolver() != null) {
            return declaration.paidResolver().acceptsOptionalMedium(stack)
                    || declaration.media().stream().anyMatch(need -> need.ingredient().test(stack));
        }
        return catalog(level).stream().filter(row -> row.profile() == profile && (locked == null || locked.equals(row.id())))
                .flatMap(row -> row.slots().stream()).filter(slot -> slot.role() == UniversalRecipeDisplay.Role.RETAINED
                        || slot.role() == UniversalRecipeDisplay.Role.SELECTOR)
                .flatMap(slot -> slot.variants().stream()).anyMatch(example -> example.getItem() == stack.getItem());
    }

    static Predicate<ItemStack> itemFilter(Level level, UniversalMachineProfile profile, ResourceLocation id) {
        var repair = UniversalRepair.find(level, profile, id);
        if (repair.isPresent()) return repair.get()::accepts;
        Set<Item> items = new HashSet<>();
        if (id != null) {
            for (var recipe : catalog(level)) {
                if (recipe.profile() != profile || !recipe.id().equals(id) || !UniversalRecipeCatalog.canLock(level, recipe)) continue;
                for (var ingredient : recipe.slots()) {
                    ingredient.variants().forEach(stack -> items.add(stack.getItem()));
                }
            }
        }
        return stack -> items.contains(stack.getItem()) || acceptsDynamicIngredient(level, profile, id, stack);
    }

    private static boolean acceptsDynamicIngredient(Level level, UniversalMachineProfile profile, ResourceLocation id, ItemStack stack) {
        return profile == UniversalMachineProfile.ASSEMBLY && ModCompatibility.arsNouveauMachineContentEnabled()
                && UniversalArsAdapter.acceptsDynamicApparatusInput(level, id, stack)
                || profile == UniversalMachineProfile.RITUAL && ModCompatibility.occultismLoaded()
                && com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.allowsExactRitualSetup(level, id, stack);
    }

    static boolean prefix(Level level, UniversalMachineProfile profile, ItemStackHandler stock, MachineRecipeResult result) {
        List<ItemStack> spent = new ArrayList<>();
        for (var use : result.inputs()) spent.add(stock.getStackInSlot(use.slot()).copyWithCount(use.count()));
        if (result.activationSlot() >= 0) spent.add(stock.getStackInSlot(result.activationSlot()).copyWithCount(1));
        if (result.specialInputSlot() >= 0) spent.add(stock.getStackInSlot(result.specialInputSlot()).copyWithCount(1));
        for (var recipe : catalog(level)) {
            if (recipe.profile() != profile || recipe.id().equals(result.id())) continue;
            var smallFluids = UniversalProcessRecipe.find(level, result.id()).map(UniversalProcessRecipe::fluids).orElse(List.of());
            var declaration = UniversalProcessRecipe.find(level, recipe.id()).orElse(null);
            if (declaration != null && declaration.paidResolver() != null && declaration.paidResolver().requiresSelection()) continue;
            var largeFluids = declaration == null ? List.<UniversalProcessRecipe.Liquid>of() : declaration.fluids();
            if (!fluidSubset(smallFluids, largeFluids)) continue;
            int smallAmount = smallFluids.stream().mapToInt(cost -> cost.stock().getAmount()).sum();
            int largeAmount = largeFluids.stream().mapToInt(cost -> cost.stock().getAmount()).sum();
            if (countedSubset(spent, recipe.slots(), largeAmount > smallAmount)) return true;
        }
        return false;
    }

    static boolean strictPrefix(List<ItemStack> spent, List<UniversalRecipeDisplay.Slot> other) {
        return countedSubset(spent, other, false);
    }

    private static boolean fluidSubset(List<UniversalProcessRecipe.Liquid> smaller, List<UniversalProcessRecipe.Liquid> larger) {
        for (var requirement : smaller) {
            int demand = smaller.stream().filter(other -> FluidStack.isSameFluidSameComponents(requirement.stock(), other.stock()))
                    .mapToInt(other -> other.stock().getAmount()).sum();
            int available = larger.stream().filter(other -> FluidStack.isSameFluidSameComponents(requirement.stock(), other.stock()))
                    .mapToInt(other -> other.stock().getAmount()).sum();
            if (demand > available) return false;
        }
        return true;
    }

    private static boolean countedSubset(List<ItemStack> spent, List<UniversalRecipeDisplay.Slot> other, boolean properFluidPrefix) {
        int units = spent.stream().mapToInt(ItemStack::getCount).sum();
        if (units == 0) return properFluidPrefix;
        if (units > OUTPUT_SLOT * 64) return false;
        var needs = other.stream().filter(slot -> slot.role() == UniversalRecipeDisplay.Role.CONSUMED
                || slot.role() == UniversalRecipeDisplay.Role.ACTIVATION).map(UniversalRecipeDisplay.Slot::variants)
                .filter(items -> !items.isEmpty()).toList();
        int[] capacities = needs.stream().mapToInt(items -> items.getFirst().getCount()).toArray();
        int total = java.util.Arrays.stream(capacities).sum();
        if (total < units || total == units && !properFluidPrefix) return false;
        boolean[][] matching = new boolean[units][needs.size()];
        int row = 0;
        for (var part : spent) {
            boolean[] compatible = new boolean[needs.size()];
            for (int i = 0; i < needs.size(); i++) {
                compatible[i] = needs.get(i).stream().anyMatch(example ->
                        example.getItem() == part.getItem() && (example.getComponentsPatch().isEmpty()
                                || ItemStack.isSameItemSameComponents(example, part)));
            }
            for (int count = 0; count < part.getCount(); count++) matching[row++] = compatible;
        }
        return BoundedSlotMatcher.match(matching, capacities).isPresent();
    }

    static Map<Integer, Integer> reserveProcessMedia(UniversalProcessRecipe declaration, ItemStackHandler stock,
            int[] debit, java.util.function.IntUnaryOperator occupied) {
        var reserved = declaration.reserveMedia(stock, occupied);
        if (reserved.isEmpty() && declaration.paidResolver() != null) {
            reserved = declaration.paidResolver().reserveLegacyMedia(stock, debit, occupied);
        }
        return reserved.orElse(null);
    }

    static Map<Integer, Integer> occupiedMedia(Level level, UniversalMachineProfile profile, ItemStackHandler stock,
            MachineRecipeResult result, int[] debit) {
        var media = new HashMap<Integer, Integer>();
        // Existing context and ritual setup slots are already persistent.
        for (int slot = CONTEXT_SLOT; slot <= SACRIFICE_SLOT; slot++) {
            int count = stock.getStackInSlot(slot).getCount();
            if (debit[slot] == 0 && count > 0) media.put(slot, count);
        }
        for (var definition : catalog(level)) {
            if (definition.profile() != profile || !definition.id().equals(result.id())) continue;
            for (var role : definition.slots()) {
                if (role.role() != UniversalRecipeDisplay.Role.RETAINED) continue;
                var variants = role.variants();
                for (int slot = 0; slot < profile.inputCount(); slot++) {
                    if (debit[slot] > 0 || stock.getStackInSlot(slot).isEmpty()) continue;
                    ItemStack actual = stock.getStackInSlot(slot);
                    if (variants.stream().anyMatch(example -> example.getItem() == actual.getItem())) {
                        media.put(slot, Math.min(actual.getCount(), variants.getFirst().getCount()));
                    }
                }
            }
        }
        if (profile == UniversalMachineProfile.ASSEMBLY && ModCompatibility.arsNouveauMachineContentEnabled()) {
            UniversalArsAdapter.reservePedestalsAndIdentifier(level, result, stock, debit, media);
        }
        if (profile == UniversalMachineProfile.ASSEMBLY && ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            UniversalForbiddenForgeAdapter.reserveEnhancers(level, result.id(), stock, media);
        }
        return media;
    }
}
