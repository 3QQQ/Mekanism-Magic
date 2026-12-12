package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.recipe.RecipeCompletion;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Role;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Native recipe projections from the current world's synchronized recipe manager. */
public final class UniversalRecipeCatalog {
    private static final int MAX_INGREDIENT_VARIANTS = 64;

    private UniversalRecipeCatalog() {
    }

    public static List<UniversalRecipeDisplay> read(Level level) {
        if (level == null) return List.of();
        List<UniversalRecipeDisplay> recipes = new ArrayList<>();
        for (var entry : EarlyMagicSource.SOURCES) {
            if (entry.enabled().getAsBoolean()) entry.source().get().display(level, recipes);
        }
        var existing = recipes.stream().map(UniversalRecipeDisplay::id).collect(Collectors.toSet());
        boolean forbidden = com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled();
        for (var holder : UniversalProcessRecipe.all(level)) {
            if (!forbidden || !existing.contains(holder.id()) || !UniversalClibanoProcesses.nativeRecipe(level, holder.id())) {
                recipes.add(holder.value().display(holder.id()));
            }
        }
        return recipes.stream()
                .filter(recipe -> recipe.slots().stream().allMatch(slot -> !slot.variants().isEmpty()))
                .toList();
    }

    /** Declared dynamic recipes still have a fixed intake contract for a pipe-fed production line. */
    public static boolean canLock(Level level, UniversalRecipeDisplay recipe) {
        return !recipe.dynamic() || UniversalRepair.find(level, recipe.profile(), recipe.id()).isPresent()
                || UniversalProcessRecipe.find(level, recipe.id())
                .filter(declaration -> declaration.profile() == recipe.profile() && declaration.paidResolver() != null)
                .isPresent() || com.example.mekanismmagic.integration.ModCompatibility.arsNouveauMachineContentEnabled()
                && UniversalArsAdapter.canLockDynamic(level, recipe);
    }

    /** Exact products for native matchers whose behavior is limited to physical item inputs and outputs. */
    public static List<MachineRecipeResult> exactDynamicOrders(ServerLevel level,
            UniversalOrderHost host, List<ItemStack> inputs, ResourceLocation id) {
        var profile = host.orderProfile();
        int slots = profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize();
        var split = UniversalOrderState.splitItems(inputs, slots);
        if (split == null || split.isEmpty()) return List.of();
        var stock = UniversalOrderState.trialStock(split);
        var matches = new ArrayList<MachineRecipeResult>();
        if (supportsForgeOrders(host)) UniversalForbiddenForgeAdapter.appendOrderChoices(level, host, stock, matches);
        if (host instanceof NativeMagicMachineBlockEntity machine) UniversalOrderState.copyMedia(machine, stock);
        var request = new EarlyMagicSource.Request(level, stock, profile, 0, 0, false, id);
        if (profile == UniversalMachineProfile.ASSEMBLY && com.example.mekanismmagic.integration.ModCompatibility.arsNouveauMachineContentEnabled())
            UniversalArsAdapter.appendExactImbuement(request, matches);
        exactSpiritOrder(level, host, inputs).ifPresent(matches::add);
        EarlyMagicSource.appendExactDynamic(request, matches);
        int amount = inputs.stream().mapToInt(ItemStack::getCount).sum();
        return UniversalRecipeSelection.distinct(matches).stream()
                .filter(recipe -> (id == null || id.equals(recipe.id())) && completeItemOrder(recipe, amount))
                .toList();
    }

    private static boolean completeItemOrder(MachineRecipeResult recipe, int units) {
        return !recipe.output().isEmpty() && recipe.output().getCount() <= recipe.output().getMaxStackSize()
                && recipe.activationSlot() < 0 && recipe.specialInputSlot() < 0
                && recipe.completion() == RecipeCompletion.NONE
                && recipe.inputs().stream().mapToInt(InputUse::count).sum() == units;
    }

    /** Resolve a single inventory-only formula from the selected components. No installed media are assumed. */
    public static Optional<MachineRecipeResult> exactDynamicPreview(Level level, UniversalMachineProfile profile,
            ResourceLocation id, List<ItemStack> inputs) {
        if (level == null || inputs.isEmpty() || profile == UniversalMachineProfile.MATRIX
                || id == null || UniversalProcessRecipe.find(level, id).isPresent()) return Optional.empty();
        var exact = inventoryOnlyOrders(level, profile, id, inputs);
        return exact.size() == 1 ? Optional.of(exact.getFirst()) : Optional.empty();
    }

    private static List<MachineRecipeResult> inventoryOnlyOrders(Level level, UniversalMachineProfile profile,
            ResourceLocation id, List<ItemStack> inputs) {
        int slots = profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize();
        var split = UniversalOrderState.splitItems(inputs, slots);
        if (split == null || split.isEmpty()) return List.of();
        var stock = UniversalOrderState.trialStock(split);
        var matches = new ArrayList<MachineRecipeResult>();
        EarlyMagicSource.appendExactDynamic(new EarlyMagicSource.Request(level, stock, profile, 0, 0, false, id), matches);
        int units = split.stream().mapToInt(ItemStack::getCount).sum();
        return matches.stream()
                .filter(recipe -> id == null || recipe.id().equals(id))
                .filter(recipe -> completeItemOrder(recipe, units) && UniversalProcessRecipe.find(level, recipe.id()).isEmpty())
                .filter(recipe -> EarlyMagicSource.returnedItem(level, profile, stock, recipe, true).isEmpty())
                .toList();
    }

    /** The core has no installed media. Only match inventory-only resolvers opted into exact AE orders. */
    public static boolean matchesDynamicSimulation(ServerLevel level, List<ItemStack> inputs, ItemStack expected) {
        if (inputs.isEmpty() || expected.isEmpty()) return false;
        for (var profile : List.of(UniversalMachineProfile.CONVERSION, UniversalMachineProfile.ASSEMBLY, UniversalMachineProfile.RITUAL)) {
            if (inventoryOnlyOrders(level, profile, null, inputs).stream()
                    .anyMatch(recipe -> ItemStack.matches(recipe.output(), expected))) return true;
        }
        return false;
    }

    public static java.util.Optional<MachineRecipeResult> exactSpiritOrder(net.minecraft.server.level.ServerLevel level,
            UniversalOrderHost host, List<ItemStack> inputs) {
        if (host.orderProfile() != UniversalMachineProfile.CONVERSION || inputs.size() != 1
                || !com.example.mekanismmagic.integration.ModCompatibility.occultismLoaded()
                || !(host instanceof NativeMagicMachineBlockEntity machine)) return java.util.Optional.empty();
        var worker = machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT);
        return worker == null ? java.util.Optional.empty()
                : UniversalOccultismAdapter.exactSpiritProcess(level, inputs.getFirst(), worker.getStack());
    }

    private static boolean supportsForgeOrders(UniversalOrderHost host) {
        return host.orderProfile() == UniversalMachineProfile.ASSEMBLY
                && com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled();
    }

    public static boolean matchesContextOrderShape(net.minecraft.server.level.ServerLevel server, UniversalOrderHost host,
            List<ItemStack> inputs, ItemStack product) {
        var profile = host.orderProfile();
        return supportsForgeOrders(host) && UniversalForbiddenForgeAdapter.hasItemRitualShape(server, inputs, product)
                || profile == UniversalMachineProfile.ASSEMBLY && com.example.mekanismmagic.integration.ModCompatibility.arsNouveauMachineContentEnabled()
                    && (UniversalArsAdapter.isIdentifier(product) || UniversalArsAdapter.isImbuementOrder(server, inputs, product))
                || profile == UniversalMachineProfile.CONVERSION && com.example.mekanismmagic.integration.ModCompatibility.occultismLoaded()
                    && OccultismRecipeBridge.hasSpiritOrderShape(server, inputs, product);
    }

    public static boolean matchesDynamicInputs(Level level, UniversalMachineProfile profile, List<ItemStack> inputs) {
        if (level == null || level.isClientSide() || profile == null || profile == UniversalMachineProfile.MATRIX) return false;
        int slots = profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize();
        var stock = new ItemStackHandler(NativeMagicMachineBlockEntity.MACHINE_INVENTORY_SIZE);
        int index = 0;
        for (var input : inputs) {
            for (int remaining = input.getCount(); remaining > 0; remaining -= input.getMaxStackSize()) {
                if (index >= slots) return false;
                stock.setStackInSlot(index++, input.copyWithCount(Math.min(remaining, input.getMaxStackSize())));
            }
        }
        var matches = new ArrayList<MachineRecipeResult>();
        EarlyMagicSource.appendDynamic(new EarlyMagicSource.Request(level, stock, profile, 0, 0, false), matches);
        if (!matches.isEmpty()) return true;
        int count = inputs.stream().mapToInt(ItemStack::getCount).sum();
        return UniversalProcessRecipe.all(level).stream().map(holder -> holder.value())
                .filter(recipe -> recipe.profile() == profile && (recipe.paidResolver() != null || recipe.canReuseWorkingFluid()))
                .anyMatch(recipe -> recipe.matchItems(stock).filter(uses -> (recipe.paidResolver() == null || recipe.paidResolver().accepts(stock, uses))
                        && uses.stream().mapToInt(InputUse::count).sum() == count).isPresent());
    }

    static void addInventoryRitualExamples(Level level, List<UniversalRecipeDisplay> recipes) {
        Set<ResourceLocation> existing = recipes.stream().map(UniversalRecipeDisplay::id).collect(Collectors.toSet());
        for (var entry : OccultismRecipeBridge.ritualJeiRecipes(level)) {
            if (existing.contains(entry.recipeId()) || entry.ingredients().size() > NativeMagicMachineBlockEntity.INPUT_SLOTS) continue;
            var inventory = new ItemStackHandler(NativeMagicMachineBlockEntity.MACHINE_INVENTORY_SIZE);
            var slots = new ArrayList<Slot>();
            for (Ingredient ingredient : entry.ingredients()) {
                List<ItemStack> examples = examples(ingredient);
                if (examples.isEmpty()) break;
                int index = slots.size();
                ItemStack material = examples.getFirst();
                inventory.setStackInSlot(index, material);
                slots.add(new Slot(index, Role.CONSUMED, List.of(material)));
            }
            if (slots.size() != entry.ingredients().size()) continue;
            addExampleSlot(inventory, slots, NativeMagicMachineBlockEntity.RITUAL_SLOT, Role.SELECTOR, entry.selector());
            if (entry.activation() != null && !entry.activation().isEmpty()) {
                List<ItemStack> examples = examples(entry.activation());
                if (examples.isEmpty()) continue;
                ItemStack activation = examples.getFirst();
                if (activation.isDamageableItem()) activation.setDamageValue(1);
                addExampleSlot(inventory, slots, NativeMagicMachineBlockEntity.ACTIVATION_SLOT, Role.ACTIVATION, activation);
            }
            if (!entry.sacrifices().isEmpty()) {
                addExampleSlot(inventory, slots, NativeMagicMachineBlockEntity.SACRIFICE_SLOT, Role.CONSUMED,
                        entry.sacrifices().getFirst().copyWithCount(1));
            }
            var resolved = UniversalOccultismAdapter.findRitual(level, inventory);
            if (resolved.isEmpty() && entry.activation() != null && !entry.activation().isEmpty()) {
                var dictionary = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        ResourceLocation.parse("occultism:dictionary_of_spirits")));
                if (dictionary.isEmpty()) continue;
                addExampleSlot(inventory, slots, UniversalMagicMachineBlockEntity.CONTEXT_SLOT, Role.RETAINED, dictionary);
                resolved = UniversalOccultismAdapter.findRitual(level, inventory);
            }
            resolved.filter(result -> result.id().equals(entry.recipeId()) && !result.output().isEmpty())
                    .ifPresent(result -> recipes.add(new UniversalRecipeDisplay(result.id(), UniversalMachineProfile.RITUAL,
                            slots, result.output(), result.duration(), Map.of(), Map.of(), false)));
        }
    }

    private static void addExampleSlot(ItemStackHandler inventory, List<Slot> slots, int index, Role role, ItemStack stack) {
        inventory.setStackInSlot(index, stack);
        slots.add(new Slot(index, role, List.of(stack)));
    }

    static List<ItemStack> examples(Ingredient ingredient) {
        return Arrays.stream(ingredient.getItems())
                .filter(stack -> !stack.isEmpty() && ingredient.test(stack))
                .limit(MAX_INGREDIENT_VARIANTS)
                .map(stack -> stack.copyWithCount(1))
                .toList();
    }

    static List<ItemStack> limitExamples(List<ItemStack> variants) {
        return variants.stream()
                .filter(stack -> !stack.isEmpty())
                .limit(MAX_INGREDIENT_VARIANTS)
                .map(stack -> stack.copyWithCount(1))
                .toList();
    }

    static void addRituals(Level level, List<UniversalRecipeDisplay> recipes) {
        for (var recipe : OccultismRecipeBridge.staticItemRitualRecipes(level)) {
            List<Slot> slots = new ArrayList<>();
            Map<Ingredient, Integer> counts = new LinkedHashMap<>();
            recipe.ingredients().forEach(ingredient -> counts.merge(ingredient, 1, Integer::sum));
            for (var material : counts.entrySet()) {
                List<ItemStack> variants = examples(material.getKey());
                int limit = material.getKey().isSimple()
                        ? variants.stream().mapToInt(ItemStack::getMaxStackSize).min().orElse(1) : 1;
                int remaining = material.getValue();
                while (remaining > 0 && slots.size() <= NativeMagicMachineBlockEntity.INPUT_SLOTS) {
                    int count = Math.min(remaining, limit);
                    slots.add(new Slot(slots.size(), Role.CONSUMED,
                            variants.stream().map(stack -> stack.copyWithCount(count)).toList()));
                    remaining -= count;
                }
            }
            if (slots.size() > NativeMagicMachineBlockEntity.INPUT_SLOTS) continue;
            slots.add(new Slot(NativeMagicMachineBlockEntity.RITUAL_SLOT, Role.SELECTOR, List.of(recipe.selector())));
            if (!recipe.activation().isEmpty()) {
                slots.add(new Slot(NativeMagicMachineBlockEntity.ACTIVATION_SLOT,
                        Role.ACTIVATION, examples(recipe.activation())));
            }
            recipes.add(new UniversalRecipeDisplay(recipe.id(), UniversalMachineProfile.RITUAL,
                    slots, recipe.output(), recipe.duration(), Map.of(), Map.of()));
        }
    }
}
