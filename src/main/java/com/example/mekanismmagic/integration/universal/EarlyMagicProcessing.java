package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;

import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.OUTPUT_SLOT;

/**
 * The early machines select a payable operation from physical stock. Setup items qualify their own recipe family.
 */
final class EarlyMagicProcessing {
    record Match(List<MachineRecipeResult> alternatives, boolean hiddenTrade, boolean qualifiedSpirit) {
        Match {
            alternatives = List.copyOf(alternatives);
        }
    }

    static Match find(Level level, ItemStackHandler stock, UniversalMachineProfile profile, long seed, int tier,
                      boolean environment, UniversalRecipeSelection selection, String activeKey, boolean legacyIdentifier,
                      long commonMagic, UniversalFluidInventory fluids) {
        if (level == null || level.isClientSide() || profile == UniversalMachineProfile.MATRIX)
            return new Match(List.of(), false, false);
        var request = new EarlyMagicSource.Request(level, stock, profile, seed, tier, environment, selection.explicitChoice());
        var matches = conversionWithExtraStock(request);
        var eligible = new ArrayList<>(matches.qualified().isEmpty() ? matches.recipes() : matches.qualified());
        var chosen = selection.explicitChoice();
        boolean qualifiedSpirit = profile == UniversalMachineProfile.CONVERSION
                && com.example.mekanismmagic.integration.ModCompatibility.occultismLoaded()
                && UniversalOccultismAdapter.hasSpirit(stock) && !matches.qualified().isEmpty()
                && (chosen == null || matches.qualified().stream().anyMatch(result -> result.id().equals(chosen)));
        if (!qualifiedSpirit && !UniversalIntake.hasExactRequest(stock, profile)) {
            EarlyMagicSource.appendDynamic(request, eligible);
            for (var holder : UniversalProcessRecipe.all(level)) {
                var recipe = holder.value();
                if (recipe.paidResolver() != null && recipe.paidResolver().requiresSelection()
                        && !holder.id().equals(selection.explicitChoice())) continue;
                if (recipe.profile() != profile || recipe.requiresEnvironment() && !environment || !recipe.media().isEmpty()
                        && recipe.reserveMedia(stock, ignored -> 0).isEmpty()) continue;
                recipe.prepare(holder.id(), stock, fluids).ifPresent(eligible::add);
            }
        }
        if (com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            UniversalClibanoProcesses.preferInstalledFire(eligible, selection.explicitChoice());
        }
        if (selection.hasExactOrder()) {
            if (matches.hiddenTrade()) eligible.clear();
            else eligible.removeIf(recipe -> !selection.matchesExactOrder(recipe, level.registryAccess()));
        }
        return new Match(nextMaterialGroup(eligible, stock.getStackInSlot(OUTPUT_SLOT), selection, activeKey, legacyIdentifier, commonMagic),
                matches.hiddenTrade(), qualifiedSpirit);
    }

    private static EarlyMagicSource.Candidates conversionWithExtraStock(EarlyMagicSource.Request request) {
        if (request.profile() != UniversalMachineProfile.CONVERSION || UniversalIntake.hasExactRequest(request.stock(), request.profile())
                || java.util.stream.IntStream.range(2, 9).allMatch(i -> request.stock().getStackInSlot(i).isEmpty())) {
            return EarlyMagicSource.matchSources(request);
        }
        var results = new ArrayList<MachineRecipeResult>();
        var qualified = new ArrayList<MachineRecipeResult>();
        boolean hiddenTrade = false;
        var stock = request.stock();
        for (int material = 0; material < 9; material++) {
            if (stock.getStackInSlot(material).isEmpty()) continue;
            for (int other = material; other < 9; other++) {
                if (other != material && stock.getStackInSlot(other).isEmpty()) continue;
                var view = new ItemStackHandler(stock.getSlots());
                view.setStackInSlot(0, stock.getStackInSlot(material));
                if (other != material) view.setStackInSlot(1, stock.getStackInSlot(other));
                view.setStackInSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT,
                        stock.getStackInSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT));
                var candidate = EarlyMagicSource.matchSources(new EarlyMagicSource.Request(request.level(), view, request.profile(),
                        request.seed(), request.tier(), request.environment(), request.choice()));
                for (var recipe : candidate.recipes()) {
                    if (other == material || recipe.inputs().stream().anyMatch(use -> use.slot() == 1)
                            && recipe.inputs().stream().anyMatch(use -> use.slot() == 0)) {
                        results.add(remapConversion(recipe, material, other));
                    }
                }
                for (var recipe : candidate.qualified()) qualified.add(remapConversion(recipe, material, other));
                hiddenTrade |= candidate.hiddenTrade();
            }
        }
        return new EarlyMagicSource.Candidates(results, qualified, hiddenTrade);
    }

    private static MachineRecipeResult remapConversion(MachineRecipeResult recipe, int first, int second) {
        var uses = recipe.inputs().stream().map(use -> new com.example.mekanismmagic.integration.common.recipe.InputUse(
                use.slot() == 0 ? first : use.slot() == 1 ? second : use.slot(), use.count())).toList();
        return new MachineRecipeResult(recipe.id(), recipe.output(), recipe.duration(), uses, recipe.activationSlot(),
                recipe.specialInputSlot(), recipe.completion(), recipe.specialInputHandler(), recipe.resourceCosts());
    }

    private static List<MachineRecipeResult> nextMaterialGroup(List<MachineRecipeResult> operations, ItemStack output,
            UniversalRecipeSelection selection, String activeKey, boolean legacyIdentifier, long commonMagic) {
        ResourceLocation explicit = selection.explicitChoice();
        if (explicit != null) {
            var selected = operations.stream().filter(recipe -> explicit.equals(recipe.id())).toList();
            if (!selected.isEmpty()) return UniversalRecipeSelection.distinct(selected);
        }
        var groups = new LinkedHashMap<Integer, List<MachineRecipeResult>>();
        for (var recipe : operations) {
            int mask = 0;
            for (var use : recipe.inputs()) mask |= 1 << use.slot();
            if (recipe.activationSlot() >= 0) mask |= 1 << recipe.activationSlot();
            if (recipe.specialInputSlot() >= 0) mask |= 1 << recipe.specialInputSlot();
            var joined = new ArrayList<MachineRecipeResult>();
            var matching = groups.entrySet().iterator();
            while (matching.hasNext()) {
                var group = matching.next();
                if (mask == group.getKey() || (mask & group.getKey()) != 0) {
                    mask |= group.getKey();
                    joined.addAll(group.getValue());
                    matching.remove();
                }
            }
            joined.add(recipe);
            groups.put(mask, joined);
        }
        List<MachineRecipeResult> waiting = List.of(), ready = List.of();
        var masks = groups.keySet().stream().sorted(Comparator.comparingInt(Integer::numberOfTrailingZeros)).toList();
        for (int mask : masks) {
            var candidates = UniversalRecipeSelection.distinct(groups.get(mask));
            if (legacyIdentifier) selection.inheritIdentifierMode(candidates);
            if (waiting.isEmpty()) waiting = candidates;
            if (candidates.size() != 1 || explicit != null) continue;
            var picked = candidates.getFirst();
            var result = picked.output();
            if (!output.isEmpty() && !result.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result)
                    || output.getCount() >= output.getMaxStackSize())) continue;
            if (activeKey.startsWith(picked.id() + "|")) return candidates;
            if (UniversalMagicResources.commonCost(picked.resourceCosts(), 1) > commonMagic) continue;
            if (ready.isEmpty()) ready = candidates;
        }
        return ready.isEmpty() ? waiting : ready;
    }

    /**
     * Both single machines and factory lines settle this same quantity from real slots.
     */
    static int[] ingredientCosts(MachineRecipeResult recipe, int inputSlots, int length) {
        int[] costs = new int[length];
        for (var use : recipe.inputs()) {
            if (use.slot() >= inputSlots || use.count() > Integer.MAX_VALUE - costs[use.slot()]) return null;
            costs[use.slot()] += use.count();
        }
        return costs;
    }

    static String key(MachineRecipeResult recipe, HolderLookup.Provider registries) {
        return recipe.id() + "|" + recipe.duration() + "|" + recipe.inputs() + "|" + recipe.activationSlot()
                + "|" + recipe.specialInputSlot() + "|" + new TreeMap<>(recipe.resourceCosts()) + "|" + recipe.output().getCount()
                + "|" + (recipe.output().isEmpty() ? "" : recipe.output().copyWithCount(1).save(registries));
    }

    private EarlyMagicProcessing() {
    }
}
