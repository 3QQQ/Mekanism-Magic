package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.naturesaura.AnimalSpawnerRecipeBridge;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeBridge;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeBridge.AltarRecipeView;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeScanner;
import com.example.mekanismmagic.integration.naturesaura.OfferingRecipeBridge;
import com.example.mekanismmagic.integration.naturesaura.TreeRitualRecipeBridge;
import de.ellpeck.naturesaura.api.NaturesAuraAPI;
import de.ellpeck.naturesaura.api.aura.container.IAuraContainer;
import de.ellpeck.naturesaura.api.aura.type.IAuraType;
import de.ellpeck.naturesaura.blocks.ModBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Native altar matching and typed Aura capability for the universal machines. */
final class UniversalNatureAdapter {
    private static final int TRANSFER_RATE = 5_000;

    private UniversalNatureAdapter() {
    }

    static List<ResourceLocation> auraTypes() {
        return NaturesAuraAPI.AURA_TYPES.keySet().stream().sorted().toList();
    }

    static boolean hasAuraType(ResourceLocation id) {
        return NaturesAuraAPI.AURA_TYPES.containsKey(id);
    }

    static ResourceLocation auraType(Level level) {
        IAuraType type = level == null ? null : IAuraType.forLevel(level);
        return type == null ? null : type.getName();
    }

    static final EarlyMagicSource WORKSTATION = new EarlyMagicSource() {
        @Override public ItemStack byproduct(Level level, ItemStackHandler stock, MachineRecipeResult recipe, boolean simulate) {
            return simulate ? UniversalNatureOfferingProcesses.previewBonus(level, stock, recipe) : ItemStack.EMPTY;
        }
        public List<ExchangeType> exchanges() {
            return auraTypes().stream().filter(UniversalMagicResources::isAura)
                    .map(id -> new ExchangeType(id, UniversalMagicResources.AURA_PER_MAGIC, UniversalMagicResources.AURA_CAPACITY,
                            "mekanism_magic.storage.aura." + id.getPath())).toList();
        }
        public Candidates match(Request r) {
            if (r.profile() == UniversalMachineProfile.RITUAL) return Candidates.ordinary(List.of());
            var altar = conversions(r.level(), r.stock(), true).stream()
                    .filter(Conversion::requiresCatalyst).map(Conversion::recipe)
                    .filter(recipe -> r.choice() == null || recipe.id().equals(r.choice())).toList();
            return new Candidates(List.of(), altar, false);
        }
        public boolean hasReceipt(Request r) { return hasPatternRequest(r.stock(), r.profile().inputCount()); }
        public Optional<MachineRecipeResult> exact(Request r) {
            return r.profile() == UniversalMachineProfile.CONVERSION ? findConversion(r.level(), r.stock(), true).map(Conversion::recipe) : Optional.empty();
        }
        @Override public void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
            addAltarProcesses(level, out);
            addRitualProcesses(level, out);
            UniversalNatureOfferingProcesses.append(level, out);
        }
    };

    private static void addAltarProcesses(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var altar : NatureAuraRecipeScanner.scan(level.getRecipeManager())) {
            int points = Math.ceilDiv(altar.auraCost(), UniversalMagicResources.AURA_PER_MAGIC);
            if (points > UniversalMagicResources.MAGIC_CAPACITY || altar.duration() > NativeProcessProjection.MAX_DURATION) continue;
            var media = altar.requiresCatalyst() ? List.of(new UniversalProcessRecipe.Need(altar.catalyst(), 1))
                    : List.<UniversalProcessRecipe.Need>of();
            var recipe = new UniversalProcessRecipe(UniversalMachineProfile.CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    List.of(new UniversalProcessRecipe.Need(altar.input(), 1)), media, List.of(), altar.output(),
                    FluidStack.EMPTY, altar.duration(), points);
            out.add(new RecipeHolder<>(altar.id(), recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean supportsFixedPattern() { return true; }
                @Override public boolean hasFixedPrimaryResult() { return true; }
                @Override public boolean matrixCompatible() { return true; }

                @Override public boolean accepts(ItemStackHandler stock, List<InputUse> used) {
                    return used.stream().map(use -> stock.getStackInSlot(use.slot()))
                            .noneMatch(stack -> NatureAuraRecipeBridge.hasPatternRecipeMarker(stack) || NatureAuraRecipeBridge.isPatternContext(stack));
                }

                @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                        java.util.function.Supplier<Optional<Map<Integer, Integer>>> reserve) {
                    return reserve.get().filter(held -> validMedia(stock, held)).isPresent();
                }

                @Override public Optional<Map<Integer, Integer>> reserveLegacyMedia(ItemStackHandler stock, int[] debit,
                        java.util.function.IntUnaryOperator occupied) {
                    return reserveLegacyAltarCatalyst(altar, stock, debit, occupied);
                }

                private boolean validMedia(ItemStackHandler stock, Map<Integer, Integer> held) {
                    return !altar.requiresCatalyst() || held.keySet().stream().map(stock::getStackInSlot)
                            .anyMatch(stack -> physicalCatalyst(stack) && altar.catalyst().test(stack));
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> used, Map<Integer, Integer> held, UniversalFluidInventory fluids) {
                    return validMedia(stock, held)
                            ? Optional.of(new UniversalPaidOutcome(altar.output(), ItemStack.EMPTY, altar.duration(), List.of()))
                            : Optional.empty();
                }
            })));
        }
    }

    private static void addRitualProcesses(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var manager = level.getRecipeManager();
        var goldPowder = Ingredient.of(ModBlocks.GOLD_POWDER.asItem());
        for (var ritual : TreeRitualRecipeBridge.scan(manager)) {
            var inputs = new ArrayList<>(ritual.ingredients());
            inputs.add(ritual.sapling());
            inputs.addAll(Collections.nCopies(TreeRitualRecipeBridge.GOLD_POWDER_PER_OPERATION, goldPowder));
            NativeProcessProjection.add(out, ritual.id(), UniversalMachineProfile.RITUAL, NativeProcessProjection.counted(inputs),
                    List.of(), List.of(), ritual.output(), ritual.time(), 0);
        }
        for (var ritual : AnimalSpawnerRecipeBridge.scan(manager)) {
            var inputs = new ArrayList<UniversalProcessRecipe.Need>();
            for (int i = 0; i < ritual.ingredients().size(); i++) {
                inputs.add(new UniversalProcessRecipe.Need(ritual.ingredients().get(i), ritual.inputAmounts().get(i)));
            }
            int common = Math.ceilDiv(ritual.auraCost(), UniversalMagicResources.AURA_PER_MAGIC);
            NativeProcessProjection.add(out, ritual.id(), UniversalMachineProfile.RITUAL, inputs,
                    List.of(), List.of(), ritual.outputEgg(), ritual.time(), common);
        }
    }

    static boolean hasPatternRequest(ItemStackHandler inventory, int inputCount) {
        for (int slot = 0; slot < inputCount; slot++) {
            if (NatureAuraRecipeBridge.hasPatternRecipeMarker(inventory.getStackInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    record Conversion(MachineRecipeResult recipe, boolean requiresCatalyst) {
    }

    static List<Conversion> conversions(Level level, ItemStackHandler inventory) {
        return conversions(level, inventory, false);
    }

    private static List<Conversion> conversions(Level level, ItemStackHandler inventory, boolean includeMedia) {
        var aura = auraType(level);
        if (aura == null) return List.of();
        List<Conversion> choices = new ArrayList<>();
        for (int slot = 0; slot < 2; slot++) {
            var input = inventory.getStackInSlot(slot);
            var catalysts = altarCatalysts(inventory, 1 - slot, includeMedia);
            for (var view : NatureAuraRecipeBridge.matchingAltarRecipes(level, input, catalysts)) {
                choices.add(new Conversion(new MachineRecipeResult(view.id(), view.output(), view.duration(),
                        List.of(new InputUse(slot, 1)), -1, -1, null, null, Map.of(aura, view.auraCost())), view.requiresCatalyst()));
            }
        }
        return choices;
    }

    static Optional<Conversion> findConversion(Level level, ItemStackHandler inventory) {
        return findConversion(level, inventory, false);
    }

    private static Optional<Conversion> findConversion(Level level, ItemStackHandler inventory, boolean includeMedia) {
        ResourceLocation resource = auraType(level);
        if (resource == null) return Optional.empty();

        Conversion fallback = null;
        boolean exactRequest = hasPatternRequest(inventory, 2);
        for (int slot = 0; slot < 2; slot++) {
            ItemStack reagent = inventory.getStackInSlot(slot);
            ItemStack catalyst = inventory.getStackInSlot(1 - slot);
            if (reagent.isEmpty() || NatureAuraRecipeBridge.isPatternContext(reagent)) continue;

            Optional<AltarRecipeView> candidate;
            if (exactRequest) {
                if (NatureAuraRecipeBridge.hasPatternRecipeMarker(catalyst)) continue;
                ResourceLocation id = NatureAuraRecipeBridge.patternRecipe(reagent);
                if (!NatureAuraRecipeBridge.patternMarkerMatchesRecipe(level, reagent, id)) continue;
                ItemStack clean = NatureAuraRecipeBridge.recipeInputView(reagent);
                int reagentSlot = slot;
                candidate = NatureAuraRecipeScanner.find(level.getRecipeManager(), id)
                        .filter(recipe -> recipe.input().test(clean))
                        .filter(recipe -> !recipe.requiresCatalyst()
                                || NatureAuraRecipeBridge.hasMatchingCatalyst(recipe, altarCatalysts(inventory, 1 - reagentSlot, includeMedia)));
            } else {
                candidate = NatureAuraRecipeBridge.findAltarRecipe(level, reagent, catalyst, null);
            }
            if (candidate.isEmpty()) continue;
            AltarRecipeView recipe = candidate.get();
            Conversion result = new Conversion(new MachineRecipeResult(
                    recipe.id(), recipe.output(), recipe.duration(), List.of(new InputUse(slot, 1)),
                    -1, -1, null, null, Map.of(resource, recipe.auraCost())), recipe.requiresCatalyst());
            if (result.requiresCatalyst() || exactRequest) return Optional.of(result);
            if (fallback == null) fallback = result;
        }
        return Optional.ofNullable(fallback);
    }

    private static List<ItemStack> altarCatalysts(ItemStackHandler stock, int rawSlot, boolean includeMedia) {
        var catalysts = new ArrayList<ItemStack>();
        catalysts.add(stock.getStackInSlot(rawSlot));
        if (includeMedia) {
            for (int slot : UniversalMediaRef.DEDICATED) catalysts.add(stock.getStackInSlot(slot));
        }
        return catalysts.stream().filter(UniversalNatureAdapter::physicalCatalyst).toList();
    }

    private static boolean physicalCatalyst(ItemStack stack) {
        return !stack.isEmpty() && !NatureAuraRecipeBridge.isPatternContext(stack)
                && !NatureAuraRecipeBridge.hasPatternRecipeMarker(stack);
    }

    /** Preserve a catalyst left in the old material slot without turning a signed sample into a physical catalyst. */
    private static Optional<Map<Integer, Integer>> reserveLegacyAltarCatalyst(AltarRecipeView altar, ItemStackHandler stock,
            int[] debit, java.util.function.IntUnaryOperator occupied) {
        if (!altar.requiresCatalyst()) return Optional.empty();
        for (int slot = 0; slot < Math.min(debit.length, 9); slot++) {
            var stack = stock.getStackInSlot(slot);
            if (debit[slot] == 0 && stack.getCount() > occupied.applyAsInt(slot)
                    && physicalCatalyst(stack) && altar.catalyst().test(stack)) return Optional.of(Map.of(slot, 1));
        }
        return Optional.empty();
    }

    /** An offering spends one trigger for every full ingredient group in the main slot. */
    static boolean isConversionPartner(Level level, ItemStack stack) {
        return NatureAuraRecipeBridge.isAltarCatalyst(level, stack)
                || NatureAuraRecipeScanner.scanOfferings(level.getRecipeManager()).stream().anyMatch(recipe -> recipe.startItem().test(stack));
    }

    static List<MachineRecipeResult> offerings(Level level, ItemStackHandler inventory) {
        ItemStack context = inventory.getStackInSlot(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT);
        if (!context.isEmpty() && !context.is(Items.WITHER_ROSE)) return List.of();
        List<MachineRecipeResult> choices = new ArrayList<>();
        for (int input = 0; input < 2; input++) {
            int trigger = 1 - input;
            var offered = inventory.getStackInSlot(input);
            var starter = inventory.getStackInSlot(trigger);
            var match = OfferingRecipeBridge.findRecipe(level, offered, starter);
            if (match.isEmpty()) continue;
            var converted = OfferingRecipeBridge.toMachineRecipe(match.get(), offered.getCount(), input, trigger);
            if (converted.isEmpty()) continue;
            var result = converted.get();
            var costs = new ArrayList<>(result.inputs());
            costs.add(new InputUse(trigger, 1));
            choices.add(new MachineRecipeResult(result.id(), result.output(), result.duration(), costs, -1));
        }
        return choices;
    }

    static List<MachineRecipeResult> treeRituals(Level level, ItemStackHandler inventory) {
        var occupied = ritualInputs(inventory);
        var recipes = TreeRitualRecipeBridge.scan(level.getRecipeManager());
        List<MachineRecipeResult> result = new ArrayList<>();
        for (int powder : occupied) {
            var stack = inventory.getStackInSlot(powder);
            if (!stack.is(ModBlocks.GOLD_POWDER.asItem()) || stack.getCount() < TreeRitualRecipeBridge.GOLD_POWDER_PER_OPERATION) continue;
            for (int sapling : occupied) {
                if (sapling == powder) continue;
                var slots = occupied.stream().filter(i -> i != powder && i != sapling).toList();
                var materials = slots.stream().map(inventory::getStackInSlot).toList();
                for (var recipe : recipes) {
                    var match = recipe.matchMaterials(materials, inventory.getStackInSlot(sapling));
                    if (match.isEmpty()) continue;
                    var costs = new ArrayList<>(remapInputs(match.get(), slots));
                    costs.add(new InputUse(sapling, 1));
                    costs.add(new InputUse(powder, TreeRitualRecipeBridge.GOLD_POWDER_PER_OPERATION));
                    result.add(new MachineRecipeResult(recipe.id(), recipe.output(), recipe.time(), costs, -1));
                }
            }
        }
        return result;
    }

    static List<MachineRecipeResult> findAnimalRituals(Level level, ItemStackHandler inventory) {
        ResourceLocation resource = auraType(level);
        var occupied = ritualInputs(inventory);
        if (resource == null || occupied.size() > AnimalSpawnerRecipeBridge.INPUT_SLOT_COUNT) return List.of();
        var materials = occupied.stream().map(inventory::getStackInSlot).toList();
        return AnimalSpawnerRecipeBridge.scan(level.getRecipeManager()).stream()
                .flatMap(recipe -> recipe.match(materials)
                        .map(costs -> new MachineRecipeResult(recipe.id(), recipe.outputEgg(), recipe.time(),
                                remapInputs(costs, occupied), -1, -1, null, null, Map.of(resource, recipe.auraCost()))).stream())
                .toList();
    }

    private static List<Integer> ritualInputs(ItemStackHandler inventory) {
        return java.util.stream.IntStream.range(0, NativeMagicMachineBlockEntity.INPUT_SLOTS)
                .filter(slot -> !inventory.getStackInSlot(slot).isEmpty()).boxed().toList();
    }

    private static List<InputUse> remapInputs(List<InputUse> costs, List<Integer> slots) {
        return costs.stream().map(use -> new InputUse(slots.get(use.slot()), use.count())).toList();
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(NaturesAuraAPI.AURA_CONTAINER_BLOCK_CAPABILITY,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_TILE.get(),
                (tile, side) -> new AuraView(tile));
        if (UniversalMachineContentModule.isRitualEnabled()) {
            event.registerBlockEntity(NaturesAuraAPI.AURA_CONTAINER_BLOCK_CAPABILITY,
                    UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_TILE.get(),
                    (tile, side) -> new AuraView(tile));
        }
        event.registerBlockEntity(NaturesAuraAPI.AURA_CONTAINER_BLOCK_CAPABILITY,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_TILE.get(),
                (tile, side) -> new AuraView(tile));
    }

    static void registerProductionCapabilities(RegisterCapabilitiesEvent event) {
        if (UniversalProductionRegistries.isResourceEnabled()) {
            event.registerBlockEntity(NaturesAuraAPI.AURA_CONTAINER_BLOCK_CAPABILITY,
                    UniversalProductionRegistries.RESOURCE_TILE.get(), (tile, side) -> new AuraView(tile));
        }
    }

    static void registerFactoryCapabilities(RegisterCapabilitiesEvent event) {
        for (var type : UniversalFactoryRegistries.enabledTiles()) {
            event.registerBlockEntity(NaturesAuraAPI.AURA_CONTAINER_BLOCK_CAPABILITY, type.get(), (tile, side) -> new AuraView(tile));
        }
    }

    private record AuraView(UniversalMagicResourceHost tile) implements IAuraContainer {
        @Override
        public int storeAura(int amount, boolean simulate) {
            ResourceLocation resource = tile.getAuraResource();
            return resource == null ? 0 : tile.insertResource(
                    resource, Math.clamp(amount, 0, TRANSFER_RATE), simulate);
        }

        @Override
        public int drainAura(int amount, boolean simulate) {
            ResourceLocation resource = tile.getAuraResource();
            return resource == null ? 0 : tile.extractResource(
                    resource, Math.clamp(amount, 0, TRANSFER_RATE), simulate);
        }

        @Override
        public int getStoredAura() {
            ResourceLocation resource = tile.getAuraResource();
            return resource == null ? 0 : tile.getResource(resource);
        }

        @Override
        public int getMaxAura() {
            ResourceLocation resource = tile.getAuraResource();
            return resource == null ? 0 : tile.getResourceCapacity(resource);
        }

        @Override
        public int getAuraColor() {
            ResourceLocation resource = tile.getAuraResource();
            IAuraType type = resource == null ? null : NaturesAuraAPI.AURA_TYPES.get(resource);
            return type == null ? 0x42A6BC : type.getColor();
        }

        @Override
        public boolean isAcceptableType(IAuraType type) {
            ResourceLocation resource = tile.getAuraResource();
            return resource != null && type != null && resource.equals(type.getName())
                    && (tile.acceptsResource(resource) || tile.providesResource(resource));
        }
    }
}
