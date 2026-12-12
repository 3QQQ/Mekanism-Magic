package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceCapabilities;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenRecipeDisplayCatalog.RitualDisplay;
import com.example.mekanismmagic.integration.forbiddenarcanus.HephaestusForge261Bridge;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Role;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay.Slot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/** Reuses native forge qualification and payment calculations on owned snapshots. */
final class UniversalForbiddenForgeAdapter {
    private static final int MAX_TIER = 5;
    private static final int[] ENHANCER_SLOTS = {
            NativeMagicMachineBlockEntity.CONTAINMENT_SLOT, NativeMagicMachineBlockEntity.SACRIFICE_SLOT,
            UniversalMediaRef.FIRST_EXTRA, UniversalMediaRef.FIRST_EXTRA + 1
    };

    private UniversalForbiddenForgeAdapter() { }

    static Optional<MachineRecipeResult> findForge(ServerLevel level, ItemStackHandler inventory,
            int tier, List<ItemStack> installedEnhancers) {
        return forgeChoices(level, inventory, tier, installedEnhancers, 0).stream().findFirst();
    }

    static List<MachineRecipeResult> forgeChoices(ServerLevel level, ItemStackHandler inventory,
            int tier, List<ItemStack> installedEnhancers) {
        List<MachineRecipeResult> choices = new ArrayList<>();
        for (int slot = 0; slot <= HephaestusForge261Bridge.AUXILIARY_SLOTS; slot++) {
            choices.addAll(forgeChoices(level, inventory, tier, installedEnhancers, slot));
        }
        return choices;
    }

    static void appendOrderChoices(ServerLevel server, UniversalOrderHost host, ItemStackHandler stock,
            List<MachineRecipeResult> matches) {
        if (!(host instanceof NativeMagicMachineBlockEntity machine)) return;
        int tier;
        if (host instanceof UniversalFactoryBlockEntity factory) tier = factory.getForgeTier();
        else if (host instanceof UniversalMagicMachineBlockEntity single) tier = single.getForgeTier();
        else return;
        for (int slot : ENHANCER_SLOTS) {
            var medium = machine.getLogicalSlot(slot);
            if (medium != null) stock.setStackInSlot(slot, medium.getStack().copy());
        }
        matches.addAll(forgeChoices(server, stock, tier, installedEnhancers(server, stock)));
    }

    static boolean hasItemRitualShape(ServerLevel server, List<ItemStack> items, ItemStack output) {
        for (var stack : items) {
            if (!HephaestusForge261Bridge.isRitualMainInput(server.getServer(), stack)) continue;
            for (var entry : HephaestusForge261Bridge.itemRecipes(server.getServer())) {
                int tier = entry.view().tier();
                if (!validTier(tier)) continue;
                var preview = HephaestusForge261Bridge.previewRitual(server.registryAccess(), entry.id(), stack, tier);
                if (preview.isPresent() && ItemStack.isSameItem(preview.get(), output)) return true;
            }
        }
        return false;
    }

    private static List<MachineRecipeResult> forgeChoices(ServerLevel level, ItemStackHandler inventory,
            int tier, List<ItemStack> installedEnhancers, int mainSlot) {
        ItemStack main = inventory.getStackInSlot(mainSlot);
        if (main.isEmpty() || !validTier(tier) || installedEnhancers.size() > HephaestusForge261Bridge.ENHANCER_SLOTS
                || !HephaestusForge261Bridge.isRitualMainInput(level.getServer(), main)) return List.of();
        var slots = IntStream.rangeClosed(0, HephaestusForge261Bridge.AUXILIARY_SLOTS)
                .filter(slot -> slot != mainSlot).boxed().toList();
        List<ItemStack> auxiliary = slots.stream().map(inventory::getStackInSlot).toList();
        List<ItemStack> enhancers = new ArrayList<>(installedEnhancers);
        while (enhancers.size() < HephaestusForge261Bridge.ENHANCER_SLOTS) enhancers.add(ItemStack.EMPTY);
        return java.util.stream.Stream.concat(HephaestusForge261Bridge.itemRecipes(level.getServer()).stream(),
                        HephaestusForge261Bridge.upgradeRecipes(level.getServer()).stream())
                .map(view -> HephaestusForge261Bridge.select(level, view, main, auxiliary, tier, enhancers, false))
                .flatMap(Optional::stream)
                .filter(selection -> selection.upgradesForge()
                        ? selection.upgradeTier() == tier + 1 && validTier(selection.upgradeTier()) && selection.resultPreview().isEmpty()
                        : !selection.resultPreview().isEmpty())
                .map(selection -> new MachineRecipeResult(selection.id(), selection.resultPreview(), selection.view().duration(),
                        selection.inputs().stream().map(use -> new InputUse(use.slot() == 0 ? mainSlot : slots.get(use.slot() - 1),
                                use.count())).toList(), -1, -1, null, null, costs(selection.rawCosts())))
                .toList();
    }

    static List<ItemStack> installedEnhancers(Level level, ItemStackHandler inventory) {
        return IntStream.of(ENHANCER_SLOTS).mapToObj(inventory::getStackInSlot)
                .map(item -> UniversalForbiddenAdapter.isEnhancer(level, item) ? item.copyWithCount(1) : ItemStack.EMPTY).toList();
    }

    static boolean isForgeRecipe(Level level, ResourceLocation id) {
        if (!(level instanceof ServerLevel server)) return false;
        return HephaestusForge261Bridge.itemRecipes(server.getServer()).stream().anyMatch(recipe -> recipe.id().equals(id))
                || HephaestusForge261Bridge.upgradeRecipes(server.getServer()).stream().anyMatch(recipe -> recipe.id().equals(id));
    }

    static void reserveEnhancers(Level level, ResourceLocation id, ItemStackHandler stock, Map<Integer, Integer> media) {
        if (!isForgeRecipe(level, id)) return;
        for (int slot : ENHANCER_SLOTS) {
            if (UniversalForbiddenAdapter.isEnhancer(level, stock.getStackInSlot(slot))) media.put(slot, 1);
        }
    }

    private static boolean validTier(int tier) {
        return tier >= 1 && tier <= MAX_TIER;
    }

    static int targetTier(Level level, ResourceLocation id) {
        if (!(level instanceof ServerLevel server) || id == null) return 0;
        for (var recipe : HephaestusForge261Bridge.upgradeRecipes(server.getServer())) {
            if (recipe.id().equals(id) && recipe.upgradeTier() > 1 && validTier(recipe.upgradeTier())) {
                return recipe.upgradeTier();
            }
        }
        return 0;
    }

    private static Map<ResourceLocation, Integer> costs(int[] points) {
        Map<ResourceLocation, Integer> result = new LinkedHashMap<>();
        for (int channel = 0; channel < EssenceResources.CHANNELS; channel++) {
            if (points[channel] > 0) result.put(EssenceResources.IDS.get(channel), points[channel]);
        }
        return result;
    }

    static void addDisplayRecipes(List<RitualDisplay> entries, List<UniversalRecipeDisplay> recipes) {
        for (var entry : entries) {
            var requiredEnhancers = entry.enhancers();
            if (entry.examples().isEmpty() || requiredEnhancers.size() > ENHANCER_SLOTS.length) continue;
            List<Integer> tiers = entry.supportedTiers().stream().filter(UniversalForbiddenForgeAdapter::validTier)
                    .filter(tier -> requiredEnhancers.size() <= HephaestusForge261Bridge.allowedEnhancerCount(tier)).toList();
            if (tiers.isEmpty()) continue;
            var recipe = entry.recipe();
            // Keep the demonstrated native main input paired with its exact output.
            var example = entry.examples().getFirst();
            List<Slot> slots = new ArrayList<>();
            slots.add(new Slot(0, Role.CONSUMED, List.of(example.input())));
            for (var ingredient : recipe.inputs()) {
                List<ItemStack> variants = UniversalRecipeCatalog.limitExamples(ingredient.ingredient().examples());
                int limit = variants.stream().mapToInt(ItemStack::getMaxStackSize).min().orElse(1);
                for (int remaining = ingredient.amount(); remaining > 0 && slots.size() <= 8; remaining -= limit) {
                    int count = Math.min(remaining, limit);
                    slots.add(new Slot(slots.size(), Role.CONSUMED,
                            variants.stream().map(stack -> stack.copyWithCount(count)).toList()));
                }
            }
            for (int index = 0; index < requiredEnhancers.size(); index++) {
                slots.add(new Slot(ENHANCER_SLOTS[index], Role.RETAINED,
                        UniversalRecipeCatalog.limitExamples(requiredEnhancers.get(index))));
            }
            var essence = recipe.essences();
            recipes.add(new UniversalRecipeDisplay(recipe.id(), UniversalMachineProfile.ASSEMBLY, slots,
                    example.output(), recipe.duration(),
                    costs(new int[]{essence.aureal(), essence.souls(), essence.blood(), essence.experience()}), Map.of(),
                    false, tiers, entry.upgradeTier()));
        }
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(EssenceResourceCapabilities.ESSENCE,
                UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_TILE.get(),
                (tile, side) -> tile);
    }
}
