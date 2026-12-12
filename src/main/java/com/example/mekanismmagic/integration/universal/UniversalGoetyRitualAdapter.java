package com.example.mekanismmagic.integration.universal;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.goety.DarkRitualAutomationPolicy;
import com.example.mekanismmagic.integration.goety.DarkRitualEnvironment;
import com.example.mekanismmagic.integration.goety.DarkRitualExecution;
import com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge;
import com.example.mekanismmagic.integration.goety.DarkRitualStructureModules;
import com.example.mekanismmagic.integration.goety.GoetyRitualRelease;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.List;

import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.ASSEMBLY;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.RITUAL;

/** Native structure modules qualify item rituals resolved from owned activation materials. */
final class UniversalGoetyRitualAdapter {
    private UniversalGoetyRitualAdapter() { }

    static void addProcesses(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        for (var profile : DarkRitualStructureModules.Profile.values()) {
            if (!DarkRitualEnvironment.inventoryCraftProfile(profile)) continue;
            var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "dark_ritual_structure/" + profile.id());
            var materials = profile.costs().stream().map(cost -> new UniversalProcessRecipe.Need(cost.ingredient(), cost.amount())).toList();
            NativeProcessProjection.add(out, id, ASSEMBLY, materials, List.of(), List.of(),
                    DarkRitualStructureModules.create(profile), 20, 1);
        }
        for (var view : DarkRitualRecipeBridge.scan(level.getRecipeManager())) {
            if (!DarkRitualEnvironment.inventoryCraftProfile(view.profile())) continue;
            var recipe = view.recipe();
            boolean returnsContainers = recipe.getIngredients().stream().anyMatch(NativeProcessProjection::returnsCraftingRemainders);
            boolean crafting = DarkRitualAutomationPolicy.isItemCraft(view, level)
                    && (recipe.getResearch() == null || recipe.getResearch().isBlank());
            if (NativeProcessProjection.returnsCraftingRemainders(recipe.getActivationItem()) || returnsContainers && !crafting) continue;
            ItemStack result;
            if (crafting) result = recipe.getResultItem(level.registryAccess());
            else if (DarkRitualEnvironment.inventoryProfile(view.profile()) && GoetyRitualRelease.supports(view))
                result = GoetyRitualRelease.imprint(view);
            else continue;
            if (result.isEmpty() || result.getCount() > result.getMaxStackSize()) continue;

            var activation = recipe.getActivationItem();
            var fixedActivation = returnsContainers ? Ingredient.EMPTY
                    : NativeProcessProjection.strictVariants(activation, stack -> !needsOwnedActivation(stack));
            boolean dynamic = crafting && (returnsContainers
                    || Arrays.stream(activation.getItems()).anyMatch(UniversalGoetyRitualAdapter::needsOwnedActivation));
            if (fixedActivation.isEmpty() && !dynamic) continue;
            ItemStack module = DarkRitualStructureModules.create(view.profile());
            var matchingProfile = DataComponentIngredient.of(false, DataComponents.CUSTOM_DATA,
                    module.get(DataComponents.CUSTOM_DATA), module.getItem());
            var media = new ArrayList<UniversalProcessRecipe.Need>();
            media.add(new UniversalProcessRecipe.Need(matchingProfile, 1));
            if (view.profile() == DarkRitualStructureModules.Profile.MAGIC)
                media.add(new UniversalProcessRecipe.Need(Ingredient.of(ItemTags.LECTERN_BOOKS), 1));
            List<UniversalProcessRecipe.Liquid> liquid = switch (view.profile()) {
                case FORGE -> List.of(new UniversalProcessRecipe.Liquid(new FluidStack(Fluids.LAVA, 1000), 0));
                case DEEP -> List.of(new UniversalProcessRecipe.Liquid(new FluidStack(Fluids.WATER, 1000), 0));
                default -> List.of();
            };
            long seconds = recipe.getDuration();
            long ticks = Math.max(1L, seconds * 20);
            long magic = Math.max(1L, seconds * recipe.getSoulCost());
            if (ticks > NativeProcessProjection.MAX_DURATION || magic > UniversalMagicResources.MAGIC_CAPACITY) continue;
            boolean environment = DarkRitualEnvironment.requiresInventoryEnvironment(view.profile());
            if (!fixedActivation.isEmpty()) {
                var material = new ArrayList<>(recipe.getIngredients());
                material.addFirst(fixedActivation);
                NativeProcessProjection.add(out, view.id(), RITUAL, NativeProcessProjection.counted(material), media,
                        liquid, result, (int) ticks, (int) magic, environment);
            }
            if (!dynamic) continue;
            var roles = new ArrayList<>(recipe.getIngredients());
            roles.addFirst(activation);
            var needs = NativeProcessProjection.counted(roles);
            if (needs.isEmpty() || needs.size() > RITUAL.stockSize()) continue;
            var id = fixedActivation.isEmpty() ? view.id() : ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                    "goety_item_ritual/" + view.id().getNamespace() + "/" + view.id().getPath());
            var process = new UniversalProcessRecipe(RITUAL, UniversalProcessRecipe.DEFAULT_BRANCH, needs, media, liquid,
                    result, FluidStack.EMPTY, (int) ticks, (int) magic, environment);
            out.add(new RecipeHolder<>(id, process.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
                @Override public boolean supportsComponentPattern() { return true; }

                @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                        java.util.function.Supplier<Optional<Map<Integer, Integer>>> reserve) {
                    return reserve.get().isPresent();
                }

                private Optional<List<ItemStack>> actualIngredients(ItemStackHandler stock, List<InputUse> paid) {
                    return UniversalPaidIngredients.assign(stock, paid, roles)
                            .filter(items -> returnsContainers || needsOwnedActivation(items.getFirst()));
                }

                @Override public boolean accepts(ItemStackHandler stock, List<InputUse> paid) {
                    return actualIngredients(stock, paid).isPresent();
                }

                @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> paid) {
                    return actualIngredients(stock, paid).flatMap(items -> {
                        var product = DarkRitualExecution.itemResult(server, view, items.getFirst());
                        if (product.isEmpty()) return Optional.empty();
                        var outputs = new ArrayList<ItemStack>();
                        outputs.add(product);
                        for (int index = 1; index < items.size(); index++) outputs.add(items.get(index).getCraftingRemainingItem());
                        return UniversalPaidOutcome.pack(outputs, (int) ticks, List.of());
                    });
                }

                @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                        List<InputUse> paid, Map<Integer, Integer> held, UniversalFluidInventory tanks) {
                    return componentPatternProducts(server, stock, paid);
                }
            })));
        }
    }

    private static boolean needsOwnedActivation(ItemStack stack) {
        return stack.isDamageableItem() || stack.getItem() instanceof IWand;
    }
}
