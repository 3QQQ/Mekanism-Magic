package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralChiselingExecution;
import com.example.mekanismmagic.integration.astralsorcery.AstralChiselingExecution.Mode;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputEngraveLumen;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputGrowSize;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputMergeCrystal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.ASSEMBLY;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.CONVERSION;

/** Component-bearing transformations. The result is rolled once, at payment. */
final class UniversalAstralItemProcesses {
    private UniversalAstralItemProcesses() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        out.add(chisel("starmetal", Mode.STARMETAL, Ingredient.of(ItemsAS.STARMETAL_INGOT.get()), ItemsAS.STARDUST.toStack()));
        out.add(chisel("crystal", Mode.CRYSTAL, Ingredient.of(ItemsAS.ROCK_CRYSTAL.get(), ItemsAS.CELESTIAL_CRYSTAL.get(),
                ItemsAS.ATTUNED_ROCK_CRYSTAL.get(), ItemsAS.ATTUNED_CELESTIAL_CRYSTAL.get()), ItemsAS.ROCK_CRYSTAL.toStack()));
        out.add(chisel("artifact", Mode.ARTIFACT, Ingredient.of(ItemsAS.ARTIFACT.get()), ItemsAS.ARTIFACT_SHARD.toStack()));
        immersion(level, out);
    }

    private static RecipeHolder<UniversalProcessRecipe> chisel(String branch, Mode mode, Ingredient input, ItemStack preview) {
        int ticks = AstralChiselingExecution.STROKE_TICKS;
        var recipe = new UniversalProcessRecipe(CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                List.of(new UniversalProcessRecipe.Need(input, 1)),
                List.of(new UniversalProcessRecipe.Need(Ingredient.of(ItemsAS.CHISEL.get()), 1)),
                List.of(), preview, FluidStack.EMPTY, ticks, 1, false, ItemStack.EMPTY);
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("mekanism_magic", "chisel/" + branch),
                recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                    @Override public boolean accepts(ItemStackHandler stock, List<InputUse> used) {
                        return used.size() == 1 && AstralChiselingExecution.mode(stock.getStackInSlot(used.getFirst().slot())) == mode;
                    }

                    @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel level, ItemStackHandler stock,
                            List<InputUse> used, Map<Integer, Integer> media, UniversalFluidInventory tanks) {
                        if (!accepts(stock, used) || media.size() != 1) return Optional.empty();
                        int slot = media.keySet().iterator().next();
                        var tool = stock.getStackInSlot(slot);
                        if (tool.getCount() != 1 || !tool.isDamageableItem() || tool.getDamageValue() >= tool.getMaxDamage()) {
                            return Optional.empty();
                        }
                        var material = stock.getStackInSlot(used.getFirst().slot()).copyWithCount(1);
                        var result = AstralChiselingExecution.plan(level.registryAccess(), material, tool.copy(), level.random);
                        var products = new ArrayList<>(result.outputs());
                        products.add(result.remaining());
                        var after = tool.copy();
                        if (result.toolDamage() > 0) {
                            after.hurtAndBreak(result.toolDamage(), level, (ServerPlayer) null, ignored -> {});
                        }
                        return UniversalPaidOutcome.pack(products, ticks,
                                List.of(new UniversalPaidOutcome.MediaChange(slot, tool, after)));
                    }
                }));
    }

    private static void immersion(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var manager = level.getRecipeManager();
        var unknown = manager.getAllRecipesFor(RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get()).stream()
                .filter(holder -> !AstralImmersionRecipeBridge.supported(holder.value())).toList();
        for (var holder : AstralImmersionRecipeBridge.scan(manager)) {
            var nativeRecipe = holder.value();
            var modifier = nativeRecipe.getOutputModifiers().getFirst();
            boolean merge = modifier instanceof LiquidStarlightOutputMergeCrystal;
            boolean engrave = modifier instanceof LiquidStarlightOutputEngraveLumen;
            if (!merge && !engrave && !(modifier instanceof LiquidStarlightOutputGrowSize)) continue;
            var extras = nativeRecipe.getOtherInputs();
            if (nativeRecipe.getInput().count() != 1 || extras.size() != (engrave ? 2 : merge ? 1 : 0)
                    || extras.stream().anyMatch(extra -> extra.count() != 1)) continue;
            var lumen = extras.stream().map(part -> part.ingredient()).filter(ingredient -> {
                var examples = ingredient.getItems();
                return examples.length > 0 && Arrays.stream(examples).allMatch(stack -> stack.is(ItemsAS.LUMEN_CRYSTAL));
            }).toList();
            var materials = extras.stream().map(part -> part.ingredient())
                    .filter(ingredient -> !engrave || !lumen.contains(ingredient)).toList();
            if (engrave && (lumen.size() != 1 || materials.size() != 1
                    || materials.getFirst().isEmpty() || Arrays.stream(materials.getFirst().getItems())
                    .anyMatch(stack -> !stack.is(ItemsAS.RESONATING_GEM)))) continue;

            var input = nativeRecipe.getInput().ingredient();
            var preview = Arrays.stream(input.getItems()).filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
            long duration = 1L + nativeRecipe.getDuration() + nativeRecipe.getRandomAdditionalDuration();
            if (preview.isEmpty() || duration <= 0 || duration > NativeProcessProjection.MAX_DURATION) continue;
            var items = new ArrayList<UniversalProcessRecipe.Need>();
            items.add(new UniversalProcessRecipe.Need(input, 1));
            for (var ingredient : materials) items.add(new UniversalProcessRecipe.Need(ingredient, 1));
            var media = engrave ? List.of(new UniversalProcessRecipe.Need(lumen.getFirst(), 1)) : List.<UniversalProcessRecipe.Need>of();
            var fluid = new UniversalProcessRecipe.Liquid(FluidsAS.LIQUID_STARLIGHT.stack(AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB),
                    nativeRecipe.consumesLiquid() ? 10_000 : 0);
            var recipe = new UniversalProcessRecipe(merge || engrave ? ASSEMBLY : CONVERSION, UniversalProcessRecipe.DEFAULT_BRANCH,
                    items, media, List.of(fluid), preview.copyWithCount(1), FluidStack.EMPTY, (int) duration, 1, false, ItemStack.EMPTY);
            out.add(new RecipeHolder<>(holder.id(), recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                private List<ItemStack> paidItems(ItemStackHandler stock, List<InputUse> used) {
                    return used.stream().map(use -> stock.getStackInSlot(use.slot()).copyWithCount(use.count())).toList();
                }

                private boolean validPrimary(ItemStack stack) {
                    return workableCrystal(stack) && nativeRecipe.getInput().test(stack)
                            && unknown.stream().noneMatch(other -> other.value().getInput().test(stack));
                }

                @Override public boolean accepts(ItemStackHandler stock, List<InputUse> used) {
                    if (used.stream().map(use -> stock.getStackInSlot(use.slot()))
                            .anyMatch(stack -> stack.has(DataComponentsAS.CRYSTAL_ATTRIBUTES) && stack.getCount() != 1)) return false;
                    var paid = paidItems(stock, used);
                    if (paid.size() != items.size() || paid.stream().noneMatch(this::validPrimary)) return false;
                    return !merge || paid.stream().allMatch(UniversalAstralItemProcesses::workableCrystal);
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> used, Map<Integer, Integer> reserved, UniversalFluidInventory tanks) {
                    if (!accepts(stock, used) || reserved.size() != media.size()) return Optional.empty();
                    var paid = paidItems(stock, used);
                    if (paid.size() == 2 && !validPrimary(paid.getFirst())) paid = paid.reversed();
                    var nativeInputs = new ArrayList<>(paid);
                    if (engrave) {
                        int slot = reserved.keySet().iterator().next();
                        nativeInputs.add(stock.getStackInSlot(slot).copyWithCount(reserved.get(slot)));
                    }
                    var match = AstralImmersionRecipeBridge.allocate(holder, nativeInputs);
                    if (match.isEmpty() && merge && validPrimary(paid.getLast())) {
                        nativeInputs = new ArrayList<>(paid.reversed());
                        match = AstralImmersionRecipeBridge.allocate(holder, nativeInputs);
                    }
                    if (match.isEmpty()) return Optional.empty();
                    int ticks = 1 + AstralImmersionRecipeBridge.nativeThreshold(nativeRecipe, server.random.nextLong());
                    var result = AstralImmersionExecution.resolve(match.get(), nativeInputs, server.random);
                    return UniversalPaidOutcome.pack(result.consumeItems() ? result.outputs() : paid, ticks, List.of());
                }
            })));
        }
    }

    static boolean workableCrystal(ItemStack stack) {
        var attrs = stack.get(DataComponentsAS.CRYSTAL_ATTRIBUTES);
        return stack.getCount() == 1 && attrs != null && attrs.getTotalTierCount() >= 0
                && attrs.getTotalTierCount() <= 4096 && attrs.getProperties().maxTierCount() <= 4096;
    }
}
