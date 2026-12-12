package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.crystal.CrystalPropertyGenerator;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.item.block.CelestialCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.item.block.GemCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.item.tool.CrystalToolItem;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormCrystalCluster;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormGemCrystalCluster;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenCrystallizationRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.example.mekanismmagic.integration.universal.UniversalAstralItemProcesses.workableCrystal;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.ASSEMBLY;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.CONVERSION;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** Formation emits a physical native cluster. Maturation works on that item in a separate paid operation. */
final class UniversalAstralCultivation {
    private static final int STAGE_TICKS = 600;
    private static final int CULTIVATION_MAGIC = 20;

    private UniversalAstralCultivation() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        formation(level, out);
        maturation(out);
        crystallization(level, out);
    }

    private static void formation(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var holder : AstralImmersionRecipeBridge.scan(level.getRecipeManager())) {
            var nativeRecipe = holder.value();
            var modifier = nativeRecipe.getOutputModifiers().getFirst();
            boolean gem = modifier.getClass() == LiquidStarlightOutputFormGemCrystalCluster.class;
            if (!gem && modifier.getClass() != LiquidStarlightOutputFormCrystalCluster.class) continue;
            if (nativeRecipe.getInput().count() != 1 || nativeRecipe.getOtherInputs().size() != 1
                    || nativeRecipe.getOtherInputs().getFirst().count() != 1) continue;
            var primary = nativeRecipe.getInput().ingredient();
            var crystal = nativeRecipe.getOtherInputs().getFirst().ingredient();
            if (primary.isEmpty() || crystal.isEmpty()) continue;
            var seed = gem ? new ItemStack(BlocksAS.GEM_CRYSTAL_CLUSTER.asItem()) : new ItemStack(BlocksAS.CELESTIAL_CRYSTAL_CLUSTER.asItem());
            if (seed.isEmpty()) continue;
            if (gem) GemCrystalClusterBlockItem.setStage(seed, GrowthStageType.STAGE_0);
            else CelestialCrystalClusterBlockItem.setStage(seed, 0);
            long duration = 1L + nativeRecipe.getDuration() + nativeRecipe.getRandomAdditionalDuration();
            if (duration <= 0 || duration > NativeProcessProjection.MAX_DURATION) continue;

            var recipe = new UniversalProcessRecipe(ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH,
                    List.of(new UniversalProcessRecipe.Need(primary, 1), new UniversalProcessRecipe.Need(crystal, 1)),
                    List.of(), List.of(starlight(AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB, nativeRecipe.consumesLiquid())),
                    seed, FluidStack.EMPTY, (int) duration, CULTIVATION_MAGIC, false);
            out.add(new RecipeHolder<>(holder.id(), recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                private Optional<ItemStack> findCrystal(ItemStackHandler stock, List<InputUse> used) {
                    if (used.size() != 2 || used.stream().anyMatch(use -> use.count() != 1)) return Optional.empty();
                    var first = stock.getStackInSlot(used.getFirst().slot());
                    var second = stock.getStackInSlot(used.getLast().slot());
                    if (primary.test(first) && workableCrystal(second) && crystal.test(second)
                            && AstralImmersionRecipeBridge.allocate(holder, List.of(first.copyWithCount(1), second.copy())).isPresent()) {
                        return Optional.of(second);
                    }
                    if (primary.test(second) && workableCrystal(first) && crystal.test(first)
                            && AstralImmersionRecipeBridge.allocate(holder, List.of(second.copyWithCount(1), first.copy())).isPresent()) {
                        return Optional.of(first);
                    }
                    return Optional.empty();
                }
                @Override public boolean accepts(ItemStackHandler stock, List<InputUse> used) {
                    return findCrystal(stock, used).isPresent();
                }
                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory tanks) {
                    return findCrystal(stock, used).flatMap(source -> {
                        var result = seed.copy();
                        if (!gem) {
                            var defaults = ItemsAS.CELESTIAL_CRYSTAL.toStack().getOrDefault(
                                    DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
                            var original = source.get(DataComponentsAS.CRYSTAL_ATTRIBUTES);
                            var generated = CrystalPropertyGenerator.generateRandomProperties(original.setProperties(defaults.getProperties()));
                            var event = new CrystalPropertyEvent.Change(source.copy(), CrystalPropertyEvent.Change.Type.FORM_CRYSTAL_CLUSTER,
                                    original, generated);
                            NeoForge.EVENT_BUS.post(event);
                            result.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, event.getResultComponent());
                        }
                        int ticks = 1 + AstralImmersionRecipeBridge.nativeThreshold(nativeRecipe, server.random.nextLong());
                        return UniversalPaidOutcome.pack(List.of(result), ticks, List.of());
                    });
                }
            })));
        }
    }

    private static void maturation(List<RecipeHolder<UniversalProcessRecipe>> out) {
        var cluster = BlocksAS.CELESTIAL_CRYSTAL_CLUSTER.asItem();
        var celestial = ItemsAS.CELESTIAL_CRYSTAL.toStack();
        var dust = ItemsAS.STARDUST.toStack().copyWithCount(2);
        var recipe = maturationRecipe(Ingredient.of(cluster), celestial, dust, 4 * STAGE_TICKS);
        out.add(new RecipeHolder<>(id("celestial_crystal"), recipe.resolvingWith(culture(
                UniversalAstralItemProcesses::workableCrystal, seed -> {
                    var result = celestial.copy();
                    result.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, seed.get(DataComponentsAS.CRYSTAL_ATTRIBUTES));
                    CrystalToolItem.updateModifiers(result);
                    return UniversalPaidOutcome.pack(List.of(result, dust),
                            remainingTicks(4, CelestialCrystalClusterBlockItem.getStage(seed)), List.of());
                }))));
        addGem(out, "dynamism_day", GrowthStageType.STAGE_2_DAY, ItemsAS.DYNAMISM_GEM_DAY.toStack());
        addGem(out, "dynamism_night", GrowthStageType.STAGE_2_NIGHT, ItemsAS.DYNAMISM_GEM_NIGHT.toStack());
        addGem(out, "dynamism_sky", GrowthStageType.STAGE_2_SKY, ItemsAS.DYNAMISM_GEM_SKY.toStack());
    }

    private static void addGem(List<RecipeHolder<UniversalProcessRecipe>> out, String branch, GrowthStageType target, ItemStack gem) {
        var recipe = maturationRecipe(Ingredient.of(BlocksAS.GEM_CRYSTAL_CLUSTER.asItem()), gem, ItemStack.EMPTY, 2 * STAGE_TICKS);
        out.add(new RecipeHolder<>(id(branch), recipe.resolvingWith(culture(seed -> {
            var stage = GemCrystalClusterBlockItem.getStage(seed);
            return stage.getGrowthStage() < 2 || stage == target;
        }, seed -> {
            var output = gem.copy();
            DynamismGemModifierHelper.rollGem(output);
            return UniversalPaidOutcome.pack(List.of(output),
                    remainingTicks(2, GemCrystalClusterBlockItem.getStage(seed).getGrowthStage()), List.of());
        }))));
    }

    private static UniversalProcessRecipe maturationRecipe(Ingredient input, ItemStack result, ItemStack byproduct, int ticks) {
        return new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH,
                List.of(new UniversalProcessRecipe.Need(input, 1)), List.of(), List.of(), result, FluidStack.EMPTY,
                ticks, CULTIVATION_MAGIC, true, byproduct);
    }

    private static UniversalProcessRecipe.PaidResolver culture(Predicate<ItemStack> valid,
            Function<ItemStack, Optional<UniversalPaidOutcome>> mature) {
        return new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean accepts(ItemStackHandler stock, List<InputUse> used) {
                if (used.size() != 1 || used.getFirst().count() != 1) return false;
                var seed = stock.getStackInSlot(used.getFirst().slot());
                return seed.getCount() == 1 && valid.test(seed);
            }
            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory tanks) {
                return accepts(stock, used) ? mature.apply(stock.getStackInSlot(used.getFirst().slot()).copy()) : Optional.empty();
            }
        };
    }

    private static int remainingTicks(int maximum, int stage) {
        return Math.max(1, (maximum - Math.clamp(stage, 0, maximum)) * STAGE_TICKS);
    }

    private static void crystallization(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeTypesAS.LUMEN_CRYSTALLIZATION_TYPE.get())) {
            var source = holder.value();
            if (source.getClass() != LumenCrystallizationRecipe.class || source.getInput().isEmpty()
                    || source.getLumenConsumedPerOperation() <= 0 || source.getLumenConsumedPerOperation() > UniversalMagicResources.MAGIC_CAPACITY) continue;
            float shatter = source.getCatalystShatterMultiplier();
            if (!Float.isFinite(shatter) || shatter < 0) continue;
            var lumen = LumenComponent.of(source.getLumenToCrystallize());
            if (lumen.isEmpty()) continue;
            var crystal = ItemsAS.LUMEN_CRYSTAL.toStack();
            crystal.set(DataComponentsAS.LUMEN, lumen.get());
            var raw = source.getInput();
            var examples = raw.getItems();
            boolean reusable = shatter == 0 && examples.length > 0 && Arrays.stream(examples)
                    .allMatch(stack -> stack.is(ItemsAS.LUMEN_CRYSTAL) && lumen.get().equals(stack.get(DataComponentsAS.LUMEN)));
            var need = new UniversalProcessRecipe.Need(raw, 1);
            var recipe = new UniversalProcessRecipe(CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    reusable ? List.of() : List.of(need), reusable ? List.of(need) : List.of(), List.of(starlight(4, true)),
                    crystal, FluidStack.EMPTY, STAGE_TICKS, source.getLumenConsumedPerOperation(), false);
            if (shatter > 0) {
                // Old formation first tested for shatter, then growth. Condition one prepaid cycle on either event.
                double lossPerTick = 1D / Math.max(1D, Math.ceil(1200D / shatter));
                double growthPerTick = (1D - lossPerTick) / 1200D;
                recipe = recipe.resolvingWith((server, stock, used, media, tanks) ->
                        UniversalPaidOutcome.pack(server.random.nextDouble() * (lossPerTick + growthPerTick) < lossPerTick
                                ? List.of() : List.of(crystal), STAGE_TICKS, List.of()));
            }
            out.add(new RecipeHolder<>(holder.id(), recipe));
        }
    }

    private static UniversalProcessRecipe.Liquid starlight(int amount, boolean used) {
        return new UniversalProcessRecipe.Liquid(FluidsAS.LIQUID_STARLIGHT.stack(amount), used ? 10_000 : 0);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("mekanism_magic", "astral_cultivation/" + name);
    }
}
