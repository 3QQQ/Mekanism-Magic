package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.arsnouveau.ArsApparatusRecipeViews;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeBridge;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRegistries;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeScanner;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauMachineConfig;
import com.example.mekanismmagic.integration.common.recipe.BoundedSlotMatcher;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Role;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Slot;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.source.ISourceCap;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.common.crafting.recipes.ArmorUpgradeRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.EnchantmentRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.EnchantingApparatusRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.IEnchantingRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.ImbuementRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.ReactiveEnchantmentRecipe;
import com.hollingsworth.arsnouveau.common.items.data.ArmorPerkHolder;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarm;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.hollingsworth.arsnouveau.setup.registry.CapabilityRegistry;
import com.hollingsworth.arsnouveau.setup.registry.DataComponentRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMagicResources.SOURCE;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;

/** Loaded only with Ars Nouveau; all prices and matching come from its current recipes. */
final class UniversalArsAdapter {
    private static final int TRANSFER_RATE = 10_000;

    private UniversalArsAdapter() {
    }

    static final EarlyMagicSource WORKSTATION = new EarlyMagicSource() {
        public List<CollectorProgram> collectors() { return List.of(CollectorProgram.DRYGMY); }
        public List<ExchangeType> exchanges() {
            return List.of(new ExchangeType(SOURCE, 1, UniversalMagicResources.SOURCE_CAPACITY, "mekanism_magic.storage.source"));
        }
        public Candidates match(Request r) {
            if (r.profile() != UniversalMachineProfile.ASSEMBLY) return Candidates.ordinary(List.of());
            var bound = retainedIdentifiers(r);
            if (!bound.isEmpty()) return Candidates.qualified(bound, false);
            var results = new ArrayList<>(pedestalAssemblies(r.level(), r.stock(), true));
            findIdentifierAssembly(r.level(), r.stock()).map(result -> catalogIdentifier(r.level(), result)).ifPresent(results::add);
            return Candidates.ordinary(results);
        }
        public boolean hasReceipt(Request r) { return hasPatternRequest(r.stock(), r.profile().inputCount()); }
        public Optional<MachineRecipeResult> exact(Request r) {
            if (r.profile() == UniversalMachineProfile.CONVERSION) return findConversion(r.level(), r.stock());
            return retainedIdentifiers(r).stream().findFirst().or(() -> findAssembly(r.level(), r.stock()));
        }
        public void display(Level level, List<UniversalRecipeDisplay> out) {
            addDisplayRecipes(level, out);
            addIdentifierDisplayRecipes(level, out);
            addApparatusDisplay(level, out);
        }
        @Override public void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
            for (var holder : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
                var recipe = holder.value();
                if (recipe.getClass() != ImbuementRecipe.class || !recipe.getPedestalItems().isEmpty()) continue;
                NativeProcessProjection.add(out, holder.id(), UniversalMachineProfile.CONVERSION,
                        List.of(new UniversalProcessRecipe.Need(recipe.getInput(), 1)), List.of(), List.of(),
                        recipe.getResultItem(level.registryAccess()), ArsNouveauMachineConfig.IMBUEMENT_DURATION,
                        Math.max(0, recipe.getSource()));
            }
            for (var view : ArsApparatusRecipeViews.recipes(level)) {
                if (!ArsApparatusRecipeViews.isFixedUniversal(view.recipe())) continue;
                var apparatus = (EnchantingApparatusRecipe) view.recipe();
                var inputs = new ArrayList<Ingredient>();
                inputs.add(apparatus.reagent());
                inputs.addAll(apparatus.pedestalItems());
                NativeProcessProjection.add(out, view.id(), UniversalMachineProfile.ASSEMBLY, NativeProcessProjection.counted(inputs),
                        List.of(), List.of(), apparatus.getResultItem(level.registryAccess()),
                        ArsNouveauMachineConfig.APPARATUS_DURATION, ArsNouveauMachineConfig.apparatusSourceCost(apparatus.sourceCost()));
            }
        }
        @Override public boolean supportsExactDynamicOrders() { return true; }

        @Override public void dynamicProcesses(Request r, List<MachineRecipeResult> destination) {
            if (r.profile() == UniversalMachineProfile.ASSEMBLY) {
                destination.addAll(ArsNouveauRecipeBridge.universalDynamicApparatus(r.level(), r.stock(), r.choice()));
            }
        }
        @Override public int retainedSlot(Level level, UniversalMachineProfile profile, ItemStack item, boolean contextFree, boolean auxiliaryFree) {
            return profile == UniversalMachineProfile.ASSEMBLY && contextFree && isIdentifier(item)
                    && !ArsNouveauRecipeBridge.hasPatternRecipeMarker(item) ? CONTEXT_SLOT : -1;
        }
    };

    static boolean hasPatternRequest(ItemStackHandler inventory, int inputCount) {
        for (int slot = 0; slot < inputCount; slot++) {
            if (ArsNouveauRecipeBridge.hasPatternRecipeMarker(inventory.getStackInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    static Optional<MachineRecipeResult> findConversion(Level level, ItemStackHandler inventory) {
        boolean exactRequest = hasPatternRequest(inventory, 2);
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = inventory.getStackInSlot(slot);
            if (input.isEmpty()) continue;
            if (ArsNouveauRecipeBridge.hasPatternRecipeMarker(input)) {
                ResourceLocation exact = ArsNouveauRecipeBridge.patternRecipe(input);
                if (exact != null) {
                    Optional<MachineRecipeResult> found = ArsNouveauRecipeBridge
                            .findCatalystFreeImbuementByRecipe(level, inventory, slot, exact);
                    if (found.isPresent()) return found;
                }
                continue;
            }
            if (exactRequest) continue;
            for (var recipe : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
                if (!recipe.value().getPedestalItems().isEmpty()) continue;
                Optional<MachineRecipeResult> found = ArsNouveauRecipeBridge
                        .findCatalystFreeImbuementByRecipe(level, inventory, slot, recipe.id());
                if (found.isPresent()) return found;
            }
        }
        return Optional.empty();
    }

    static List<MachineRecipeResult> conversions(Level level, ItemStackHandler inventory) {
        List<MachineRecipeResult> result = new ArrayList<>();
        for (int slot = 0; slot < 2; slot++) {
            if (inventory.getStackInSlot(slot).isEmpty()) continue;
            for (var holder : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
                if (!holder.value().getPedestalItems().isEmpty()) continue;
                ArsNouveauRecipeBridge.findCatalystFreeImbuementByRecipe(level, inventory, slot, holder.id()).ifPresent(result::add);
            }
        }
        return result;
    }

    static List<MachineRecipeResult> assemblies(Level level, ItemStackHandler inventory) {
        var result = new ArrayList<>(pedestalAssemblies(level, inventory, false));
        result.addAll(ArsNouveauRecipeBridge.apparatusChoices(level, inventory, 0, 9));
        return result;
    }

    private static List<MachineRecipeResult> pedestalAssemblies(Level level, ItemStackHandler inventory, boolean universal) {
        List<MachineRecipeResult> result = new ArrayList<>();
        // All reactions use the real input slot indices for consumption.
        for (int slot = 0; slot < 9; slot++) {
            var reagent = inventory.getStackInSlot(slot);
            if (reagent.isEmpty()) continue;
            List<ItemStack> pedestals = new ArrayList<>();
            for (int other = 0; other < 9; other++) {
                if (other != slot && !inventory.getStackInSlot(other).isEmpty())
                    pedestals.add(inventory.getStackInSlot(other).copyWithCount(1));
            }
            for (var holder : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
                var recipe = holder.value();
                if (recipe.getPedestalItems().isEmpty() || universal && recipe.getClass() != ImbuementRecipe.class
                        || !recipe.getInput().test(reagent)) continue;
                var media = universal ? pedestalMedia(inventory, holder) : Optional.<Map<Integer, Integer>>empty();
                var match = media.isEmpty() ? Optional.<MachineRecipeResult>empty()
                        : ArsNouveauRecipeBridge.matchRetainedPedestals(level, slot, reagent, pedestalStacks(inventory, media.get()), holder);
                if (match.isEmpty() && !pedestals.isEmpty()) {
                    match = ArsNouveauRecipeBridge.matchRetainedPedestals(level, slot, reagent, pedestals, holder);
                }
                match.ifPresent(result::add);
            }
        }
        return result;
    }

    static void appendExactImbuement(EarlyMagicSource.Request request, List<MachineRecipeResult> out) {
        var identifiers = retainedIdentifiers(request);
        if (!identifiers.isEmpty()) out.addAll(identifiers);
        else {
            var stock = request.stock();
            if (stock.getStackInSlot(0).getCount() == 1
                    && java.util.stream.IntStream.range(1, 9).allMatch(slot -> stock.getStackInSlot(slot).isEmpty())) {
                out.addAll(pedestalAssemblies(request.level(), stock, true));
            }
            findIdentifierAssembly(request.level(), stock).map(result -> catalogIdentifier(request.level(), result)).ifPresent(out::add);
        }
    }

    static boolean isImbuementOrder(Level level, List<ItemStack> offered, ItemStack promised) {
        return ArsNouveauRecipeScanner.scan(level.getRecipeManager()).stream()
                .map(RecipeHolder::value)
                .filter(recipe -> recipe.getClass() == ImbuementRecipe.class && !recipe.getPedestalItems().isEmpty())
                .anyMatch(recipe -> ItemStack.isSameItem(recipe.getResultItem(level.registryAccess()), promised)
                        && offered.stream().anyMatch(recipe.getInput()::test));
    }

    private static Optional<Map<Integer, Integer>> pedestalMedia(ItemStackHandler stock, RecipeHolder<ImbuementRecipe> holder) {
        var ingredients = holder.value().getPedestalItems();
        if (ingredients.isEmpty() || ingredients.size() > 8) return Optional.empty();
        int[] indices = UniversalMediaRef.DEDICATED;
        int[] available = new int[indices.length];
        boolean[][] matches = new boolean[ingredients.size()][indices.length];
        for (int i = 0; i < indices.length; i++) {
            var stack = stock.getStackInSlot(indices[i]);
            if (stack.isEmpty() || ArsNouveauRecipeBridge.hasPatternRecipeMarker(stack)) continue;
            available[i] = stack.getCount();
            for (int item = 0; item < ingredients.size(); item++) matches[item][i] = ingredients.get(item).test(stack);
        }
        return BoundedSlotMatcher.match(matches, available).map(counts -> {
            var held = new LinkedHashMap<Integer, Integer>();
            for (int i = 0; i < counts.length; i++) if (counts[i] > 0) held.put(indices[i], counts[i]);
            return held;
        });
    }

    private static List<ItemStack> pedestalStacks(ItemStackHandler stock, Map<Integer, Integer> held) {
        var items = new ArrayList<ItemStack>();
        held.forEach((slot, count) -> {
            for (int i = 0; i < count; i++) items.add(stock.getStackInSlot(slot).copyWithCount(1));
        });
        return items;
    }

    static Optional<MachineRecipeResult> findAssembly(Level level, ItemStackHandler inventory) {
        Optional<MachineRecipeResult> imbuement = ArsNouveauRecipeBridge
                .findImbuementWithRetainedPedestals(level, inventory, 0, 1, 8);
        if (imbuement.isPresent() || hasPatternRequest(inventory, 9)) return imbuement;
        return ArsNouveauRecipeBridge.findApparatusRecipe(level, inventory, 0, 9);
    }

    static Optional<MachineRecipeResult> findRetainedIdentifier(Level level, ItemStackHandler inventory) {
        var slots = java.util.stream.IntStream.range(0, 9).filter(i -> !inventory.getStackInSlot(i).isEmpty()).boxed().toList();
        if (slots.size() != 2) return Optional.empty();
        for (int index = 0; index < 2; index++) {
            var identifier = inventory.getStackInSlot(slots.get(index));
            if (ArsNouveauRecipeBridge.hasPatternRecipeMarker(identifier)) continue;
            var match = ArsNouveauRecipeBridge.findImbuementWithRetainedIdentifier(level, inventory, slots.get(1 - index), identifier);
            if (match.isPresent()) return match;
        }
        return Optional.empty();
    }

    private static List<MachineRecipeResult> retainedIdentifiers(EarlyMagicSource.Request request) {
        var stock = request.stock();
        var level = request.level();
        var chosen = request.choice();
        var context = stock.getStackInSlot(CONTEXT_SLOT);
        var raw = new ArrayList<Integer>();
        for (int i = 0; i < 9; i++) if (!stock.getStackInSlot(i).isEmpty()) raw.add(i);
        // An identifier in a pre-existing material slot remains usable even if its medium slot is occupied.
        int legacy = !isIdentifier(context) && raw.size() == 2
                ? raw.stream().filter(i -> isIdentifier(stock.getStackInSlot(i))).findFirst().orElse(-1) : -1;
        var identifier = legacy < 0 ? context : stock.getStackInSlot(legacy);
        if (!isIdentifier(identifier) || ArsNouveauRecipeBridge.hasPatternRecipeMarker(identifier)) return List.of();
        var matched = new ArrayList<MachineRecipeResult>();
        for (int slot : raw) {
            if (slot == legacy) continue;
            boolean marked = ArsNouveauRecipeBridge.hasPatternRecipeMarker(stock.getStackInSlot(slot));
            for (var holder : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
                if (holder.value().getClass() != ImbuementRecipe.class || holder.value().getPedestalItems().isEmpty()) continue;
                var projected = ArsNouveauRecipeBridge.retainedImbuementId(holder.id());
                var key = marked && !projected.equals(chosen) ? holder.id() : projected;
                if (chosen != null && !chosen.equals(key)) continue;
                ArsNouveauRecipeBridge.findImbuementWithRetainedIdentifier(level, stock, slot, identifier, holder.id())
                        .map(result -> withId(result, key)).ifPresent(matched::add);
            }
        }
        return matched;
    }

    static boolean acceptsRetainedOrder(Level level, ResourceLocation projectedId, ItemStack reagent, ItemStack physical) {
        var id = ArsNouveauRecipeBridge.nativeRetainedImbuementId(projectedId);
        if (id == null || reagent.getCount() != 1 || !isIdentifier(physical)
                || ArsNouveauRecipeBridge.hasPatternRecipeMarker(reagent)
                || ArsNouveauRecipeBridge.hasPatternRecipeMarker(physical)) return false;
        var nativeRecipe = ArsNouveauRecipeScanner.find(level.getRecipeManager(), id);
        if (nativeRecipe == null || nativeRecipe.value().getClass() != ImbuementRecipe.class) return false;
        var stock = new ItemStackHandler(1);
        stock.setStackInSlot(0, reagent.copy());
        return ArsNouveauRecipeBridge.findImbuementWithRetainedIdentifier(level, stock, 0, physical, id).isPresent();
    }

    static boolean isIdentifier(ItemStack stack) {
        return stack.is(ArsNouveauRegistries.CATALYST_IDENTIFIER_ITEM.get());
    }

    static void reservePedestalsAndIdentifier(Level level, MachineRecipeResult result, ItemStackHandler stock, int[] debit,
                                              Map<Integer, Integer> media) {
        var nativeId = ArsNouveauRecipeBridge.nativeRetainedImbuementId(result.id());
        boolean identifierBranch = nativeId != null;
        var id = identifierBranch ? nativeId : result.id();
        var holder = ArsNouveauRecipeScanner.find(level.getRecipeManager(), id);
        if (holder == null || holder.value().getPedestalItems().isEmpty()) return;
        if (result.inputs().isEmpty()) return;
        int reagent = result.inputs().getFirst().slot();
        if (identifierBranch || ArsNouveauRecipeBridge.hasPatternRecipeMarker(stock.getStackInSlot(reagent))) {
            var context = stock.getStackInSlot(CONTEXT_SLOT);
            if (isIdentifier(context) && ArsNouveauRecipeBridge.identifierMatchesRecipe(level, context, id)) {
                media.clear();
                media.put(CONTEXT_SLOT, 1);
                return;
            }
            for (int slot = 0; slot < 9; slot++) {
                var stack = stock.getStackInSlot(slot);
                if (debit[slot] == 0 && isIdentifier(stack) && ArsNouveauRecipeBridge.identifierMatchesRecipe(level, stack, id)) {
                    media.clear();
                    media.put(slot, 1);
                    return;
                }
            }
        }
        if (identifierBranch) return;
        pedestalMedia(stock, holder).filter(held -> ArsNouveauRecipeBridge.matchRetainedPedestals(level, reagent,
                ArsNouveauRecipeBridge.recipeInputView(stock.getStackInSlot(reagent)), pedestalStacks(stock, held), holder).isPresent())
                .ifPresent(held -> {
                    media.clear();
                    media.putAll(held);
                });
    }

    private static MachineRecipeResult catalogIdentifier(Level level, MachineRecipeResult result) {
        for (var row : ArsNouveauRecipeBridge.catalystIdentifierJeiRecipes(level)) {
            if (ItemStack.matches(result.output(), row.output())) return withId(result, row.id());
        }
        return result;
    }

    private static MachineRecipeResult withId(MachineRecipeResult result, ResourceLocation id) {
        return new MachineRecipeResult(id, result.output(), result.duration(), result.inputs(), result.activationSlot(),
                result.specialInputSlot(), result.completion(), result.specialInputHandler(), result.resourceCosts());
    }

    static boolean canLockDynamic(Level level, UniversalRecipeDisplay row) {
        return row.profile() == UniversalMachineProfile.ASSEMBLY && dynamicApparatus(level, row.id()).isPresent();
    }

    static boolean acceptsDynamicApparatusInput(Level level, ResourceLocation id, ItemStack stack) {
        return dynamicApparatus(level, id).filter(recipe -> ArsApparatusRecipeViews.isReagentType(level, recipe, stack)
                || ArsApparatusRecipeViews.pedestalIngredients(recipe).stream().anyMatch(ingredient -> ingredient.test(stack)))
                .isPresent();
    }

    private static Optional<IEnchantingRecipe> dynamicApparatus(Level level, ResourceLocation id) {
        if (level == null || id == null) return Optional.empty();
        return level.getRecipeManager().byKey(id).map(RecipeHolder::value)
                .filter(IEnchantingRecipe.class::isInstance).map(IEnchantingRecipe.class::cast)
                .filter(recipe -> ArsApparatusRecipeViews.isSupportedUniversal(recipe)
                        && !ArsApparatusRecipeViews.isFixedUniversal(recipe)
                        && ArsApparatusRecipeViews.pedestalIngredients(recipe).size() <= 8);
    }

    private static ItemStack apparatusReagentExample(Level level, IEnchantingRecipe recipe, ItemStack reagent) {
        var example = reagent.copy();
        if (recipe instanceof ArmorUpgradeRecipe armor && armor.tier() > 1) {
            var perks = example.getOrDefault(DataComponentRegistry.ARMOR_PERKS, new ArmorPerkHolder());
            example.set(DataComponentRegistry.ARMOR_PERKS, perks.setTier(armor.tier() - 1));
        }
        if (recipe instanceof EnchantmentRecipe enchantment && enchantment.enchantLevel() > 1) {
            if (example.is(Items.BOOK)) example = new ItemStack(Items.ENCHANTED_BOOK);
            var known = enchantment.holderFor(level);
            if (EnchantmentHelper.getEnchantmentsForCrafting(example).getLevel(known) == 0) {
                example.enchant(known, enchantment.enchantLevel() - 1);
            }
        }
        return example;
    }

    private static void addApparatusDisplay(Level level, List<UniversalRecipeDisplay> out) {
        for (var view : ArsApparatusRecipeViews.recipes(level)) {
            var recipe = view.recipe();
            if (!ArsApparatusRecipeViews.isSupportedUniversal(recipe) || ArsApparatusRecipeViews.isFixedUniversal(recipe)) continue;
            var layout = ArsApparatusRecipeViews.selectInputs(level, recipe, List.of());
            if (!layout.valid()) continue;
            var reagents = new ArrayList<ItemStack>();
            ItemStack preview = ItemStack.EMPTY;
            var pedestals = layout.pedestals().stream().map(ItemStack::copy).toList();
            if (recipe instanceof ReactiveEnchantmentRecipe) {
                var parchment = BuiltInRegistries.ITEM.get(ResourceLocation.parse("ars_nouveau:spell_parchment"));
                for (var pedestal : pedestals) {
                    if (pedestal.is(parchment)) {
                        SpellCasterRegistry.from(pedestal).setSpell(new Spell(MethodTouch.INSTANCE, EffectHarm.INSTANCE))
                                .saveToStack(pedestal);
                    }
                }
            }
            for (var reagent : layout.reagents()) {
                var example = apparatusReagentExample(level, recipe, reagent);
                var combination = new ArrayList<ItemStack>();
                combination.add(example);
                combination.addAll(pedestals);
                var result = ArsApparatusRecipeViews.assembleExact(level, recipe, combination);
                if (result.isEmpty()) continue;
                if (reagents.stream().noneMatch(stack -> ItemStack.matches(stack, example))) reagents.add(example);
                if (preview.isEmpty()) preview = result.get();
            }
            if (preview.isEmpty()) continue;
            if (recipe instanceof EnchantingApparatusRecipe apparatus && recipe.getClass() == EnchantingApparatusRecipe.class) {
                reagents = new ArrayList<>(UniversalRecipeCatalog.examples(apparatus.reagent()));
            }
            var slots = new ArrayList<Slot>();
            slots.add(new Slot(0, Role.CONSUMED, reagents));
            for (var ingredient : ArsApparatusRecipeViews.pedestalIngredients(recipe)) {
                slots.add(new Slot(slots.size(), Role.CONSUMED, UniversalRecipeCatalog.examples(ingredient)));
            }
            out.add(new UniversalRecipeDisplay(view.id(), UniversalMachineProfile.ASSEMBLY, slots, preview,
                    ArsNouveauMachineConfig.APPARATUS_DURATION, Map.of(SOURCE, ArsNouveauMachineConfig.apparatusSourceCost(recipe.sourceCost())),
                    Map.of(), false, List.of(), 0, List.of(), FluidStack.EMPTY, true));
        }
    }

    static Optional<MachineRecipeResult> findIdentifierAssembly(Level level, ItemStackHandler inventory) {
        return hasPatternRequest(inventory, 9) ? Optional.empty()
                : ArsNouveauRecipeBridge.findCatalystIdentifier(level, inventory, 0, 9);
    }

    static void addDisplayRecipes(Level level, List<UniversalRecipeDisplay> recipes) {
        for (var holder : ArsNouveauRecipeScanner.scan(level.getRecipeManager())) {
            var recipe = holder.value();
            var pedestals = recipe.getPedestalItems();
            ItemStack output = recipe.getResultItem(level.registryAccess());
            if (recipe.getClass() != ImbuementRecipe.class || pedestals.isEmpty() || pedestals.size() > 8 || output.isEmpty()) continue;
            List<Slot> slots = new ArrayList<>();
            slots.add(new Slot(0, Role.CONSUMED, UniversalRecipeCatalog.examples(recipe.getInput())));
            for (int index = 0; index < pedestals.size(); index++) {
                int slot = pedestals.size() <= UniversalMediaRef.DEDICATED.length ? UniversalMediaRef.DEDICATED[index] : index + 1;
                slots.add(new Slot(slot, Role.RETAINED, UniversalRecipeCatalog.examples(pedestals.get(index))));
            }
            recipes.add(new UniversalRecipeDisplay(holder.id(), UniversalMachineProfile.ASSEMBLY, slots, output,
                    ArsNouveauMachineConfig.IMBUEMENT_DURATION, Map.of(SOURCE, Math.max(0, recipe.getSource())), Map.of()));
        }
    }

    static void addIdentifierDisplayRecipes(Level level, List<UniversalRecipeDisplay> recipes) {
        for (var recipe : ArsNouveauRecipeBridge.catalystIdentifierJeiRecipes(level)) {
            ItemStackHandler samples = new ItemStackHandler(9);
            List<Slot> slots = new ArrayList<>();
            for (int index = 0; index < recipe.catalysts().size(); index++) {
                ItemStack sample = ArsNouveauRecipeBridge.representativeChoice(recipe.catalysts().get(index));
                samples.setStackInSlot(index, sample);
                slots.add(new Slot(index, Role.CONSUMED, UniversalRecipeCatalog.examples(recipe.catalysts().get(index))));
            }
            Optional<MachineRecipeResult> result = findIdentifierAssembly(level, samples);
            if (result.isEmpty() || !ItemStack.matches(result.get().output(), recipe.output())) continue;
            recipes.add(new UniversalRecipeDisplay(recipe.id(), UniversalMachineProfile.ASSEMBLY,
                    slots, result.get().output(), result.get().duration(), Map.of(), Map.of(), false));
        }
        for (var recipe : ArsNouveauRecipeBridge.identifierImbuementJeiRecipes(level)) {
            var id = ArsNouveauRecipeBridge.patternRecipe(recipe.identifier());
            var nativeRecipe = ArsNouveauRecipeScanner.find(level.getRecipeManager(), id);
            if (nativeRecipe == null || nativeRecipe.value().getClass() != ImbuementRecipe.class) continue;
            var physical = ArsNouveauRecipeBridge.createIdentifierForRecipe(level, id);
            if (!ArsNouveauRecipeBridge.identifierMatchesRecipe(level, physical, id)) continue;
            List<Slot> slots = List.of(
                    new Slot(0, Role.CONSUMED, UniversalRecipeCatalog.examples(recipe.input())),
                    new Slot(CONTEXT_SLOT, Role.RETAINED, List.of(physical)));
            recipes.add(new UniversalRecipeDisplay(ArsNouveauRecipeBridge.retainedImbuementId(id), UniversalMachineProfile.ASSEMBLY,
                    slots, recipe.output(), ArsNouveauMachineConfig.IMBUEMENT_DURATION,
                    Map.of(SOURCE, recipe.sourceCost()), Map.of(), false));
        }
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_TILE.get(),
                (tile, side) -> new SourceCapView(tile));
        event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_TILE.get(),
                (tile, side) -> new SourceCapView(tile));
        event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_TILE.get(),
                (tile, side) -> new SourceCapView(tile));
    }

    static void registerProductionCapabilities(RegisterCapabilitiesEvent event) {
        if (UniversalProductionRegistries.isResourceEnabled()) {
            event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY, UniversalProductionRegistries.RESOURCE_TILE.get(),
                    (tile, side) -> new SourceCapView(tile));
        }
        if (UniversalProductionRegistries.isCollectorEnabled()) {
            event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY, UniversalProductionRegistries.COLLECTOR_TILE.get(),
                    (tile, side) -> new SourceCapView(tile));
        }
    }

    static void registerFactoryCapabilities(RegisterCapabilitiesEvent event) {
        for (var type : UniversalFactoryRegistries.enabledTiles()) {
            event.registerBlockEntity(CapabilityRegistry.SOURCE_CAPABILITY, type.get(), (tile, side) -> new SourceCapView(tile));
        }
    }

    /** Cached capability callers see the current exchange direction. */
    private record SourceCapView(UniversalMagicResourceHost tile) implements ISourceCap {
        @Override public boolean canAcceptSource(int amount) { return receiveSource(amount, true) > 0; }
        @Override public boolean canProvideSource(int amount) { return extractSource(amount, true) > 0; }
        @Override public int getMaxExtract() { return tile.providesResource(SOURCE) ? TRANSFER_RATE : 0; }
        @Override public int getMaxReceive() { return tile.acceptsResource(SOURCE) ? TRANSFER_RATE : 0; }
        @Override public boolean canExtract() { return canProvideSource(1); }
        @Override public int getSource() { return tile.getResource(SOURCE); }
        @Override public int getSourceCapacity() { return tile.getResourceCapacity(SOURCE); }
        @Override public void setSource(int amount) { setStored(tile, amount); }
        @Override public void setMaxSource(int amount) { /* Capacity belongs to the machine tier. */ }
        @Override public int receiveSource(int amount, boolean simulate) {
            return tile.insertResource(SOURCE, Math.clamp(amount, 0, TRANSFER_RATE), simulate);
        }
        @Override public int extractSource(int amount, boolean simulate) {
            return tile.extractResource(SOURCE, Math.clamp(amount, 0, TRANSFER_RATE), simulate);
        }
    }

    private static int setStored(UniversalMagicResourceHost tile, int amount) {
        int target = Math.clamp(amount, 0, tile.getResourceCapacity(SOURCE));
        int current = tile.getResource(SOURCE);
        if (target > current) tile.insertResource(SOURCE, target - current, false);
        else if (target < current) tile.extractResource(SOURCE, current - target, false);
        return tile.getResource(SOURCE);
    }
}
