package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.astralsorcery.AstralLumenBuffer;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.component.StoredLumenComponent;
import hellfirepvp.astralsorcery.common.ingredient.IsLumenBindableIngredient;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputBindLumen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Native typed crystals identify the binding. The resource machine supplies the actual charge separately. */
public final class UniversalAstralLumenItems {
    private UniversalAstralLumenItems() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var holder : AstralImmersionRecipeBridge.scan(level.getRecipeManager())) {
            var source = holder.value();
            if (!(source.getOutputModifiers().getFirst() instanceof LiquidStarlightOutputBindLumen)
                    || source.getInput().count() != 1 || source.getOtherInputs().size() != 2
                    || source.getOtherInputs().stream().anyMatch(need -> need.count() != 1)) continue;
            var seed = bindingCrystalIngredient(source.getInput().ingredient());
            if (seed.isEmpty()) continue;
            var parts = source.getOtherInputs().stream().map(need -> need.ingredient()).toList();
            var target = parts.stream().filter(ingredient -> ingredient.isCustom()
                    && ingredient.getCustomIngredient() instanceof IsLumenBindableIngredient).findFirst().orElse(Ingredient.EMPTY);
            var reagents = parts.stream().filter(part -> part != target).toList();
            if (target.isEmpty() || reagents.size() != 1 || reagents.getFirst().isEmpty()) continue;
            var reagent = reagents.getFirst();
            var examples = target.getItems();
            if (examples.length == 0) continue;
            long duration = 1L + source.getDuration() + source.getRandomAdditionalDuration();
            if (duration <= 0 || duration > NativeProcessProjection.MAX_DURATION) continue;
            var media = List.of(new UniversalProcessRecipe.Need(seed, 1));
            var fluid = List.of(new UniversalProcessRecipe.Liquid(FluidsAS.LIQUID_STARLIGHT.stack(starlightCost()),
                    source.consumesLiquid() ? 10_000 : 0));
            var nativeBinding = new UniversalProcessRecipe(UniversalMachineProfile.ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH,
                    List.of(new UniversalProcessRecipe.Need(reagent, 1), new UniversalProcessRecipe.Need(target, 1)),
                    media, fluid, examples[0].copyWithCount(1), FluidStack.EMPTY, (int) duration, 1, false);
            out.add(new RecipeHolder<>(holder.id(), binding(level, holder, target, nativeBinding, false)));
            if (source.consumesLiquid()) {
                var potion = new UniversalProcessRecipe(UniversalMachineProfile.ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH,
                        List.of(new UniversalProcessRecipe.Need(reagent, 1), new UniversalProcessRecipe.Need(Ingredient.of(ItemsAS.STARDEW.get()), 1)),
                        media, fluid, ItemsAS.STARDEW.toStack(), FluidStack.EMPTY, (int) duration, 1, false);
                out.add(new RecipeHolder<>(stardewBindingId(holder.id()), binding(level, holder, target, potion, true)));
            }
        }
    }

    static ResourceLocation stardewBindingId(ResourceLocation nativeId) {
        return ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                "astral_stardew_binding/" + nativeId.getNamespace() + "/" + nativeId.getPath());
    }

    private static UniversalProcessRecipe binding(Level level,
            RecipeHolder<LiquidStarlightRecipe> holder,
            Ingredient target, UniversalProcessRecipe recipe, boolean fixedPotion) {
        return recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean supportsComponentPattern() { return fixedPotion; }
            @Override public boolean acceptsPatternFocus(int index, ItemStack stack) {
                return fixedPotion && index == 1 && target.test(stack);
            }
            @Override public boolean patternUsesInstalledMedia() { return fixedPotion; }
            @Override public boolean requiresSelection() { return fixedPotion; }

            private ItemStack bind(ItemStackHandler stock, List<InputUse> used, Map<Integer, Integer> media) {
                if (media.size() != 1 || used.size() != 2 || used.stream().anyMatch(use -> use.count() != 1)) return ItemStack.EMPTY;
                var sample = stock.getStackInSlot(media.keySet().iterator().next()).copyWithCount(1);
                var actual = used.stream().map(use -> stock.getStackInSlot(use.slot()).copyWithCount(1)).toList();
                var input = actual.stream().filter(target::test).findFirst().orElse(ItemStack.EMPTY);
                if (input.isEmpty() || AstralImmersionRecipeBridge.allocate(holder, List.of(sample, actual.getFirst(), actual.getLast())).isEmpty()) {
                    return ItemStack.EMPTY;
                }
                var output = fixedPotion
                        ? AstralImmersionExecution.bindStardewAtMinimum(level.registryAccess(), sample, input)
                        : AstralImmersionExecution.bindLumen(sample, input, false);
                return ItemStack.matches(input, output) ? ItemStack.EMPTY : output;
            }

            private Optional<UniversalPaidOutcome> potionOutcome(ItemStackHandler stock, List<InputUse> used) {
                return recipe.reserveMedia(stock, ignored -> 0)
                        .map(media -> bind(stock, used, media)).filter(output -> !output.isEmpty())
                        .map(output -> new UniversalPaidOutcome(output, ItemStack.EMPTY, recipe.duration(), List.of()));
            }

            @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> used, ItemStack declared) {
                return fixedPotion ? potionOutcome(stock, used).map(UniversalPaidOutcome::output).orElse(declared) : declared;
            }

            @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used) {
                return fixedPotion ? potionOutcome(stock, used) : Optional.empty();
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory tanks) {
                var output = bind(stock, used, media);
                if (output.isEmpty()) return Optional.empty();
                int ticks = 1 + AstralImmersionRecipeBridge.nativeThreshold(holder.value(), server.random.nextLong());
                return UniversalPaidOutcome.pack(List.of(output), ticks, List.of());
            }
        });
    }

    private static Ingredient bindingCrystalIngredient(Ingredient nativeInput) {
        var options = Arrays.stream(crystalExamples()).filter(nativeInput::test)
                .map(stack -> DataComponentIngredient.of(false, stack)).toArray(Ingredient[]::new);
        if (options.length == 0) return Ingredient.EMPTY;
        return options.length == 1 ? options[0] : CompoundIngredient.of(options);
    }

    public static ItemStack[] crystalExamples() {
        return LumenResources.IDS.stream().map(AstralLumenBuffer::resolve).filter(Objects::nonNull).flatMap(type ->
                LumenComponent.of(type).stream().map(component -> {
                    var item = ItemsAS.LUMEN_CRYSTAL.toStack();
                    item.set(DataComponentsAS.LUMEN, component);
                    return item;
                })).toArray(ItemStack[]::new);
    }

    public static boolean isCrystal(ItemStack stack) {
        var component = stack.get(DataComponentsAS.LUMEN);
        return stack.is(ItemsAS.LUMEN_CRYSTAL) && component != null && !component.lumen().is(LumenAS.NONE.getKey());
    }

    public static boolean acceptsFillTarget(ItemStack stack) {
        var lumen = stack.get(DataComponentsAS.STORED_LUMEN);
        return lumen != null && lumen.properties().canFill();
    }

    static Optional<Fill> fill(ItemStack seed, ItemStack target) {
        if (!isCrystal(seed) || !acceptsFillTarget(target)) return Optional.empty();
        var type = seed.get(DataComponentsAS.LUMEN).lumen().value();
        var component = target.get(DataComponentsAS.STORED_LUMEN);
        if (!component.canStoreFromExistingLumen(type)) return Optional.empty();
        var storage = component.getStoredLumen(type);
        int capacity = storage.map(StoredLumenComponent.StoredLumen::maxAmount).orElse(component.properties().capacity());
        int stored = storage.map(StoredLumenComponent.StoredLumen::amount).orElse(0);
        int amount = (int) Math.clamp((long) capacity - stored, 0L, StoredLumenComponent.DEFAULT_CAPACITY);
        if (amount == 0) return Optional.empty();
        var result = AstralImmersionExecution.fillLumen(seed, target, amount);
        return result.isEmpty() ? Optional.empty() : Optional.of(new Fill(result, amount));
    }

    public static ItemStack fillExample(ItemStack crystal, boolean charged) {
        if (!isCrystal(crystal)) return ItemStack.EMPTY;
        var type = crystal.get(DataComponentsAS.LUMEN).lumen().value();
        var example = ItemsAS.CRYSTAL_SWORD.toStack();
        var storage = example.getOrDefault(DataComponentsAS.STORED_LUMEN, StoredLumenComponent.EMPTY)
                .updateProperties(StoredLumenComponent.Properties::allowFill);
        int capacity = Math.max(1, storage.properties().capacity());
        example.set(DataComponentsAS.STORED_LUMEN, storage.updateLumenStack(type,
                charged ? Math.min(capacity, StoredLumenComponent.DEFAULT_CAPACITY) : 0, capacity));
        return example;
    }

    public static int starlightCost() { return AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB; }

    record Fill(ItemStack result, int amount) { }
}
