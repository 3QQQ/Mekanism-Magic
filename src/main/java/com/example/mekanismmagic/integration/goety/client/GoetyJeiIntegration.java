package com.example.mekanismmagic.integration.goety.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.goety.CursedInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.GoetyRegistries;
import com.example.mekanismmagic.integration.goety.GrimInfusionRecipeBridge;
import com.example.mekanismmagic.integration.goety.WitchBrewingVatRecipeBridge;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.List;

/** Client-side live-catalog presentation; it never scans the original JAR. */
public final class GoetyJeiIntegration {
    public static final RecipeType<com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.View> NECROTIC_FABRICATION_TYPE=RecipeType.create(MekanismMagic.MOD_ID,"necrotic_fabrication",com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.View.class);
    public static final RecipeType<com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.View> PULVERIZATION_TYPE=RecipeType.create(MekanismMagic.MOD_ID,"pulverization",com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.View.class);
    public static final RecipeType<com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.Display> DARK_RITUAL_TYPE=RecipeType.create(MekanismMagic.MOD_ID,"dark_ritual",com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.Display.class);
    private static List<com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.View> publishedNecrotic=List.of();
    private static List<com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.View> publishedPulverization=List.of();
    private static List<com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.Display> publishedRitual=List.of();
    public static final RecipeType<WitchBrewingVatRecipeBridge.DisplayRecipe> WITCH_BREWING_VAT_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "witch_brewing_vat", WitchBrewingVatRecipeBridge.DisplayRecipe.class);
    public static final RecipeType<GrimInfusionRecipeBridge.RecipeView> GRIM_INFUSION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "grim_infusion", GrimInfusionRecipeBridge.RecipeView.class);
    public static final RecipeType<CursedInfusionRecipeBridge.RecipeView> CURSED_INFUSION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "cursed_infusion", CursedInfusionRecipeBridge.RecipeView.class);
    public static final RecipeType<com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.RecipeView> SOUL_ABSORPTION_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "soul_absorption", com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.RecipeView.class);
    public static final RecipeType<com.example.mekanismmagic.integration.goety.SoulMendingOperation> SOUL_MENDING_TYPE = RecipeType.create(
            MekanismMagic.MOD_ID, "soul_mending", com.example.mekanismmagic.integration.goety.SoulMendingOperation.class);
    private static IJeiRuntime runtime;
    private static RecipeManager latestManager;
    private static List<CursedInfusionRecipeBridge.RecipeView> published = List.of();
    private static List<GrimInfusionRecipeBridge.RecipeView> publishedGrim = List.of();
    private static List<WitchBrewingVatRecipeBridge.DisplayRecipe> publishedVat = List.of();
    private static List<com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.RecipeView> publishedAbsorption = List.of();
    private static long generation;

    private GoetyJeiIntegration() { }
    public static void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new NecroticFabricationJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new PulverizationJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new DarkRitualJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new CursedInfusionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new GrimInfusionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new WitchBrewingVatJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new SoulAbsorptionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new SoulMendingJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }
    public static void registerCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.asItem(),NECROTIC_FABRICATION_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.asItem(),PULVERIZATION_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.asItem(),DARK_RITUAL_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK.asItem(), CURSED_INFUSION_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.GRIM_INFUSION_CHAMBER_BLOCK.asItem(), GRIM_INFUSION_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.WITCH_BREWING_VAT_BLOCK.asItem(), WITCH_BREWING_VAT_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK.asItem(), SOUL_ABSORPTION_TYPE);
        registration.addRecipeCatalyst(GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK.asItem(), SOUL_MENDING_TYPE);
    }
    public static synchronized void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        publishedNecrotic=com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.scan(level.getRecipeManager());registration.addRecipes(NECROTIC_FABRICATION_TYPE,publishedNecrotic);
        publishedPulverization=com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.scan(level.getRecipeManager());registration.addRecipes(PULVERIZATION_TYPE,publishedPulverization);
        publishedRitual=com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.displays(level.getRecipeManager());registration.addRecipes(DARK_RITUAL_TYPE,publishedRitual);
        published = CursedInfusionRecipeBridge.scan(level.getRecipeManager());
        registration.addRecipes(CURSED_INFUSION_TYPE, published);
        publishedGrim = GrimInfusionRecipeBridge.scan(level.getRecipeManager());
        registration.addRecipes(GRIM_INFUSION_TYPE, publishedGrim);
        publishedVat = WitchBrewingVatRecipeBridge.displayRecipes(level.getRecipeManager());
        registration.addRecipes(WITCH_BREWING_VAT_TYPE, publishedVat);
        publishedAbsorption = com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.displayRecipes(level.getRecipeManager());
        registration.addRecipes(SOUL_ABSORPTION_TYPE, publishedAbsorption);
        registration.addRecipes(SOUL_MENDING_TYPE, List.of(com.example.mekanismmagic.integration.goety.SoulMendingOperation.REPAIR,
                com.example.mekanismmagic.integration.goety.SoulMendingOperation.CHARGE));
    }
    public static void registerTransfers(IRecipeTransferRegistration registration) {
        // Mekanism's custom slot order needs a dedicated handler; do not guess inventory indices.
    }
    public static synchronized boolean showRecipeCategories(List<net.minecraft.resources.ResourceLocation> ids) {
        if (runtime == null || ids.isEmpty()) return false;
        java.util.ArrayList<RecipeType<?>> types = new java.util.ArrayList<>();
        for (var id : ids) {
            if(id.equals(NECROTIC_FABRICATION_TYPE.getUid()))types.add(NECROTIC_FABRICATION_TYPE);
            else if(id.equals(PULVERIZATION_TYPE.getUid()))types.add(PULVERIZATION_TYPE);
            else if(id.equals(DARK_RITUAL_TYPE.getUid()))types.add(DARK_RITUAL_TYPE);
            if (id.equals(CURSED_INFUSION_TYPE.getUid())) types.add(CURSED_INFUSION_TYPE);
            else if (id.equals(GRIM_INFUSION_TYPE.getUid())) types.add(GRIM_INFUSION_TYPE);
            else if (id.equals(WITCH_BREWING_VAT_TYPE.getUid())) types.add(WITCH_BREWING_VAT_TYPE);
            else if (id.equals(SOUL_ABSORPTION_TYPE.getUid())) types.add(SOUL_ABSORPTION_TYPE);
            else if (id.equals(SOUL_MENDING_TYPE.getUid())) types.add(SOUL_MENDING_TYPE);
        }
        if (types.isEmpty()) return false;
        runtime.getRecipesGui().showTypes(types);
        return true;
    }
    public static synchronized void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        queueRefresh();
    }
    public static synchronized void onRuntimeUnavailable() { clear(); }
    public static synchronized void onClientDisconnected() { clear(); }
    public static synchronized void onRecipesUpdated(RecipeManager manager) {
        latestManager = manager;
        queueRefresh();
    }
    private static void queueRefresh() {
        long expectedGeneration = generation;
        Minecraft.getInstance().execute(() -> {
            synchronized (GoetyJeiIntegration.class) {
                var level = Minecraft.getInstance().level;
                if (expectedGeneration != generation || runtime == null || level == null
                        || latestManager != null && latestManager != level.getRecipeManager()) return;
                var fresh = CursedInfusionRecipeBridge.scan(level.getRecipeManager());
                var recipes = runtime.getRecipeManager();
                var freshNecrotic=com.example.mekanismmagic.integration.goety.NecroticFabricationRecipeBridge.scan(level.getRecipeManager());
                if(freshNecrotic!=publishedNecrotic){if(!publishedNecrotic.isEmpty())recipes.hideRecipes(NECROTIC_FABRICATION_TYPE,publishedNecrotic);if(!freshNecrotic.isEmpty()){recipes.addRecipes(NECROTIC_FABRICATION_TYPE,freshNecrotic);recipes.unhideRecipes(NECROTIC_FABRICATION_TYPE,freshNecrotic);}publishedNecrotic=freshNecrotic;}
                var freshPulverization=com.example.mekanismmagic.integration.goety.PulverizationRecipeBridge.scan(level.getRecipeManager());
                if(freshPulverization!=publishedPulverization){if(!publishedPulverization.isEmpty())recipes.hideRecipes(PULVERIZATION_TYPE,publishedPulverization);if(!freshPulverization.isEmpty()){recipes.addRecipes(PULVERIZATION_TYPE,freshPulverization);recipes.unhideRecipes(PULVERIZATION_TYPE,freshPulverization);}publishedPulverization=freshPulverization;}
                var freshRitual=com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.displays(level.getRecipeManager());
                if(!publishedRitual.isEmpty())recipes.hideRecipes(DARK_RITUAL_TYPE,publishedRitual);if(!freshRitual.isEmpty()){recipes.addRecipes(DARK_RITUAL_TYPE,freshRitual);recipes.unhideRecipes(DARK_RITUAL_TYPE,freshRitual);}publishedRitual=freshRitual;
                if (fresh != published) {
                    if (!published.isEmpty()) recipes.hideRecipes(CURSED_INFUSION_TYPE, published);
                    if (!fresh.isEmpty()) {
                        recipes.addRecipes(CURSED_INFUSION_TYPE, fresh);
                        recipes.unhideRecipes(CURSED_INFUSION_TYPE, fresh);
                    }
                    published = fresh;
                }
                var freshGrim = GrimInfusionRecipeBridge.scan(level.getRecipeManager());
                if (freshGrim != publishedGrim) {
                    if (!publishedGrim.isEmpty()) recipes.hideRecipes(GRIM_INFUSION_TYPE, publishedGrim);
                    if (!freshGrim.isEmpty()) {
                        recipes.addRecipes(GRIM_INFUSION_TYPE, freshGrim);
                        recipes.unhideRecipes(GRIM_INFUSION_TYPE, freshGrim);
                    }
                    publishedGrim = freshGrim;
                }
                var freshAbsorption = com.example.mekanismmagic.integration.goety.SoulAbsorptionRecipeBridge.displayRecipes(level.getRecipeManager());
                var freshVat = WitchBrewingVatRecipeBridge.displayRecipes(level.getRecipeManager());
                if (!publishedVat.isEmpty()) recipes.hideRecipes(WITCH_BREWING_VAT_TYPE, publishedVat);
                if (!freshVat.isEmpty()) { recipes.addRecipes(WITCH_BREWING_VAT_TYPE, freshVat); recipes.unhideRecipes(WITCH_BREWING_VAT_TYPE, freshVat); }
                publishedVat = freshVat;
                if (!publishedAbsorption.isEmpty()) recipes.hideRecipes(SOUL_ABSORPTION_TYPE, publishedAbsorption);
                if (!freshAbsorption.isEmpty()) {
                    recipes.addRecipes(SOUL_ABSORPTION_TYPE, freshAbsorption);
                    recipes.unhideRecipes(SOUL_ABSORPTION_TYPE, freshAbsorption);
                }
                publishedAbsorption = freshAbsorption;
            }
        });
    }
    private static void clear() {
        runtime = null;
        latestManager = null;
        published = List.of();
        publishedGrim = List.of();
        publishedVat = List.of();
        publishedAbsorption = List.of();
        publishedNecrotic=List.of();publishedPulverization=List.of();publishedRitual=List.of();
        generation++;
    }
}
