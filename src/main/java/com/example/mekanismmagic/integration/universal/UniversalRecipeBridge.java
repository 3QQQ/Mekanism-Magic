package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.CONTEXT_SLOT;
import static com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.FUEL_SLOT;

/** Routes each machine profile to its optional native recipe adapters. */
public final class UniversalRecipeBridge {
    public static final ResourceLocation SOURCE_RESOURCE =
            UniversalMagicResources.SOURCE;

    private UniversalRecipeBridge() {
    }

    static List<MachineRecipeResult> findMachineRecipes(Level level, ItemStackHandler inventory,
                                                        UniversalMachineProfile profile, long spiritSeed,
                                                        int forgeTier,
                                                        boolean simulateEnvironment) {
        if (level == null || level.isClientSide()) return List.of();
        if (profile == UniversalMachineProfile.MATRIX) {
            if (!inventory.getStackInSlot(NativeMagicMachineBlockEntity.RITUAL_SLOT).isEmpty()) {
                return findRecipe(level, inventory, profile).stream().toList();
            }
            List<MachineRecipeResult> matrix = new ArrayList<>();
            for (var role : List.of(UniversalMachineProfile.CONVERSION, UniversalMachineProfile.ASSEMBLY)) {
                if (emptyFrom(inventory, role.inputCount(), profile.inputCount())) {
                    matrix.addAll(findMachineRecipes(level, inventory, role, spiritSeed, forgeTier, false));
                }
            }
            return UniversalRecipeSelection.distinct(matrix);
        }
        boolean occultism = ModCompatibility.occultismLoaded();
        boolean nature = ModCompatibility.naturesAuraLoaded();
        boolean ars = ModCompatibility.arsNouveauMachineContentEnabled();
        boolean forbidden = ModCompatibility.forbiddenArcanusIntegrationEnabled();
        boolean context = !inventory.getStackInSlot(CONTEXT_SLOT).isEmpty();
        boolean auxiliary = !inventory.getStackInSlot(FUEL_SLOT).isEmpty();
        boolean markedArs = ars && UniversalArsAdapter.hasPatternRequest(inventory, profile.inputCount());
        boolean markedNature = nature && UniversalNatureAdapter.hasPatternRequest(inventory, profile.inputCount());
        if (markedArs || markedNature) {
            return context || auxiliary ? List.of() : findRecipe(level, inventory, profile).stream().toList();
        }

        List<MachineRecipeResult> choices = new ArrayList<>();
        if (profile == UniversalMachineProfile.RITUAL) {
            boolean selector = !inventory.getStackInSlot(NativeMagicMachineBlockEntity.RITUAL_SLOT).isEmpty();
            if (occultism && (selector || simulateEnvironment)) {
                choices.addAll(UniversalOccultismAdapter.ritualChoices(level, inventory, selector));
            }
            if (selector) return UniversalRecipeSelection.distinct(choices);
            boolean activation = !inventory.getStackInSlot(NativeMagicMachineBlockEntity.ACTIVATION_SLOT).isEmpty();
            if (!activation && !auxiliary) {
                if (occultism && UniversalOccultismAdapter.hasChalk(inventory)) {
                    UniversalOccultismAdapter.findMiniRitual(level, inventory).ifPresent(choices::add);
                }
                if (nature && !context) {
                    choices.addAll(UniversalNatureAdapter.treeRituals(level, inventory));
                    choices.addAll(UniversalNatureAdapter.findAnimalRituals(level, inventory));
                }
            }
        } else if (profile == UniversalMachineProfile.CONVERSION) {
            if (occultism && UniversalOccultismAdapter.hasSpirit(inventory)) {
                return UniversalOccultismAdapter.findSpirit(level, inventory, spiritSeed).stream().toList();
            }
            if (nature && !auxiliary) choices.addAll(UniversalNatureAdapter.offerings(level, inventory));
            if (nature && !context && !auxiliary) {
                var conversions = UniversalNatureAdapter.conversions(level, inventory);
                var qualified = conversions.stream().filter(UniversalNatureAdapter.Conversion::requiresCatalyst)
                        .map(UniversalNatureAdapter.Conversion::recipe).toList();
                if (!qualified.isEmpty()) return UniversalRecipeSelection.distinct(qualified);
                conversions.forEach(option -> choices.add(option.recipe()));
            }
            if (ars && !context && !auxiliary) choices.addAll(UniversalArsAdapter.conversions(level, inventory));
            if (forbidden) choices.addAll(UniversalForbiddenAdapter.choices(level, inventory, false, forgeTier));
        } else {
            if (ars && !context && !auxiliary) {
                var retained = UniversalArsAdapter.findRetainedIdentifier(level, inventory);
                if (retained.isPresent()) return retained.stream().toList();
                var engraving = UniversalArsAdapter.findIdentifierAssembly(level, inventory);
                choices.addAll(UniversalArsAdapter.assemblies(level, inventory));
                engraving.ifPresent(choices::add);
            }
            if (forbidden) choices.addAll(UniversalForbiddenAdapter.choices(level, inventory, true, forgeTier));
        }
        return UniversalRecipeSelection.distinct(choices);
    }

    public static Optional<MachineRecipeResult> findRecipe(Level level, ItemStackHandler inventory) {
        return findRecipe(level, inventory, UniversalMachineProfile.CONVERSION);
    }

    public static Optional<MachineRecipeResult> findRecipe(
            Level level, ItemStackHandler inventory, UniversalMachineProfile profile) {
        if (level == null || level.isClientSide()) return Optional.empty();
        boolean arsEnabled = ModCompatibility.arsNouveauMachineContentEnabled();
        boolean natureEnabled = ModCompatibility.naturesAuraLoaded();
        boolean markedArs = arsEnabled && UniversalArsAdapter.hasPatternRequest(inventory, profile.inputCount());
        boolean markedNature = natureEnabled && UniversalNatureAdapter.hasPatternRequest(inventory, profile.inputCount());
        if (profile == UniversalMachineProfile.RITUAL || profile == UniversalMachineProfile.MATRIX
                && !inventory.getStackInSlot(NativeMagicMachineBlockEntity.RITUAL_SLOT).isEmpty()) {
            return markedArs || markedNature ? Optional.empty() : findRitual(level, inventory);
        }

        boolean matrix = profile == UniversalMachineProfile.MATRIX;
        boolean assembly = profile == UniversalMachineProfile.ASSEMBLY
                || matrix && emptyFrom(inventory, 9, profile.inputCount());
        boolean conversion = profile == UniversalMachineProfile.CONVERSION
                || matrix && emptyFrom(inventory, 2, profile.inputCount());

        if (markedNature) {
            // Exact receipts belong only to their marked native family.
            return markedArs || !conversion ? Optional.empty()
                    : UniversalNatureAdapter.findConversion(level, inventory).map(UniversalNatureAdapter.Conversion::recipe);
        }
        if (arsEnabled && assembly) {
            var recipe = UniversalArsAdapter.findAssembly(level, inventory);
            if (recipe.isPresent()) return recipe;
        }
        if (markedArs) {
            return conversion ? UniversalArsAdapter.findConversion(level, inventory) : Optional.empty();
        }
        boolean forbiddenEnabled = ModCompatibility.forbiddenArcanusIntegrationEnabled();
        if (forbiddenEnabled && assembly) {
            var recipe = UniversalForbiddenAdapter.findAssembly(level, inventory);
            if (recipe.isPresent()) return recipe;
        }
        if (!conversion) return Optional.empty();
        Optional<UniversalNatureAdapter.Conversion> nature = natureEnabled
                ? UniversalNatureAdapter.findConversion(level, inventory) : Optional.empty();
        // A placed altar catalyst identifies the intended recipe where Ars
        // also accepts the same unqualified reagent (for example amethyst).
        if (nature.isPresent() && nature.get().requiresCatalyst()) {
            return nature.map(UniversalNatureAdapter.Conversion::recipe);
        }
        if (arsEnabled) {
            var recipe = UniversalArsAdapter.findConversion(level, inventory);
            if (recipe.isPresent()) return recipe;
        }
        if (nature.isPresent()) return nature.map(UniversalNatureAdapter.Conversion::recipe);
        return forbiddenEnabled ? UniversalForbiddenAdapter.findConversion(level, inventory) : Optional.empty();
    }

    private static boolean emptyFrom(ItemStackHandler inventory, int start, int end) {
        for (int slot = start; slot < end; slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) return false;
        }
        return true;
    }

    private static Optional<MachineRecipeResult> findRitual(Level level, ItemStackHandler inventory) {
        if (!ModCompatibility.occultismLoaded()) return Optional.empty();
        return OccultismRecipeBridge.findStaticItemRitual(level, inventory,
                inventory.getStackInSlot(NativeMagicMachineBlockEntity.RITUAL_SLOT),
                inventory.getStackInSlot(NativeMagicMachineBlockEntity.ACTIVATION_SLOT));
    }

    public static boolean isRitualSelector(ItemStack stack) {
        return ModCompatibility.occultismLoaded() && OccultismRecipeBridge.isRitualSelector(stack);
    }

    public static boolean isActivationItem(ItemStack stack) {
        return ModCompatibility.occultismLoaded() && OccultismRecipeBridge.isActivationItem(stack);
    }

    /** Recognizable setup items may be fed through the same slots as ordinary materials. */
    static int retainedRole(Level level, UniversalMachineProfile profile, ItemStack stack,
                            boolean contextEmpty, boolean extraEmpty) {
        if (ModCompatibility.occultismLoaded()) {
            if (profile.hasRitualSlots() && isRitualSelector(stack)) return NativeMagicMachineBlockEntity.RITUAL_SLOT;
            if (contextEmpty && (profile == UniversalMachineProfile.RITUAL && OccultismRecipeBridge.isDictionaryOfSpirits(stack)
                    || profile == UniversalMachineProfile.CONVERSION && OccultismRecipeBridge.isSpiritSource(stack))) return CONTEXT_SLOT;
        }
        if ((profile == UniversalMachineProfile.CONVERSION || profile == UniversalMachineProfile.ASSEMBLY)
                && ModCompatibility.forbiddenArcanusIntegrationEnabled() && UniversalForbiddenAdapter.isEnhancer(level, stack)) {
            if (contextEmpty) return CONTEXT_SLOT;
            if (profile == UniversalMachineProfile.ASSEMBLY && extraEmpty) return FUEL_SLOT;
        }
        return -1;
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (ModCompatibility.arsNouveauMachineContentEnabled()) {
            UniversalArsAdapter.registerCapabilities(event);
        }
        if (ModCompatibility.naturesAuraLoaded()) {
            UniversalNatureAdapter.registerCapabilities(event);
        }
        if (ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            UniversalForbiddenAdapter.registerCapabilities(event);
        }
    }
}
