package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.*;

/**
 * One entry per integration, shared by block availability, the workstations, their factories and JEI.
 * Suppliers are evaluated only after the optional mod gate has passed.
 */
interface EarlyMagicSource {
    record Entry(BooleanSupplier enabled, Supplier<EarlyMagicSource> source, Set<UniversalMachineProfile> profiles) {
    }

    List<Entry> SOURCES = List.of(
            new Entry(ModCompatibility::arsNouveauMachineContentEnabled, () -> UniversalArsAdapter.WORKSTATION, Set.of(CONVERSION, ASSEMBLY)),
            new Entry(ModCompatibility::naturesAuraLoaded, () -> UniversalNatureAdapter.WORKSTATION, Set.of(CONVERSION, RITUAL)),
            new Entry(ModCompatibility::forbiddenArcanusIntegrationEnabled, () -> UniversalForbiddenAdapter.WORKSTATION, Set.of(CONVERSION, ASSEMBLY)),
            new Entry(ModCompatibility::occultismLoaded, () -> UniversalOccultismAdapter.WORKSTATION, Set.of(CONVERSION, RITUAL)),
            new Entry(ModCompatibility::malumIntegrationEnabled, () -> UniversalMalumAdapter.WORKSTATION, Set.of(CONVERSION, ASSEMBLY, RITUAL)),
            new Entry(ModCompatibility::goetyIntegrationEnabled, () -> UniversalGoetyAdapter.WORKSTATION, Set.of(CONVERSION, ASSEMBLY, RITUAL)),
            new Entry(ModCompatibility::astralSorceryIntegrationEnabled, () -> UniversalAstralAdapter.WORKSTATION, Set.of(CONVERSION, ASSEMBLY, RITUAL))
    );

    record Request(Level level, ItemStackHandler stock, UniversalMachineProfile profile, long seed, int tier,
                   boolean environment, ResourceLocation choice) {
        Request(Level level, ItemStackHandler stock, UniversalMachineProfile profile, long seed, int tier, boolean environment) {
            this(level, stock, profile, seed, tier, environment, null);
        }
    }

    record Candidates(List<MachineRecipeResult> recipes, List<MachineRecipeResult> qualified, boolean hiddenTrade) {
        static Candidates ordinary(List<MachineRecipeResult> recipes) {
            return new Candidates(recipes, List.of(), false);
        }

        static Candidates qualified(List<MachineRecipeResult> recipes, boolean trade) {
            return new Candidates(List.of(), recipes, trade);
        }
    }

    default Candidates match(Request request) {
        return Candidates.ordinary(List.of());
    }

    default void display(Level level, List<UniversalRecipeDisplay> destination) {
    }

    default void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> destination) {
    }

    default void dynamicProcesses(Request request, List<MachineRecipeResult> destination) { }

    static void appendDynamic(Request request, List<MachineRecipeResult> destination) {
        for (var entry : enabledSources(request.profile())) entry.dynamicProcesses(request, destination);
    }

    /** Opt in only when these matchers produce deterministic, inventory-only results from the supplied stock. */
    default boolean supportsExactDynamicOrders() { return false; }

    static void appendExactDynamic(Request request, List<MachineRecipeResult> destination) {
        for (var source : enabledSources(request.profile())) {
            if (source.supportsExactDynamicOrders()) source.dynamicProcesses(request, destination);
        }
    }

    record ExchangeType(ResourceLocation id, int nativeUnitsPerMagic, int capacity, String translation) {
        public ExchangeType {
            if (nativeUnitsPerMagic <= 0 || capacity <= 0 || nativeUnitsPerMagic > Integer.MAX_VALUE / 1000)
                throw new IllegalArgumentException("Invalid exchange denomination for " + id);
        }
    }

    default List<ExchangeType> exchanges() {
        return List.of();
    }

    default List<CollectorProgram> collectors() {
        return List.of();
    }

    static List<CollectorProgram> collectorPrograms() {
        return CollectorIndex.PROGRAMS;
    }

    final class CollectorIndex {
        private static final List<CollectorProgram> PROGRAMS = SOURCES.stream().filter(entry -> entry.enabled.getAsBoolean())
                .flatMap(entry -> entry.source.get().collectors().stream()).sorted(java.util.Comparator.comparing(p -> p.id().toString())).toList();

        private CollectorIndex() {
        }
    }

    static List<ExchangeType> exchangeTypes() {
        return SOURCES.stream().filter(e -> e.enabled.getAsBoolean()).flatMap(e -> e.source.get().exchanges().stream()).toList();
    }

    default boolean hasReceipt(Request request) {
        return false;
    }

    default Optional<MachineRecipeResult> exact(Request request) {
        return Optional.empty();
    }

    default ItemStack byproduct(Level level, ItemStackHandler stock, MachineRecipeResult recipe, boolean simulate) {
        return ItemStack.EMPTY;
    }

    default int retainedSlot(Level level, UniversalMachineProfile profile, ItemStack item, boolean contextFree, boolean auxiliaryFree) {
        return -1;
    }

    private static List<EarlyMagicSource> enabledSources(UniversalMachineProfile profile) {
        return SOURCES.stream().filter(e -> e.profiles.contains(profile) && e.enabled.getAsBoolean())
                .map(e -> e.source.get()).toList();
    }

    static int setupSlot(Level level, UniversalMachineProfile profile, ItemStack item, boolean contextFree, boolean auxiliaryFree) {
        for (var source : enabledSources(profile)) {
            int slot = source.retainedSlot(level, profile, item, contextFree, auxiliaryFree);
            if (slot >= 0) return slot;
        }
        return -1;
    }

    static ItemStack returnedItem(Level level, UniversalMachineProfile profile, ItemStackHandler stock, MachineRecipeResult recipe, boolean simulate) {
        var declared = UniversalProcessRecipe.find(level, recipe.id()).orElse(null);
        if (declared != null) return declared.byproduct().copy();
        for (var source : enabledSources(profile)) {
            var item = source.byproduct(level, stock, recipe, simulate);
            if (!item.isEmpty()) return item;
        }
        return ItemStack.EMPTY;
    }

    static boolean supports(UniversalMachineProfile profile) {
        return SOURCES.stream().anyMatch(e -> e.profiles.contains(profile) && e.enabled.getAsBoolean());
    }

    static Candidates matchSources(Request request) {
        var sources = enabledSources(request.profile);
        // Detect receipts even on the wrong kind of workstation. A stale or foreign order must fail closed.
        var signed = SOURCES.stream().filter(e -> e.enabled.getAsBoolean()).map(e -> e.source.get())
                .filter(source -> source.hasReceipt(request)).toList();
        if (!signed.isEmpty()) {
            return Candidates.ordinary(signed.size() == 1 && sources.contains(signed.getFirst())
                    ? signed.getFirst().exact(request).stream().toList() : List.of());
        }
        var ordinary = new ArrayList<MachineRecipeResult>();
        var qualified = new ArrayList<MachineRecipeResult>();
        for (var source : sources) {
            var result = source.match(request);
            if (result.hiddenTrade && !result.qualified.isEmpty()) return result;
            qualified.addAll(result.qualified);
            ordinary.addAll(result.recipes);
        }
        return new Candidates(ordinary, qualified, false);
    }
}
