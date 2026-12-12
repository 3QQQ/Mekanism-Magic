package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.BoundedSlotMatcher;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Declarative machine work with real counted inputs and independently held fluids. */
public record UniversalProcessRecipe(UniversalMachineProfile profile, ResourceLocation branch,
        List<Need> items, List<Need> media, List<Liquid> fluids, ItemStack result, FluidStack fluidResult, int duration, int magic, boolean requiresEnvironment, ItemStack byproduct, PaidResolver paidResolver)
        implements Recipe<RecipeInput> {
    public UniversalProcessRecipe(UniversalMachineProfile profile, ResourceLocation branch, List<Need> items,
            List<Need> media, List<Liquid> fluids, ItemStack result, FluidStack fluidResult, int duration, int magic) {
        this(profile, branch, items, media, fluids, result, fluidResult, duration, magic, false);
    }

    public UniversalProcessRecipe(UniversalMachineProfile profile, ResourceLocation branch, List<Need> items,
            List<Need> media, List<Liquid> fluids, ItemStack result, FluidStack fluidResult, int duration, int magic,
            boolean requiresEnvironment) {
        this(profile, branch, items, media, fluids, result, fluidResult, duration, magic, requiresEnvironment, ItemStack.EMPTY);
    }

    public UniversalProcessRecipe(UniversalMachineProfile profile, ResourceLocation branch, List<Need> items,
            List<Need> media, List<Liquid> fluids, ItemStack result, FluidStack fluidResult, int duration, int magic,
            boolean requiresEnvironment, ItemStack byproduct) {
        this(profile, branch, items, media, fluids, result, fluidResult, duration, magic, requiresEnvironment, byproduct, null);
    }

    interface PaidResolver {
        default boolean hasFixedPrimaryResult() { return false; }
        default boolean matrixCompatible() { return false; }
        default boolean supportsFixedPattern() { return false; }
        default boolean patternRequiresWorkingFluid() { return false; }
        default boolean supportsComponentPattern() { return false; }
        default boolean patternRequiresFocus() { return true; }
        default boolean acceptsPatternFocus(int index, ItemStack stack) { return index == 0; }
        default boolean patternUsesInstalledMedia() { return false; }
        default boolean remembersPatternProduct() { return patternUsesInstalledMedia(); }
        default boolean patternRequiresRecipeLock() { return false; }

        /** Computes the exact deliverable from actual offered stacks without performing payment. */
        default Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel level, ItemStackHandler stock,
                List<InputUse> consumed) {
            return Optional.empty();
        }

        /** Exact quantity for the matched stock, with the declared item identity. */
        default ItemStack previewResult(ItemStackHandler stock, List<InputUse> consumed, ItemStack declared) {
            return declared;
        }

        default Optional<List<InputUse>> matchItems(ItemStackHandler stock,
                Supplier<Optional<List<InputUse>>> declared) {
            return declared.get();
        }
        default boolean requiresSelection() { return false; }

        default boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                Supplier<Optional<Map<Integer, Integer>>> reserve) { return true; }

        default boolean acceptsOptionalMedium(ItemStack stack) { return false; }

        default Optional<Map<Integer, Integer>> reserveMedia(ItemStackHandler stock,
                java.util.function.IntUnaryOperator occupied, Supplier<Optional<Map<Integer, Integer>>> declared) {
            return declared.get();
        }

        default Optional<Map<Integer, Integer>> reserveLegacyMedia(ItemStackHandler stock, int[] debit,
                java.util.function.IntUnaryOperator occupied) { return Optional.empty(); }
        default boolean acceptsFluids(UniversalFluidInventory fluids) { return true; }

        default boolean accepts(ItemStackHandler stock, List<InputUse> consumed) { return true; }

        Optional<UniversalPaidOutcome> resolve(ServerLevel level, ItemStackHandler stock, List<InputUse> consumed,
                                               Map<Integer, Integer> media, UniversalFluidInventory fluids);
    }

    UniversalProcessRecipe resolvingWith(PaidResolver resolver) {
        return new UniversalProcessRecipe(profile, branch, items, media, fluids, result, fluidResult, duration, magic,
                requiresEnvironment, byproduct, resolver);
    }

    public static final ResourceLocation DEFAULT_BRANCH = ResourceLocation.parse("mekanism_magic:default");
    private static final String PATH = "universal_process";
    private static final Map<RecipeManager, Definitions> DEFINITIONS = new WeakHashMap<>();
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, MekanismMagic.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MekanismMagic.MOD_ID);
    public static final RecipeType<UniversalProcessRecipe> TYPE = RecipeType.simple(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, PATH));

    public record Need(Ingredient ingredient, int count) {
        private static final Codec<Need> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Need::ingredient),
                Codec.intRange(1, 64).fieldOf("count").forGetter(Need::count)).apply(fields, Need::new));
    }

    public record Liquid(FluidStack stock, int consumeChance) {
        private static final Codec<Liquid> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                FluidStack.CODEC.fieldOf("stack").forGetter(Liquid::stock),
                Codec.intRange(0, 10_000).optionalFieldOf("consume_chance", 10_000).forGetter(Liquid::consumeChance))
                .apply(fields, Liquid::new));
    }

    private static final Codec<UniversalMachineProfile> PROFILE = Codec.STRING.xmap(
            name -> UniversalMachineProfile.valueOf(name.toUpperCase(java.util.Locale.ROOT)),
            profile -> profile.name().toLowerCase(java.util.Locale.ROOT));
    private static final MapCodec<UniversalProcessRecipe> DEFINITION = RecordCodecBuilder.mapCodec(fields -> fields.group(
            PROFILE.fieldOf("profile").forGetter(UniversalProcessRecipe::profile),
            ResourceLocation.CODEC.optionalFieldOf("branch", DEFAULT_BRANCH).forGetter(UniversalProcessRecipe::branch),
            Need.CODEC.listOf(0, 16).optionalFieldOf("items", List.of()).forGetter(UniversalProcessRecipe::items),
            Need.CODEC.listOf(0, 4).optionalFieldOf("media", List.of()).forGetter(UniversalProcessRecipe::media),
            Liquid.CODEC.listOf(0, 2).optionalFieldOf("fluids", List.of()).forGetter(UniversalProcessRecipe::fluids),
            ItemStack.CODEC.optionalFieldOf("result", ItemStack.EMPTY).forGetter(UniversalProcessRecipe::result),
            FluidStack.CODEC.optionalFieldOf("fluid_result", FluidStack.EMPTY).forGetter(UniversalProcessRecipe::fluidResult),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(UniversalProcessRecipe::duration),
            Codec.intRange(0, UniversalMagicResources.MAGIC_CAPACITY).fieldOf("magic").forGetter(UniversalProcessRecipe::magic),
            Codec.BOOL.optionalFieldOf("requires_environment", false).forGetter(UniversalProcessRecipe::requiresEnvironment),
            ItemStack.CODEC.optionalFieldOf("byproduct", ItemStack.EMPTY).forGetter(UniversalProcessRecipe::byproduct)
    ).apply(fields, UniversalProcessRecipe::new));

    private static final RecipeSerializer<UniversalProcessRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override public MapCodec<UniversalProcessRecipe> codec() { return DEFINITION; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, UniversalProcessRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(DEFINITION.codec());
        }
    };
    static {
        TYPES.register(PATH, () -> TYPE);
        SERIALIZERS.register(PATH, () -> SERIALIZER);
    }

    public UniversalProcessRecipe {
        items = List.copyOf(items);
        media = List.copyOf(media);
        fluids = List.copyOf(fluids);
        result = result.copy();
        byproduct = byproduct.copy();
        fluidResult = fluidResult.copy();
        if ((!byproduct.isEmpty() && byproduct.getCount() > byproduct.getMaxStackSize()) || profile == UniversalMachineProfile.MATRIX || (items.isEmpty() && fluids.isEmpty()) || (result.isEmpty() && fluidResult.isEmpty())
                || fluids.stream().anyMatch(liquid -> liquid.stock.getAmount() > UniversalFluidInventory.CAPACITY)
                || fluidResult.getAmount() > UniversalFluidInventory.CAPACITY) {
            throw new IllegalArgumentException("Unsupported universal process");
        }
    }

    public static void register(net.neoforged.bus.api.IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.OnDatapackSyncEvent event) -> {
                    if (event.getPlayer() == null) {
                        invalidate(event.getPlayerList().getServer().getRecipeManager());
                        UniversalIntake.invalidate();
                    }
                });
    }

    public static Optional<UniversalProcessRecipe> find(Level level, ResourceLocation id) {
        if (level == null) return Optional.empty();
        return Optional.ofNullable(definitions(level).byId().get(id)).map(RecipeHolder::value);
    }

    public static List<RecipeHolder<UniversalProcessRecipe>> all(Level level) {
        return definitions(level).all();
    }

    public static synchronized void invalidate(RecipeManager manager) {
        DEFINITIONS.remove(manager);
    }

    private static synchronized Definitions definitions(Level level) {
        return DEFINITIONS.computeIfAbsent(level.getRecipeManager(), manager -> {
            var recipes = new LinkedHashMap<ResourceLocation, RecipeHolder<UniversalProcessRecipe>>();
            for (var holder : manager.getAllRecipesFor(TYPE)) recipes.put(holder.id(), holder);
            var imported = new ArrayList<RecipeHolder<UniversalProcessRecipe>>();
            for (var entry : EarlyMagicSource.SOURCES) {
                if (entry.enabled().getAsBoolean()) entry.source().get().processes(level, imported);
            }
            for (var holder : imported) recipes.putIfAbsent(holder.id(), holder);
            return new Definitions(List.copyOf(recipes.values()), Map.copyOf(recipes));
        });
    }

    private record Definitions(List<RecipeHolder<UniversalProcessRecipe>> all,
                               Map<ResourceLocation, RecipeHolder<UniversalProcessRecipe>> byId) { }

    boolean supportsFixedPattern() { return paidResolver == null || paidResolver.supportsFixedPattern(); }

    public boolean supportsComponentPattern() { return paidResolver != null && paidResolver.supportsComponentPattern(); }

    public boolean patternRequiresFocus() { return supportsComponentPattern() && paidResolver.patternRequiresFocus(); }

    public boolean acceptsPatternFocus(int index, ItemStack stack) {
        return supportsComponentPattern() && index >= 0 && index < items.size()
                && items.get(index).ingredient().test(stack) && paidResolver.acceptsPatternFocus(index, stack);
    }

    public boolean patternUsesInstalledMedia() { return paidResolver != null && paidResolver.patternUsesInstalledMedia(); }

    public boolean patternRequiresRecipeLock() { return paidResolver != null && paidResolver.patternRequiresRecipeLock(); }

    boolean patternRequiresWorkingFluid() { return paidResolver != null && paidResolver.patternRequiresWorkingFluid(); }

    boolean canReuseWorkingFluid() {
        return patternRequiresWorkingFluid() || !fluids.isEmpty() && fluids.stream().allMatch(cost -> cost.consumeChance() == 0);
    }

    /** A zero placeholder from a weighted reaction is not a guaranteed working bath. */
    public boolean retainsPatternFluid() {
        return (supportsFixedPattern() || supportsComponentPattern()) && !fluids.isEmpty()
                && fluids.stream().allMatch(cost -> cost.consumeChance() == 0);
    }

    public boolean hasExactPatternFluids() {
        return retainsPatternFluid() || fluids.stream().allMatch(cost -> cost.consumeChance() == 10_000);
    }

    public boolean matchesExactInputs(List<ItemStack> inputs, List<FluidStack> liquids) {
        return exactPatternResult(inputs, liquids).isPresent();
    }

    public Optional<ItemStack> exactPatternResult(List<ItemStack> inputs, List<FluidStack> liquids) {
        if (!supportsFixedPattern()) return Optional.empty();
        return matchExactPattern(inputs, liquids, null).map(match -> match.plan().output().copy());
    }

    /** Resolves only material-defined products for the AE-only Mohist Core. */
    public Optional<SimulatedOutput> simulateCraft(ServerLevel level, List<ItemStack> offered, List<FluidStack> liquids) {
        if (patternUsesInstalledMedia() || !supportsFixedPattern() && !supportsComponentPattern()) return Optional.empty();
        if (fluids.stream().anyMatch(cost -> cost.consumeChance() > 0 && cost.consumeChance() < 10_000)) return Optional.empty();
        var consumedFluids = fluids.stream().filter(cost -> cost.consumeChance() == 10_000).toList();
        if (!matchesSimulationFluids(consumedFluids, liquids)) return Optional.empty();
        var split = UniversalOrderState.splitItems(offered, profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize());
        if (split == null) return Optional.empty();
        var stock = UniversalOrderState.trialStock(split);
        int count = split.stream().mapToInt(ItemStack::getCount).sum();
        var paid = matchItems(stock).filter(uses -> uses.stream().mapToInt(InputUse::count).sum() == count)
                .filter(uses -> paidResolver == null || paidResolver.accepts(stock, uses));
        return paid.flatMap(uses -> {
            if (supportsComponentPattern()) {
                return paidResolver.componentPatternProducts(level, stock, uses)
                        .filter(outcome -> !outcome.output().isEmpty())
                        .map(outcome -> new SimulatedOutput(patternItems(outcome.output(), outcome.byproduct()), fluidResult.copy()));
            }
            ItemStack output = paidResolver == null ? result : paidResolver.previewResult(stock, uses, result);
            if (output.isEmpty() && fluidResult.isEmpty()) return Optional.empty();
            return Optional.of(new SimulatedOutput(patternItems(output, byproduct), fluidResult.copy()));
        });
    }

    private static boolean matchesSimulationFluids(List<Liquid> needed, List<FluidStack> offered) {
        long expectedTotal = needed.stream().mapToLong(entry -> entry.stock().getAmount()).sum();
        if (expectedTotal != offered.stream().mapToLong(FluidStack::getAmount).sum()) return false;
        for (var entry : needed) {
            long neededAmount = needed.stream().map(Liquid::stock)
                    .filter(stack -> FluidStack.isSameFluidSameComponents(stack, entry.stock()))
                    .mapToLong(FluidStack::getAmount).sum();
            long offeredAmount = offered.stream().filter(stack -> FluidStack.isSameFluidSameComponents(stack, entry.stock()))
                    .mapToLong(FluidStack::getAmount).sum();
            if (neededAmount != offeredAmount) return false;
        }
        return true;
    }

    public record SimulatedOutput(List<ItemStack> items, FluidStack fluid) { }

    /** Returns the complete item multiset promised by a processing pattern. */
    public Optional<List<ItemStack>> exactPatternItems(ServerLevel level, List<ItemStack> inputs, List<FluidStack> liquids) {
        return exactPatternItems(level, inputs, liquids, null);
    }

    public Optional<List<ItemStack>> exactPatternItems(ServerLevel level, List<ItemStack> inputs, List<FluidStack> liquids,
            NativeMagicMachineBlockEntity machine) {
        if (!supportsComponentPattern()) {
            return supportsFixedPattern() ? matchExactPattern(inputs, liquids, machine)
                    .map(match -> patternItems(match.plan().output(), byproduct)) : Optional.empty();
        }
        if (patternUsesInstalledMedia() && machine == null) return Optional.empty();
        return matchExactPattern(inputs, liquids, machine)
                .flatMap(match -> paidResolver.componentPatternProducts(level, match.stock(), match.plan().inputs()))
                .filter(result -> !result.output().isEmpty())
                .map(result -> patternItems(result.output(), result.byproduct()));
    }

    private static List<ItemStack> patternItems(ItemStack primary, ItemStack secondary) {
        return java.util.stream.Stream.of(primary, secondary).filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
    }

    private record ExactPatternInput(ItemStackHandler stock, MachineRecipeResult plan) { }

    private Optional<ExactPatternInput> matchExactPattern(List<ItemStack> inputs, List<FluidStack> liquids,
            NativeMagicMachineBlockEntity machine) {
        var split = UniversalOrderState.splitItems(inputs, profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize());
        if (split == null) return Optional.empty();
        var stock = UniversalOrderState.trialStock(split);
        if (machine != null && patternUsesInstalledMedia()) UniversalOrderState.copyMedia(machine, stock);
        var existing = machine instanceof UniversalOrderHost host ? host.fluids() : null;
        var tanks = patternFluidStock(liquids, existing);
        if (tanks == null) return Optional.empty();
        int quantity = split.stream().mapToInt(ItemStack::getCount).sum();
        return prepare(DEFAULT_BRANCH, stock, tanks)
                .filter(plan -> plan.inputs().stream().mapToInt(InputUse::count).sum() == quantity)
                .map(plan -> new ExactPatternInput(stock, plan));
    }

    /** Working liquid stays in the machine's ledger and is not a promised AE return. */
    UniversalFluidInventory patternFluidStock(List<FluidStack> offered, UniversalFluidInventory existing) {
        if (offered.isEmpty() && canReuseWorkingFluid() && existing != null && existing.hasInput()) return existing;
        if (patternRequiresWorkingFluid()
                || fluids.stream().mapToInt(need -> need.stock.getAmount()).sum() != offered.stream().mapToInt(FluidStack::getAmount).sum()) return null;
        var trial = new UniversalFluidInventory(stack -> true, () -> {});
        var port = trial.port(true, false);
        for (var liquid : offered) {
            if (port.fill(liquid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) != liquid.getAmount()) return null;
        }
        return trial;
    }

    Optional<MachineRecipeResult> prepare(ResourceLocation id, ItemStackHandler stock, UniversalFluidInventory tanks) {
        if (!fluids.isEmpty() && (tanks == null || !tanks.canPay(fluids))) return Optional.empty();
        if (paidResolver != null && !paidResolver.acceptsFluids(tanks)) return Optional.empty();
        return matchItems(stock).filter(consumed -> paidResolver == null || paidResolver.accepts(stock, consumed))
                .map(consumed -> new MachineRecipeResult(id,
                        paidResolver == null ? result : paidResolver.previewResult(stock, consumed, result),
                        duration, consumed, -1, -1, null, null,
                        Map.of(UniversalMagicResources.COMMON, magic)));
    }

    Optional<List<InputUse>> matchItems(ItemStackHandler stock) {
        return paidResolver == null ? matchDeclaredItems(stock) : paidResolver.matchItems(stock, () -> matchDeclaredItems(stock));
    }

    private Optional<List<InputUse>> matchDeclaredItems(ItemStackHandler stock) {
        int size = profile == UniversalMachineProfile.CONVERSION ? 9 : profile.stockSize();
        int[] capacities = new int[size];
        for (int i = 0; i < size; i++) capacities[i] = stock.getStackInSlot(i).getCount();
        var rows = new ArrayList<boolean[]>();
        for (var need : items) {
            var accepted = new boolean[size];
            for (int i = 0; i < size; i++) accepted[i] = need.ingredient.test(stock.getStackInSlot(i));
            for (int i = 0; i < need.count; i++) rows.add(accepted);
        }
        return BoundedSlotMatcher.match(rows.toArray(boolean[][]::new), capacities).map(uses -> {
            var consumed = new ArrayList<InputUse>();
            for (int slot = 0; slot < uses.length; slot++) if (uses[slot] > 0) consumed.add(new InputUse(slot, uses[slot]));
            return List.copyOf(consumed);
        });
    }

    Optional<Map<Integer, Integer>> reserveMedia(ItemStackHandler stock, java.util.function.IntUnaryOperator alreadyReserved) {
        return paidResolver == null ? reserveDeclaredMedia(stock, alreadyReserved)
                : paidResolver.reserveMedia(stock, alreadyReserved, () -> reserveDeclaredMedia(stock, alreadyReserved));
    }

    private Optional<Map<Integer, Integer>> reserveDeclaredMedia(ItemStackHandler stock, java.util.function.IntUnaryOperator alreadyReserved) {
        int[] slots = UniversalMediaRef.DEDICATED;
        int[] free = new int[slots.length];
        for (int i = 0; i < slots.length; i++) free[i] = Math.max(0, stock.getStackInSlot(slots[i]).getCount() - alreadyReserved.applyAsInt(slots[i]));
        var rows = new ArrayList<boolean[]>();
        for (var need : media) {
            var accepted = new boolean[slots.length];
            for (int i = 0; i < slots.length; i++) accepted[i] = need.ingredient.test(stock.getStackInSlot(slots[i]));
            for (int i = 0; i < need.count; i++) rows.add(accepted);
        }
        return BoundedSlotMatcher.match(rows.toArray(boolean[][]::new), free).map(used -> {
            var result = new java.util.LinkedHashMap<Integer, Integer>();
            for (int i = 0; i < slots.length; i++) if (used[i] > 0) result.put(slots[i], used[i]);
            return result;
        });
    }

    UniversalRecipeDisplay display(ResourceLocation id) {
        var slots = new ArrayList<UniversalRecipeDisplay.Slot>();
        for (var item : items) slots.add(new UniversalRecipeDisplay.Slot(slots.size(), UniversalRecipeDisplay.Role.CONSUMED,
                UniversalRecipeCatalog.examples(item.ingredient).stream().map(example -> example.copyWithCount(item.count)).toList()));
        for (int i = 0; i < media.size(); i++) {
            var medium = media.get(i);
            slots.add(new UniversalRecipeDisplay.Slot(UniversalMediaRef.DEDICATED[i], UniversalRecipeDisplay.Role.RETAINED,
                    UniversalRecipeCatalog.examples(medium.ingredient).stream().map(example -> example.copyWithCount(medium.count)).toList()));
        }
        return new UniversalRecipeDisplay(id, profile, slots, result, duration,
                Map.of(UniversalMagicResources.COMMON, magic), Map.of(), paidResolver != null && paidResolver.matrixCompatible(), List.of(), 0,
                fluids.stream().map(Liquid::stock).toList(), fluidResult, !supportsFixedPattern(), byproduct);
    }

    @Override public boolean matches(RecipeInput inventory, Level level) { return false; }
    @Override public ItemStack assemble(RecipeInput inventory, HolderLookup.Provider registries) { return result.copy(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return result.copy(); }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }
    @Override public RecipeType<?> getType() { return TYPE; }
    @Override public boolean isSpecial() { return true; }
}
