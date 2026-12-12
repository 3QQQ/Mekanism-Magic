package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.List;

import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.*;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;

final class UniversalOccultismAdapter {
    private UniversalOccultismAdapter() { }

    static final EarlyMagicSource WORKSTATION = new EarlyMagicSource() {
        @Override public int retainedSlot(Level level, UniversalMachineProfile profile, ItemStack item, boolean contextFree, boolean auxiliaryFree) {
            if (profile == UniversalMachineProfile.RITUAL && OccultismRecipeBridge.isRitualSelector(item)) return RITUAL_SLOT;
            if (contextFree && (profile == UniversalMachineProfile.RITUAL && OccultismRecipeBridge.isDictionaryOfSpirits(item)
                    || profile == UniversalMachineProfile.CONVERSION && OccultismRecipeBridge.isSpiritSource(item))) return CONTEXT_SLOT;
            return -1;
        }
        public List<CollectorProgram> collectors() {
            return List.of(CollectorProgram.MINING, UniversalOccultismHarvest.FARMER, UniversalOccultismHarvest.LUMBERJACK);
        }
        public Candidates match(Request r) {
            var stock = r.stock();
            if (r.profile() == UniversalMachineProfile.CONVERSION) {
                if (hasSpirit(stock)) {
                    var work = new java.util.ArrayList<MachineRecipeResult>();
                    boolean hiddenTrade = false;
                    for (int i = 0; i < 2; i++) {
                        var view = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
                        view.setStackInSlot(0, stock.getStackInSlot(i));
                        view.setStackInSlot(CONTEXT_SLOT, stock.getStackInSlot(CONTEXT_SLOT));
                        var match = OccultismRecipeBridge.findSpiritMachineRecipe(r.level(), view,
                                view.getStackInSlot(CONTEXT_SLOT), r.seed());
                        if (match.isEmpty()) continue;
                        var recipe = match.get().recipe();
                        int index = i;
                        var costs = recipe.inputs().stream().map(use -> new com.example.mekanismmagic.integration.common.recipe.InputUse(index, use.count())).toList();
                        var mapped = new MachineRecipeResult(recipe.id(), recipe.output(), recipe.duration(), costs, recipe.activationSlot(),
                                recipe.specialInputSlot(), recipe.completion(), recipe.specialInputHandler(), recipe.resourceCosts());
                        work.add(mapped);
                        hiddenTrade |= match.get().randomTrade();
                    }
                    if (!work.isEmpty()) return Candidates.qualified(work, hiddenTrade);
                }
                return Candidates.ordinary(List.of());
            }
            boolean selector = !stock.getStackInSlot(RITUAL_SLOT).isEmpty();
            var rituals = selector || r.environment() ? ritualChoices(r.level(), stock, selector) : List.<MachineRecipeResult>of();
            if (selector) return Candidates.qualified(rituals, false);
            var choices = new java.util.ArrayList<>(rituals);
            if (hasChalk(stock)) findMiniRitual(r.level(), stock)
                    .filter(result -> result.id().equals(r.choice()) || !UniversalOccultismPentacles.hasMediaProcess(r.level(), stock, result.output()))
                    .ifPresent(choices::add);
            return Candidates.ordinary(choices);
        }
        @Override public void processes(Level level, List<net.minecraft.world.item.crafting.RecipeHolder<UniversalProcessRecipe>> out) {
            UniversalOccultismPentacles.append(level, out);
        }
        public void display(Level level, List<UniversalRecipeDisplay> out) {
            UniversalRecipeCatalog.addRituals(level, out);
            UniversalRecipeCatalog.addInventoryRitualExamples(level, out);
        }
    };

    /** Routes each offered stack to the role used by the machine's inventory ritual matcher. */
    static Boolean admitExactOrder(UniversalMagicMachineBlockEntity tile, ServerLevel server, Direction face,
            List<ItemStack> items, List<PatternStack> outputs) {
        if (outputs.size() != 1 || items.isEmpty()) return null;
        var expected = outputs.getFirst();
        var context = tile.getLogicalSlot(CONTEXT_SLOT).getStack();
        boolean dictionary = OccultismRecipeBridge.isDictionaryOfSpirits(context);
        if (!context.isEmpty() && !dictionary) return null;
        var slots = items.stream().map(stack -> new OccultismRecipeBridge.RitualAutomationInput(stack, stack.getCount())).toList();
        var recipePlans = OccultismRecipeBridge.exactInventoryOrderPlans(server, tile.getLogicalSlot(RITUAL_SLOT).getStack(),
                tile.ignoresMagicEnvironment(), slots, dictionary);
        if (recipePlans.isEmpty()) return null;
        var plans = recipePlans.stream()
                .filter(plan -> {
                    var result = plan.output();
                    return expected.amount() == result.getCount() && ItemStack.isSameItemSameComponents(expected.stack(), result);
                }).toList();
        if (plans.isEmpty()) return false;
        var current = plans.stream().filter(plan -> tile.orderSelection().accepts(plan.recipeId(), UniversalProcessRecipe.DEFAULT_BRANCH)).toList();
        if (current.size() != 1) {
            tile.rejectOrder(current.isEmpty() && plans.size() == 1 ? plans.getFirst().recipeId() : null,
                    expected.stack().getHoverName().getString());
            return false;
        }
        // Reject a second order before routing any roles, including a preloaded activation item.
        if (tile.hasPaidTask() || tile.hasAnyRecipeInput()) return false;
        var order = current.getFirst();
        var exposed = tile.getInventorySlots(face);
        var staged = new LinkedHashMap<IInventorySlot, ItemStack>();
        int material = 0;
        for (var part : order.allocations()) {
            var stack = slots.get(part.inputIndex()).stack();
            int remaining = part.amount();
            switch (part.role()) {
                case ACTIVATION -> {
                    if (remaining != 1 || !stage(staged, exposed, tile.getLogicalSlot(ACTIVATION_SLOT), stack)) return false;
                }
                case MATERIAL -> {
                    while (remaining > 0) {
                        if (material >= tile.getProfile().inputCount()) return false;
                        var destination = tile.getLogicalSlot(material++);
                        int amount = Math.min(remaining, stack.getMaxStackSize());
                        if (!stage(staged, exposed, destination, stack.copyWithCount(amount))) return false;
                        remaining -= amount;
                    }
                }
                case SACRIFICE -> {
                    if (remaining != 1 || !stage(staged, exposed, tile.getLogicalSlot(SACRIFICE_SLOT), stack)) return false;
                }
            }
        }
        // Recheck the staged slot order before committing it. Overlapping ingredient
        // predicates can otherwise select different primary components when the ritual runs.
        var trial = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
        trial.setStackInSlot(CONTEXT_SLOT, context.copy());
        var selector = tile.getLogicalSlot(RITUAL_SLOT).getStack();
        trial.setStackInSlot(RITUAL_SLOT, selector.copy());
        for (int slot = 0; slot < material; slot++) copyStaged(tile, staged, trial, slot);
        copyStaged(tile, staged, trial, ACTIVATION_SLOT);
        copyStaged(tile, staged, trial, SACRIFICE_SLOT);
        if (ritualChoices(server, trial, !selector.isEmpty()).stream()
                .noneMatch(match -> match.id().equals(order.recipeId()) && ItemStack.matches(match.output(), order.output()))) return false;
        staged.forEach(IInventorySlot::setStack);
        tile.orderSelection().expect(order.recipeId());
        return true;
    }

    private static void copyStaged(UniversalMagicMachineBlockEntity tile, LinkedHashMap<IInventorySlot, ItemStack> staged,
            ItemStackHandler trial, int slot) {
        trial.setStackInSlot(slot, staged.getOrDefault(tile.getLogicalSlot(slot), ItemStack.EMPTY).copy());
    }

    private static boolean stage(LinkedHashMap<IInventorySlot, ItemStack> staged, List<IInventorySlot> exposed,
            IInventorySlot slot, ItemStack stack) {
        if (slot == null || !exposed.contains(slot) || !slot.isEmpty() || !slot.isItemValid(stack)
                || slot.getLimit(stack) < stack.getCount()) return false;
        return staged.putIfAbsent(slot, stack) == null;
    }

    static Optional<MachineRecipeResult> exactSpiritProcess(Level level, ItemStack material, ItemStack worker) {
        if (!OccultismRecipeBridge.isSpiritSource(worker) || material.getCount() > material.getMaxStackSize()) return Optional.empty();
        var stock = new ItemStackHandler(1);
        stock.setStackInSlot(0, material.copy());
        return OccultismRecipeBridge.findSpiritMachineRecipe(level, stock, worker, 0)
                .filter(result -> !result.randomTrade()).map(OccultismRecipeBridge.SpiritMachineRecipe::recipe)
                .filter(recipe -> recipe.inputs().size() == 1 && recipe.inputs().getFirst().count() == material.getCount());
    }

    static boolean hasSpirit(ItemStackHandler inventory) {
        return OccultismRecipeBridge.isSpiritSource(inventory.getStackInSlot(CONTEXT_SLOT));
    }

    static Optional<MachineRecipeResult> findSpirit(Level level, ItemStackHandler inventory, long seed) {
        ItemStack spirit = inventory.getStackInSlot(CONTEXT_SLOT);
        if (!inventory.getStackInSlot(SACRIFICE_SLOT).isEmpty()) return Optional.empty();
        return OccultismRecipeBridge.findSpiritMachineRecipe(level, inventory, spirit, seed)
                .map(OccultismRecipeBridge.SpiritMachineRecipe::recipe);
    }

    static List<MachineRecipeResult> ritualChoices(Level level, ItemStackHandler inventory, boolean selector) {
        ItemStack context = inventory.getStackInSlot(CONTEXT_SLOT);
        boolean dictionary = OccultismRecipeBridge.isDictionaryOfSpirits(context);
        if (!context.isEmpty() && !dictionary) return List.of();
        return OccultismRecipeBridge.universalRitualChoices(level, inventory, selector, dictionary, false);
    }

    static Optional<MachineRecipeResult> findRitual(Level level, ItemStackHandler inventory) {
        return OccultismRecipeBridge.findInventoryRitual(level, inventory, inventory.getStackInSlot(RITUAL_SLOT),
                inventory.getStackInSlot(ACTIVATION_SLOT), inventory.getStackInSlot(SACRIFICE_SLOT),
                OccultismRecipeBridge.isDictionaryOfSpirits(inventory.getStackInSlot(CONTEXT_SLOT)));
    }

    static List<MachineRecipeResult> findRitualsWithoutPentacle(Level level, ItemStackHandler inventory) {
        ItemStack context = inventory.getStackInSlot(CONTEXT_SLOT);
        boolean dictionary = OccultismRecipeBridge.isDictionaryOfSpirits(context);
        if (!context.isEmpty() && !dictionary) return List.of();
        return OccultismRecipeBridge.findInventoryRitualsWithoutPentacle(level, inventory,
                inventory.getStackInSlot(ACTIVATION_SLOT), inventory.getStackInSlot(SACRIFICE_SLOT), dictionary);
    }

    static boolean hasChalk(ItemStackHandler inventory) {
        if (OccultismRecipeBridge.isAnyChalk(inventory.getStackInSlot(CONTEXT_SLOT))) return true;
        for (int slot = 0; slot < INPUT_SLOTS; slot++) {
            if (OccultismRecipeBridge.isAnyChalk(inventory.getStackInSlot(slot))) return true;
        }
        return false;
    }

    static Optional<MachineRecipeResult> findMiniRitual(Level level, ItemStackHandler inventory) {
        ItemStackHandler nativeLayout = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
        int nextChalk = CHALK_SLOT_START;
        for (int slot = 0; slot < INPUT_SLOTS; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (OccultismRecipeBridge.isAnyChalk(stack)) {
                nativeLayout.setStackInSlot(nextChalk++, stack);
            } else if (!stack.isEmpty()) {
                nativeLayout.setStackInSlot(slot, stack);
            }
        }
        ItemStack context = inventory.getStackInSlot(CONTEXT_SLOT);
        if (nextChalk < CHALK_SLOT_START + CHALK_SLOT_COUNT && OccultismRecipeBridge.isAnyChalk(context)) {
            nativeLayout.setStackInSlot(nextChalk, context);
        }
        return OccultismRecipeBridge.findMiniRitualRecipe(level, nativeLayout);
    }

}
