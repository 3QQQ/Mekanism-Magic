package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.malum.Malum182Bridge;
import com.example.mekanismmagic.integration.malum.MalumInfusionRecipe;
import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.MalumRunicRecipe;
import com.example.mekanismmagic.integration.malum.MalumRepairRecipe;
import com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge;
import mezz.jei.api.constants.VanillaTypes;
import net.minecraft.world.item.ItemStack;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.List;

/** Root's optional JEI hooks load this class only after the verified Malum gate. */
public final class MalumJeiIntegration {
    public static final RecipeType<MalumInfusionRecipe> INFUSION_TYPE = new RecipeType<>(
            MalumRecipeViewerTypes.INFUSION_ID, MalumInfusionRecipe.class);
    public static final RecipeType<MalumRunicRecipe> RUNEWORKING_TYPE = new RecipeType<>(MalumRecipeViewerTypes.RUNEWORKING_ID, MalumRunicRecipe.class);
    public static final RecipeType<MalumRepairRecipe> REPAIR_TYPE = new RecipeType<>(MalumRecipeViewerTypes.REPAIR_ID, MalumRepairRecipe.class);
    public static final RecipeType<SpiritFocusingRecipeBridge.View> FOCUSING_TYPE = new RecipeType<>(MalumRecipeViewerTypes.FOCUSING_ID, SpiritFocusingRecipeBridge.View.class);
    private record DisplaySnapshot(List<MalumInfusionRecipe> infusion, List<MalumRunicRecipe> runic, List<MalumRepairRecipe> repair, List<SpiritFocusingRecipeBridge.View> focusing) { }
    private static final DisplaySnapshot EMPTY = new DisplaySnapshot(List.of(), List.of(), List.of(), List.of());
    private static IJeiRuntime runtime;
    private static RecipeManager syncedManager;
    private static RecipeManager cachedManager;
    private static RegistryAccess cachedRegistries;
    private static DisplaySnapshot cached;
    private static DisplaySnapshot registered = EMPTY;
    private static DisplaySnapshot published;
    private static boolean queued;
    private static long generation;

    private MalumJeiIntegration() { }

    public static void registerCategories(IRecipeCategoryRegistration registration) {
        if (enabled()) {
            var gui = registration.getJeiHelpers().getGuiHelper();
            registration.addRecipeCategories(new SpiritInfusionJeiCategory(gui), new RunicInscriberJeiCategory(gui), new SpiritRepairJeiCategory(gui), new SpiritFocusingJeiCategory(gui));
            MalumRemainingJeiIntegration.categories(registration);
        }
    }

    public static void registerCatalysts(IRecipeCatalystRegistration registration) {
        if (enabled()) registration.addRecipeCatalyst(MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK.asItem(), INFUSION_TYPE);
        if (enabled()) registration.addRecipeCatalyst(MalumRegistries.RUNIC_INSCRIBER_BLOCK.asItem(), RUNEWORKING_TYPE);
        if (enabled()) registration.addRecipeCatalyst(MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK.asItem(), REPAIR_TYPE);
        if (enabled()) registration.addRecipeCatalyst(MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK.asItem(), FOCUSING_TYPE);
        if (enabled()) MalumRemainingJeiIntegration.catalysts(registration);
    }

    public static synchronized void registerRecipes(IRecipeRegistration registration) {
        if (!enabled()) return;
        DisplaySnapshot recipes = current();
        if (recipes == null) return;
        registration.addRecipes(INFUSION_TYPE, recipes.infusion());
        registration.addRecipes(RUNEWORKING_TYPE, recipes.runic());
        registration.addRecipes(REPAIR_TYPE, recipes.repair());
        registration.addRecipes(FOCUSING_TYPE, recipes.focusing());
        MalumRemainingJeiIntegration.recipes(registration);
        registered = recipes;
        published = recipes;
    }

    public static void registerTransfers(IRecipeTransferRegistration registration) {
        // No generic transfer or AE pattern is advertised for component-bearing input upgrades yet.
    }

    public static synchronized void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        if (!enabled()) return;
        runtime = jeiRuntime;
        MalumRemainingJeiIntegration.runtimeAvailable(jeiRuntime);
        queueRefresh();
    }

    public static synchronized void onRuntimeUnavailable() { clear(); }
    public static synchronized void onClientDisconnected() { clear(); }

    /** Item data-map sync may follow recipe sync on a remote connection; rebuild catalyst-restoration preview pairs. */
    public static synchronized void onDataMapsUpdated() {
        if (!enabled()) return;
        MalumRemainingJeiIntegration.changed();
        cached = null;
        queueRefresh();
    }

    public static synchronized void onRecipesUpdated(RecipeManager manager) {
        if (!enabled()) return;
        MalumRemainingJeiIntegration.changed();
        syncedManager = manager;
        cached = null;
        queueRefresh();
    }

    private static DisplaySnapshot current() {
        var level = Minecraft.getInstance().level;
        if (level == null || (syncedManager != null && level.getRecipeManager() != syncedManager)) return null;
        RecipeManager manager = level.getRecipeManager();
        RegistryAccess registries = level.registryAccess();
        if (cached == null || cachedManager != manager || cachedRegistries != registries) {
            cached = new DisplaySnapshot(Malum182Bridge.read(manager, registries).recipes(),
                    Malum182Bridge.readRuneworking(manager, registries).recipes(), Malum182Bridge.readRepairs(manager, registries).recipes(), SpiritFocusingRecipeBridge.scan(manager, registries));
            cachedManager = manager;
            cachedRegistries = registries;
        }
        return cached;
    }

    private static void queueRefresh() {
        if (runtime == null || queued) return;
        queued = true;
        long owner = generation;
        Minecraft.getInstance().execute(() -> {
            synchronized (MalumJeiIntegration.class) {
                if (owner != generation) return;
                queued = false;
                if (runtime == null) return;
                var fresh = current();
                if (fresh == null || fresh == published) return;
                var manager = runtime.getRecipeManager();
                replace(manager, INFUSION_TYPE, registered.infusion(), fresh.infusion());
                replace(manager, RUNEWORKING_TYPE, registered.runic(), fresh.runic());
                replace(manager, REPAIR_TYPE, registered.repair(), fresh.repair());
                replace(manager, FOCUSING_TYPE, registered.focusing(), fresh.focusing());
                registered = fresh;
                published = fresh;
            }
        });
    }

    private static void clear() {
        MalumRemainingJeiIntegration.clear();
        runtime = null;
        syncedManager = null;
        cachedManager = null;
        cachedRegistries = null;
        cached = null;
        published = null;
        registered = EMPTY;
        queued = false;
        generation++;
    }

    private static boolean enabled() { return ModCompatibility.malumIntegrationEnabled() && ModCompatibility.loaded("jei"); }

    private static <T> void replace(mezz.jei.api.recipe.IRecipeManager manager, RecipeType<T> type, List<T> previous, List<T> fresh) {
        if (!previous.isEmpty()) manager.hideRecipes(type, previous);
        if (!fresh.isEmpty()) {
            manager.addRecipes(type, fresh);
            manager.unhideRecipes(type, fresh);
        }
    }

    static boolean isItemVisible(ItemStack stack) {
        return runtime == null || runtime.getJeiHelpers().getIngredientVisibility().isIngredientVisible(VanillaTypes.ITEM_STACK, stack);
    }
}
