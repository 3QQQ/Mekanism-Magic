package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputSetBlock;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputUpdateResearchTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** An altar item replaces the original placed altar during an audited native rank upgrade. */
final class UniversalAstralAltarUpgrades {
    private UniversalAstralAltarUpgrades() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var altars = List.of(BlocksAS.ALTAR_ILLUMINATION.get(), BlocksAS.ALTAR_RESONANCE.get(),
                BlocksAS.ALTAR_LUMINANCE.get(), BlocksAS.ALTAR_RADIANCE.get());
        var stages = List.of("resonance", "luminance", "radiance");
        for (int rank = 0; rank < stages.size(); rank++) {
            String next = stages.get(rank);
            var nativeId = ResourceLocation.fromNamespaceAndPath("astralsorcery", "altar/altar_" + next);
            var holder = level.getRecipeManager().byKey(nativeId).orElse(null);
            if (holder == null || !(holder.value() instanceof AltarRecipe recipe)
                    || recipe.getClass() != AltarRecipe.class || recipe.getRequiredType().ordinal() != rank) continue;
            var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "astral_altar_upgrade/" + next);
            project(out, id, recipe, altars.get(rank), altars.get(rank + 1));
        }
    }

    private static void project(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id, AltarRecipe nativeRecipe,
            Block previous, Block upgraded) {
        var operations = nativeRecipe.getOutputModifiers();
        if (operations.size() != 2
                || operations.stream().filter(op -> op.getClass() == AltarOutputUpdateResearchTier.class).count() != 1) return;
        var swap = operations.stream().filter(op -> op.getClass() == AltarOutputSetBlock.class)
                .map(AltarOutputSetBlock.class::cast).findFirst().orElse(null);
        var result = new ItemStack(upgraded);
        if (swap == null || swap.getBlockStates().size() != 1
                || swap.getBlockStates().getFirst().data() != upgraded.defaultBlockState()
                || swap.getBlockStates().getFirst().getWeight().asInt() <= 0 || nativeRecipe.getOutputs().size() != 1
                || !ItemStack.matches(nativeRecipe.getOutputs().getFirst(), result)) return;

        var roles = new ArrayList<Ingredient>();
        roles.add(DataComponentIngredient.of(true, new ItemStack(previous)));
        var liquids = new ArrayList<>(nativeRecipe.getRequiredFluid());
        if (!UniversalAstralAltar.collectGrid(nativeRecipe.getGrid().getInputs(), roles, liquids)
                || !UniversalAstralAltar.collectGrid(nativeRecipe.getGrid().getRelayInputs(), roles, liquids)) return;
        for (var extra : nativeRecipe.getRequiredAdditionalInputs()) {
            if (extra.count() <= 0 || extra.count() > 64 || extra.ingredient().isEmpty()
                    || NativeProcessProjection.returnsCraftingRemainders(extra.ingredient())) return;
            roles.addAll(Collections.nCopies(extra.count(), extra.ingredient()));
        }
        var items = NativeProcessProjection.counted(roles);
        var fluids = UniversalAstralAltar.fluidRequirements(liquids);
        long magic = nativeRecipe.getRequiredLumen().stream().mapToLong(cost -> cost.getAmount()).sum();
        int ticks = nativeRecipe.getDuration();
        if (fluids == null || items.isEmpty() || items.size() > RITUAL.stockSize()
                || magic > UniversalMagicResources.MAGIC_CAPACITY || ticks <= 0 || ticks > NativeProcessProjection.MAX_DURATION) return;

        var focus = nativeRecipe.getFocusConstellation();
        var beams = nativeRecipe.getRequiredStarlight();
        // In this upgrade family a real configured focus can supply the one required constellation.
        if (beams.size() > 1 || !beams.isEmpty() && focus.filter(beams::contains).isEmpty()) return;
        if (focus.isEmpty()) {
            NativeProcessProjection.add(out, id, RITUAL, items, List.of(), fluids, result, ticks,
                    (int) Math.max(1, magic), nativeRecipe.isOnlyNight());
            return;
        }
        var options = Arrays.stream(Ingredient.of(TagsAS.Items.FUNCTIONAL_ALTAR_CONSTELLATION_ITEM).getItems())
                .filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).distinct().toArray(ItemLike[]::new);
        if (options.length == 0) return;
        var crystal = DataComponentIngredient.of(false, DataComponentsAS.ATTUNED_CONSTELLATION.get(),
                new AttunedConstellationComponent(focus.get()), options);
        var source = beams.isEmpty() ? Ingredient.EMPTY : UniversalAstralFocal.focusIngredient(focus, true);
        if (!beams.isEmpty() && source.isEmpty()) return;
        var media = new ArrayList<UniversalProcessRecipe.Need>();
        media.add(new UniversalProcessRecipe.Need(crystal, 1));
        if (!source.isEmpty()) media.add(new UniversalProcessRecipe.Need(source, 1));
        float shatter = nativeRecipe.getBaseFocusShatterChance();
        if (!Float.isFinite(shatter) || shatter < 0 || shatter > 1) return;
        var recipe = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH, items, media, fluids, result,
                FluidStack.EMPTY, ticks, (int) Math.max(1, magic), nativeRecipe.isOnlyNight());
        out.add(new RecipeHolder<>(id, recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean hasFixedPrimaryResult() { return true; }
            @Override public boolean supportsFixedPattern() { return shatter == 0 || shatter == 1; }

            private int shatterCrystal(ItemStackHandler stock, Map<Integer, Integer> held) {
                int slot = held.keySet().stream().filter(i -> crystal.test(stock.getStackInSlot(i))).findFirst().orElse(-1);
                if (slot < 0 || source.isEmpty()) return slot;
                boolean hasFocus = held.keySet().stream().filter(i -> i != slot).map(stock::getStackInSlot)
                        .anyMatch(stack -> source.test(stack) && !stack.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                                CrystalAttributesComponent.defaultEmpty()).isEmpty());
                return hasFocus ? slot : -1;
            }

            @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                    java.util.function.Supplier<Optional<Map<Integer, Integer>>> reserve) {
                return reserve.get().filter(held -> shatterCrystal(stock, held) >= 0).isPresent();
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> consumed, Map<Integer, Integer> held, UniversalFluidInventory tanks) {
                int slot = shatterCrystal(stock, held);
                if (slot < 0) return Optional.empty();
                var changes = new ArrayList<UniversalPaidOutcome.MediaChange>();
                if (shatter > 0 && server.random.nextFloat() < shatter) {
                    changes.add(new UniversalPaidOutcome.MediaChange(slot, stock.getStackInSlot(slot), ItemStack.EMPTY));
                }
                return Optional.of(new UniversalPaidOutcome(result, ItemStack.EMPTY, ticks, changes));
            }
        })));
    }


}
