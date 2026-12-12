package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanus261Bridge;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog.FireType;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenRecipeDisplayCatalog;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Native Clibano definitions, with separately lockable paid fire branches. */
final class UniversalClibanoProcesses {
    private static final String PREFIX = "clibano_fire/";

    private UniversalClibanoProcesses() { }

    static ResourceLocation branchId(ResourceLocation nativeId, FireType fire) {
        return fire == FireType.FIRE ? nativeId : ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                PREFIX + fire.name().toLowerCase(Locale.ROOT) + "/" + nativeId.getNamespace() + "/" + nativeId.getPath());
    }

    static boolean nativeRecipe(Level level, ResourceLocation id) {
        return !ForbiddenArcanus261Bridge.clibanoIngredients(level.getRecipeManager(), id).isEmpty();
    }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var nativeDisplays = ForbiddenRecipeDisplayCatalog.read(level.getRecipeManager(), level.registryAccess());
        for (var entry : nativeDisplays.clibano()) {
            var view = entry.recipe();
            int inputs = view.doubleInput() ? 2 : 1;
            var nativeIngredients = ForbiddenArcanus261Bridge.clibanoIngredients(level.getRecipeManager(), view.id());
            if (nativeIngredients.size() != inputs || view.output().isEmpty()
                    || nativeIngredients.stream().anyMatch(Ingredient::isEmpty)) continue;
            var items = nativeIngredients.stream().map(item -> new UniversalProcessRecipe.Need(item, 1)).toList();
            var profile = view.doubleInput() ? UniversalMachineProfile.ASSEMBLY : UniversalMachineProfile.CONVERSION;
            var enhancer = enhancerIngredient(entry.enhancerExamples());
            if (view.requiredEnhancer().isPresent() && enhancer.isEmpty()) continue;
            if (!Float.isFinite(view.experience()) || view.experience() < 0) continue;
            double experience = Double.parseDouble(Float.toString(view.experience()));
            for (FireType fire : FireType.values()) {
                if (!ForbiddenArcanus261Bridge.isFireSufficient(fire, view.requiredFire())) continue;
                var media = new ArrayList<UniversalProcessRecipe.Need>();
                if (fire != FireType.FIRE) {
                    var flames = Ingredient.of(entry.fireMedia().getOrDefault(fire, List.of()).stream());
                    if (flames.isEmpty()) continue;
                    media.add(new UniversalProcessRecipe.Need(flames, 1));
                }
                if (!enhancer.isEmpty()) media.add(new UniversalProcessRecipe.Need(enhancer, 1));
                int ticks = view.cookingTimes().forFire(fire);
                if (ticks <= 0 || ticks > NativeProcessProjection.MAX_DURATION) continue;
                var recipe = new UniversalProcessRecipe(profile, UniversalProcessRecipe.DEFAULT_BRANCH, items, media, List.of(),
                        view.output(), FluidStack.EMPTY, ticks, fire == FireType.FIRE ? 0 : 1, false);
                if (fire != FireType.FIRE || experience > 0) {
                    boolean exactFire = fire != FireType.FIRE && experience == 0
                            && (entry.residue().isEmpty() || view.residue().filter(residue -> residue.chance() > 0).isEmpty());
                    var declaration = recipe;
                    recipe = recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                        @Override public boolean hasFixedPrimaryResult() { return true; }
                        @Override public boolean supportsFixedPattern() { return fire == FireType.FIRE; }
                        @Override public boolean supportsComponentPattern() { return exactFire; }
                        @Override public boolean patternRequiresFocus() { return false; }
                        @Override public boolean patternUsesInstalledMedia() { return exactFire; }
                        @Override public boolean patternRequiresRecipeLock() { return exactFire; }

                        private Optional<ItemStack> fireProduct(Level world, ItemStackHandler stock, List<InputUse> used,
                                Map<Integer, Integer> reserved) {
                            var materials = new ArrayList<ItemStack>(inputs);
                            for (var use : used) for (int i = 0; i < use.count(); i++)
                                materials.add(stock.getStackInSlot(use.slot()).copyWithCount(1));
                            if (materials.size() != inputs || reserved.keySet().stream().map(stock::getStackInSlot)
                                    .noneMatch(stack -> ForbiddenArcanus261Bridge.fireType(stack) == fire)) return Optional.empty();
                            var actualEnhancer = reserved.keySet().stream().map(stock::getStackInSlot).filter(enhancer::test)
                                    .findFirst().orElse(ItemStack.EMPTY);
                            var first = materials.getFirst();
                            var second = inputs == 2 ? materials.getLast() : ItemStack.EMPTY;
                            var output = ForbiddenArcanus261Bridge.previewClibano(world.getRecipeManager(), world.registryAccess(),
                                    world, view.id(), first, second, fire, actualEnhancer);
                            if (output.isEmpty() && inputs == 2) {
                                output = ForbiddenArcanus261Bridge.previewClibano(world.getRecipeManager(), world.registryAccess(),
                                        world, view.id(), second, first, fire, actualEnhancer);
                            }
                            return output;
                        }

                        @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> used, ItemStack declared) {
                            return exactFire ? declaration.reserveMedia(stock, ignored -> 0)
                                    .flatMap(held -> fireProduct(level, stock, used, held)).orElse(declared) : declared;
                        }

                        @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                                List<InputUse> used) {
                            if (!exactFire) return Optional.empty();
                            return declaration.reserveMedia(stock, ignored -> 0).flatMap(held -> fireProduct(server, stock, used, held))
                                    .map(output -> new UniversalPaidOutcome(output, ItemStack.EMPTY, ticks, List.of()));
                        }

                        @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                                List<InputUse> used, Map<Integer, Integer> reserved, UniversalFluidInventory tanks) {
                            if (fire == FireType.FIRE) {
                                return Optional.of(new UniversalPaidOutcome(view.output(), ItemStack.EMPTY, ticks, List.of(),
                                        null, List.of(), experience));
                            }
                            var output = fireProduct(server, stock, used, reserved);
                            if (output.isEmpty()) return Optional.empty();
                            var rolled = entry.residue().filter(residue -> residue.requiredAmount() > 0 && !residue.output().isEmpty()
                                    && view.residue().filter(chance -> server.random.nextDouble() < chance.chance()).isPresent())
                                    .map(residue -> new UniversalProcessResidues.Credit(residue.id(), residue.requiredAmount(), residue.output()));
                            return Optional.of(new UniversalPaidOutcome(output.get(), ItemStack.EMPTY, ticks, List.of(),
                                    rolled.orElse(null), List.of(), experience));
                        }
                    });
                }
                out.add(new RecipeHolder<>(branchId(view.id(), fire), recipe));
            }
        }
    }

    private static Ingredient enhancerIngredient(List<ItemStack> examples) {
        var variants = examples.stream().map(stack -> DataComponentIngredient.of(false, stack)).toArray(Ingredient[]::new);
        if (variants.length == 0) return Ingredient.EMPTY;
        return variants.length == 1 ? variants[0] : CompoundIngredient.of(variants);
    }

    /** Existing explicit locks/orders select the exact branch. Otherwise the hottest ready fire wins per definition. */
    static void preferInstalledFire(List<MachineRecipeResult> choices, ResourceLocation explicit) {
        if (explicit != null) return;
        var highest = new HashMap<ResourceLocation, Integer>();
        for (var choice : choices) {
            var branch = advanced(choice.id());
            if (branch != null) highest.merge(branch.original(), branch.fire(), Math::max);
        }
        if (highest.isEmpty()) return;
        choices.removeIf(choice -> {
            var branch = advanced(choice.id());
            return branch == null ? highest.containsKey(choice.id()) : branch.fire() < highest.get(branch.original());
        });
    }

    private static FireBranch advanced(ResourceLocation id) {
        if (!id.getNamespace().equals("mekanism_magic") || !id.getPath().startsWith(PREFIX)) return null;
        var segments = id.getPath().substring(PREFIX.length()).split("/", 3);
        if (segments.length != 3) return null;
        int rank = switch (segments[0]) {
            case "soul_fire" -> FireType.SOUL_FIRE.ordinal();
            case "enchanted_fire" -> FireType.ENCHANTED_FIRE.ordinal();
            default -> 0;
        };
        var original = ResourceLocation.tryBuild(segments[1], segments[2]);
        return original == null || rank == 0 ? null : new FireBranch(original, rank);
    }

    private record FireBranch(ResourceLocation original, int fire) { }
}
