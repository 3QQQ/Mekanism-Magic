package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.astralsorcery.AstralLightwellRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralInfusionRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralSorceryRegistries;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Optional JEI hooks including reload reconciliation and runtime teardown. */
public final class AstralSorceryJeiRegistration {
    public static final RecipeType<AstralLightwellRecipeCatalog.Entry> CONDENSATION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "starlight_condensation", AstralLightwellRecipeCatalog.Entry.class);
    public static final RecipeType<AstralInfusionRecipeCatalog.Entry> INFUSION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "starlight_infusion", AstralInfusionRecipeCatalog.Entry.class);
    public static final RecipeType<AstralLiquidInteractionCatalog.Entry> DUAL_FLUID_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "dual_fluid_reaction", AstralLiquidInteractionCatalog.Entry.class);
    public static final RecipeType<AstralImmersionRecipeBridge.Entry> IMMERSION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "starlight_immersion", AstralImmersionRecipeBridge.Entry.class);
    private static IJeiRuntime runtime;
    private static List<AstralLightwellRecipeCatalog.Entry> published = List.of();
    private static List<AstralInfusionRecipeCatalog.Entry> publishedInfusions = List.of();
    private static List<AstralLiquidInteractionCatalog.Entry> publishedReactions = List.of();
    private static List<AstralImmersionRecipeBridge.Entry> publishedImmersions = List.of();
    private static long generation;
    private AstralSorceryJeiRegistration() { }

    public static void registerCategories(IRecipeCategoryRegistration registration) {
        AstralAdvancedJeiRegistration.categories(registration);
        registration.addRecipeCategories(new StarlightCondensationJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new StarlightInfusionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new DualFluidReactionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new StarlightImmersionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }
    public static void registerRecipes(IRecipeRegistration registration) {
        AstralAdvancedJeiRegistration.recipes(registration);
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        published = AstralLightwellRecipeCatalog.scan(level.getRecipeManager());
        registration.addRecipes(CONDENSATION_TYPE, published);
        publishedInfusions = AstralInfusionRecipeCatalog.scan(level.getRecipeManager());
        registration.addRecipes(INFUSION_TYPE, publishedInfusions);
        publishedReactions = AstralLiquidInteractionCatalog.scan(level.getRecipeManager());
        registration.addRecipes(DUAL_FLUID_TYPE, publishedReactions);
        publishedImmersions = AstralImmersionRecipeBridge.scan(level.getRecipeManager()).stream().map(AstralImmersionRecipeBridge.Entry::new).toList();
        registration.addRecipes(IMMERSION_TYPE, publishedImmersions);
    }
    public static void registerCatalysts(IRecipeCatalystRegistration registration) {
        AstralAdvancedJeiRegistration.catalysts(registration);
        registration.addRecipeCatalyst(AstralSorceryRegistries.STARLIGHT_CONDENSER_BLOCK, CONDENSATION_TYPE);
        registration.addRecipeCatalyst(AstralSorceryRegistries.STARLIGHT_INFUSION_CHAMBER_BLOCK, INFUSION_TYPE);
        registration.addRecipeCatalyst(AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK, DUAL_FLUID_TYPE);
        registration.addRecipeCatalyst(AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK, IMMERSION_TYPE);
    }
    public static void registerTransfers(IRecipeTransferRegistration registration) {
        // A variable fluid generator has no deterministic item-output pattern to transfer.
    }
    /** Called through a lazy client bridge; a missing JEI runtime never affects the machine screen. */
    public static boolean showRecipeCategories(List<ResourceLocation> ids) {
        if (runtime == null || ids.isEmpty()) return false;
        java.util.ArrayList<RecipeType<?>> types = new java.util.ArrayList<>();
        for (ResourceLocation id : ids) {
            if (id.equals(CONDENSATION_TYPE.getUid())) types.add(CONDENSATION_TYPE);
            else if (id.equals(INFUSION_TYPE.getUid())) types.add(INFUSION_TYPE);
            else if (id.equals(DUAL_FLUID_TYPE.getUid())) types.add(DUAL_FLUID_TYPE);
            else if (id.equals(IMMERSION_TYPE.getUid())) types.add(IMMERSION_TYPE);
            else { var advanced = AstralAdvancedJeiRegistration.find(id); if (advanced != null) types.add(advanced); }
        }
        if (types.isEmpty()) return false;
        runtime.getRecipesGui().showTypes(types);
        return true;
    }
    public static void onRuntimeAvailable(IJeiRuntime nextRuntime) {
        AstralAdvancedJeiRegistration.available(nextRuntime);
        runtime = nextRuntime;
        onRecipesUpdated();
    }
    public static void onRuntimeUnavailable() {
        AstralAdvancedJeiRegistration.unavailable();
        runtime = null;
        published = List.of();
        publishedInfusions = List.of();
        publishedReactions = List.of();
        publishedImmersions = List.of();
        generation++;
    }
    public static void onClientDisconnected() { onRuntimeUnavailable(); }
    public static void onRecipesUpdated() {
        AstralAdvancedJeiRegistration.updated();
        long expected = generation;
        Minecraft.getInstance().execute(() -> {
            var level = Minecraft.getInstance().level;
            if (runtime == null || level == null || expected != generation) return;
            List<AstralLightwellRecipeCatalog.Entry> next = AstralLightwellRecipeCatalog.scan(level.getRecipeManager());
            if (next != published) {
                runtime.getRecipeManager().hideRecipes(CONDENSATION_TYPE, published);
                runtime.getRecipeManager().addRecipes(CONDENSATION_TYPE, next);
                runtime.getRecipeManager().unhideRecipes(CONDENSATION_TYPE, next);
                published = next;
            }
            List<AstralInfusionRecipeCatalog.Entry> infusions = AstralInfusionRecipeCatalog.scan(level.getRecipeManager());
            if (infusions != publishedInfusions) {
                runtime.getRecipeManager().hideRecipes(INFUSION_TYPE, publishedInfusions);
                runtime.getRecipeManager().addRecipes(INFUSION_TYPE, infusions);
                runtime.getRecipeManager().unhideRecipes(INFUSION_TYPE, infusions);
                publishedInfusions = infusions;
            }
            List<AstralLiquidInteractionCatalog.Entry> reactions = AstralLiquidInteractionCatalog.scan(level.getRecipeManager());
            if (reactions != publishedReactions) {
                runtime.getRecipeManager().hideRecipes(DUAL_FLUID_TYPE, publishedReactions);
                runtime.getRecipeManager().addRecipes(DUAL_FLUID_TYPE, reactions);
                runtime.getRecipeManager().unhideRecipes(DUAL_FLUID_TYPE, reactions);
                publishedReactions = reactions;
            }
            var immersions = AstralImmersionRecipeBridge.scan(level.getRecipeManager()).stream().map(AstralImmersionRecipeBridge.Entry::new).toList();
            if (!immersions.equals(publishedImmersions)) {
                runtime.getRecipeManager().hideRecipes(IMMERSION_TYPE, publishedImmersions);
                runtime.getRecipeManager().addRecipes(IMMERSION_TYPE, immersions);
                runtime.getRecipeManager().unhideRecipes(IMMERSION_TYPE, immersions);
                publishedImmersions = immersions;
            }
        });
    }
}
