package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
import com.sammy.malum.common.item.augment.AcceleratingInlayItem;
import com.sammy.malum.common.item.augment.BlazingDiodeItem;
import com.sammy.malum.common.item.augment.IntricateAssemblyItem;
import com.sammy.malum.common.item.augment.MendingDiffuserItem;
import com.sammy.malum.common.item.augment.PrismaticFocusLensItem;
import com.sammy.malum.common.item.augment.ShieldingApparatusItem;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeData;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeType;
import com.sammy.malum.registry.common.MalumDataMaps;
import com.sammy.malum.registry.common.item.MalumDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** A focusing job uses one real impetus and optionally an audited passive augment in another media slot. */
final class UniversalMalumFocusing {
    private static final Set<ArtificeAttributeType> PASSIVE = Set.of(
            ArtificeAttributeType.FOCUSING_SPEED, ArtificeAttributeType.INSTABILITY, ArtificeAttributeType.FORTUNE_CHANCE,
            ArtificeAttributeType.DAMAGE_ABSORPTION_CHANCE, ArtificeAttributeType.RESTORATION_CHANCE);

    private UniversalMalumFocusing() { }

    static void append(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var augments = Ingredient.of(BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(UniversalMalumFocusing::usableAugment));
        for (var view : SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess())) {
            var source = view.source();
            if (source.input.isEmpty() || source.spirits.isEmpty() || source.time > NativeProcessProjection.MAX_DURATION) continue;
            var items = source.spirits.stream().map(spirit -> new UniversalProcessRecipe.Need(
                    Ingredient.of(spirit.getItems().map(stack -> stack.copyWithCount(1))), spirit.count())).toList();
            if (items.stream().anyMatch(need -> need.ingredient().isEmpty() || need.count() > 64)) continue;
            add(out, view.id(), view, items, Ingredient.EMPTY);
            if (!augments.isEmpty()) {
                var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                        "malum_focusing/augmented/" + view.id().getNamespace() + "/" + view.id().getPath());
                add(out, id, view, items, augments);
            }
        }
    }

    private static void add(List<RecipeHolder<UniversalProcessRecipe>> out, ResourceLocation id,
            SpiritFocusingRecipeBridge.View view, List<UniversalProcessRecipe.Need> items, Ingredient augments) {
        var source = view.source();
        boolean augmented = !augments.isEmpty();
        var media = new ArrayList<UniversalProcessRecipe.Need>();
        media.add(new UniversalProcessRecipe.Need(source.input, 1));
        if (augmented) media.add(new UniversalProcessRecipe.Need(augments, 1));
        var recipe = new UniversalProcessRecipe(UniversalMachineProfile.ASSEMBLY, UniversalProcessRecipe.DEFAULT_BRANCH,
                items, media, List.of(), source.output, FluidStack.EMPTY, source.time, 1, false, ItemStack.EMPTY);
        out.add(new RecipeHolder<>(id, recipe.resolvingWith(new UniversalProcessRecipe.PaidResolver() {
            @Override public boolean supportsFixedPattern() { return !augmented; }
            @Override public boolean supportsComponentPattern() { return augmented; }
            @Override public boolean patternRequiresFocus() { return false; }
            @Override public boolean patternUsesInstalledMedia() { return augmented; }
            @Override public boolean patternRequiresRecipeLock() { return augmented; }
            @Override public boolean hasFixedPrimaryResult() { return !augmented; }

            @Override public boolean acceptsPatternMedia(ServerLevel server, ItemStackHandler stock,
                    Supplier<Optional<Map<Integer, Integer>>> reserve) {
                return recipe.matchItems(stock).flatMap(used -> reserve.get()
                        .flatMap(held -> impetusSlot(server, stock, used, held))).isPresent();
            }

            private Optional<Integer> impetusSlot(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used, Map<Integer, Integer> reserved) {
                if (reserved.size() != media.size()) return Optional.empty();
                var spirits = used.stream().map(use -> stock.getStackInSlot(use.slot()).copyWithCount(use.count())).toList();
                return reserved.keySet().stream().filter(slot -> {
                    var impetus = stock.getStackInSlot(slot);
                    return source.input.test(impetus)
                            && (source.durabilityCost == 0 || impetus.isDamageableItem()
                                && impetus.getDamageValue() < impetus.getMaxDamage())
                            && SpiritFocusingRecipeBridge.find(server, impetus, spirits).filter(winner -> winner.id().equals(view.id())).isPresent();
                }).findFirst();
            }

            private ItemStack forecast(ItemStackHandler stock, Map<Integer, Integer> held, int impetus) {
                var effects = effects(stock, held, impetus);
                if (effects == null) return ItemStack.EMPTY;
                float fortune = Math.max(0F, effects.fortuneChance.getValue(effects));
                if (!Float.isFinite(fortune)) return ItemStack.EMPTY;
                int limit = 2 * source.output.getMaxStackSize() / source.output.getCount();
                int guaranteed = (int) Math.min(limit, 1D + Math.floor(fortune));
                int maximum = (int) Math.min(limit, 1D + Math.ceil(fortune));
                return guaranteed == maximum ? source.output.copyWithCount(source.output.getCount() * guaranteed) : ItemStack.EMPTY;
            }

            @Override public ItemStack previewResult(ItemStackHandler stock, List<InputUse> used, ItemStack declared) {
                if (!augmented) return declared;
                var held = recipe.reserveMedia(stock, ignored -> 0).orElse(Map.of());
                for (int slot : held.keySet()) {
                    if (!source.input.test(stock.getStackInSlot(slot))) continue;
                    var predicted = forecast(stock, held, slot);
                    if (!predicted.isEmpty()) return predicted;
                }
                return declared;
            }

            @Override public Optional<UniversalPaidOutcome> componentPatternProducts(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used) {
                if (!augmented) return Optional.empty();
                var held = recipe.reserveMedia(stock, ignored -> 0).orElse(Map.of());
                return impetusSlot(server, stock, used, held)
                        .map(slot -> forecast(stock, held, slot)).filter(output -> !output.isEmpty())
                        .map(output -> new UniversalPaidOutcome(output, ItemStack.EMPTY, source.time, List.of()));
            }

            @Override public Optional<UniversalPaidOutcome> resolve(ServerLevel server, ItemStackHandler stock,
                    List<InputUse> used, Map<Integer, Integer> reserved, UniversalFluidInventory tanks) {
                var impetus = impetusSlot(server, stock, used, reserved);
                if (impetus.isEmpty()) return Optional.empty();
                int slot = impetus.get();
                var effects = augmented ? effects(stock, reserved, slot) : null;
                if (augmented && effects == null) return Optional.empty();
                return paidOutcome(server, view, slot, stock.getStackInSlot(slot), effects);
            }
        })));
    }

    private static ArtificeAttributeData effects(ItemStackHandler stock, Map<Integer, Integer> held, int impetus) {
        var augment = held.keySet().stream().filter(other -> other != impetus).findFirst()
                .map(stock::getStackInSlot).orElse(ItemStack.EMPTY);
        if (!usableAugment(augment)) return null;
        var effects = new ArtificeAttributeData();
        for (var modifier : augment.get(MalumDataComponents.ARTIFICE_AUGMENT).modifiers()) {
            if (PASSIVE.contains(modifier.attribute())) effects.applyModifier(modifier);
        }
        return effects;
    }

    private static Optional<UniversalPaidOutcome> paidOutcome(ServerLevel level, SpiritFocusingRecipeBridge.View view,
            int slot, ItemStack before, ArtificeAttributeData effects) {
        var source = view.source();
        var random = level.random;
        int damage = source.durabilityCost;
        int ticks = source.time;
        int copies = 1;
        if (effects != null) {
            float speed = effects.focusingSpeed.getValue(effects);
            ticks = Math.clamp((int) Math.ceil(ticks / Math.max(0.1F, speed)), 1, NativeProcessProjection.MAX_DURATION);
            float shield = effects.damageAbsorptionChance.getValue(effects);
            float instability = effects.instability.getValue(effects);
            if (damage > 0 && shield > 0 && random.nextFloat() < shield) {
                damage = 0;
            } else if (damage > 0 && instability > 0 && random.nextFloat() < instability) {
                damage = (int) Math.min(Integer.MAX_VALUE, Math.round(damage * 2D * Math.max(1F, instability)));
            }
            int maxCopies = 2 * source.output.getMaxStackSize() / source.output.getCount();
            for (float fortune = effects.fortuneChance.getValue(effects); fortune > 0 && copies < maxCopies; fortune--) {
                if (fortune >= 1 || random.nextFloat() < fortune) copies++;
            }
        }

        var after = before.copy();
        ItemStack[] fracture = {ItemStack.EMPTY};
        if (damage > 0) {
            after.hurtAndBreak(damage, level, (ServerPlayer) null, item -> {
                var variant = item.builtInRegistryHolder().getData(MalumDataMaps.FRACTURED_IMPETUS_VARIANT);
                if (variant != null) fracture[0] = variant.otherImpetus().value().getDefaultInstance();
            });
            if (!after.isEmpty() && effects != null) {
                for (float chance = effects.restorationChance.getValue(effects); chance > 0; chance--) {
                    if (chance >= 1 || random.nextFloat() < chance) {
                        after.setDamageValue((int) Math.max(0, after.getDamageValue() - after.getMaxDamage() * .01F));
                    }
                }
            }
        }
        var change = new UniversalPaidOutcome.MediaChange(slot, before, after.isEmpty() ? fracture[0] : after);
        var product = source.output.copyWithCount(copies * source.output.getCount());
        return Optional.of(new UniversalPaidOutcome(product, ItemStack.EMPTY, ticks, List.of(change)));
    }

    private static boolean usableAugment(ItemStack stack) {
        var item = stack.getItem();
        if (!(item instanceof AcceleratingInlayItem || item instanceof BlazingDiodeItem || item instanceof IntricateAssemblyItem
                || item instanceof MendingDiffuserItem || item instanceof PrismaticFocusLensItem || item instanceof ShieldingApparatusItem)) return false;
        var component = stack.get(MalumDataComponents.ARTIFICE_AUGMENT);
        return component != null && !component.isCoreAugment() && component.modifiers().size() <= 16
                && component.modifiers().stream().allMatch(modifier -> Float.isFinite(modifier.value()) && Math.abs(modifier.value()) <= 4)
                && component.modifiers().stream().anyMatch(modifier -> PASSIVE.contains(modifier.attribute()));
    }
}
