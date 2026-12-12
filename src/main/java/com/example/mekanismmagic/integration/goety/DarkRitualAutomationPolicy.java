package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.RitualRecipe;
import com.Polarice3.Goety.common.ritual.CraftItemRitual;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Set;

/** Pure recipe eligibility; the owning machine separately checks its authorized real operator and costs. */
public final class DarkRitualAutomationPolicy {
    private static final ResourceLocation CRAFT = ResourceLocation.fromNamespaceAndPath("goety", "craft");
    private static final Set<DarkRitualStructureModules.Profile> SAFE_PROFILES = Set.of(
            DarkRitualStructureModules.Profile.ANIMATION,
            DarkRitualStructureModules.Profile.FORGE,
            DarkRitualStructureModules.Profile.MAGIC,
            DarkRitualStructureModules.Profile.ADEPT_NETHER,
            DarkRitualStructureModules.Profile.EXPERT_NETHER,
            DarkRitualStructureModules.Profile.SABBATH,
            DarkRitualStructureModules.Profile.END,
            DarkRitualStructureModules.Profile.SKY,
            DarkRitualStructureModules.Profile.GEOTURGY,
            DarkRitualStructureModules.Profile.FROST,
            DarkRitualStructureModules.Profile.DEEP,
            DarkRitualStructureModules.Profile.OVERGROWN,
            DarkRitualStructureModules.Profile.DIVINATION);

    private DarkRitualAutomationPolicy() { }

    public static boolean isSafe(DarkRitualRecipeBridge.View view, Level level) {
        return isItemCraft(view, level) && SAFE_PROFILES.contains(view.profile());
    }

    public static boolean isItemCraft(DarkRitualRecipeBridge.View view, Level level) {
        if (view == null || level == null || view.kind() != DarkRitualRecipeBridge.Kind.CRAFT) return false;
        var recipe = view.recipe();
        if (recipe == null || recipe.getClass() != RitualRecipe.class || !CRAFT.equals(recipe.getRitualType())
                || recipe.getRitual() == null || recipe.getRitual().getClass() != CraftItemRitual.class
                || recipe.requiresSacrifice() || recipe.getEntityToSummon() != null
                || recipe.getEntityToConvert() != null || recipe.getEntityToConvertInto() != null
                || recipe.getStructureTag() != null) return false;
        return DarkRitualStructureModules.Profile.byId(recipe.getCraftType()).isPresent()
                && !recipe.getResultItem(level.registryAccess()).isEmpty();
    }
}
