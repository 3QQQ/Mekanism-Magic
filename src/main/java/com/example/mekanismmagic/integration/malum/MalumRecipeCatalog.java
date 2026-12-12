package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-owned immutable recipe snapshots; login/GUI opening do not rebuild the catalog. */
public final class MalumRecipeCatalog {
    public record Snapshot(long revision, List<MalumInfusionRecipe> recipes, List<MalumRunicRecipe> runicRecipes,
                           List<MalumRepairRecipe> repairRecipes, List<String> skipped) {
        public Snapshot {
            recipes = List.copyOf(recipes);
            runicRecipes = List.copyOf(runicRecipes);
            repairRecipes = List.copyOf(repairRecipes);
            skipped = List.copyOf(skipped);
        }
    }

    private static final Map<RecipeManager, Snapshot> CATALOGS = new WeakHashMap<>();
    private static long nextRevision;

    private MalumRecipeCatalog() { }

    public static synchronized Snapshot snapshot(RecipeManager manager, HolderLookup.Provider registries) {
        Snapshot known = CATALOGS.get(manager);
        return known == null ? refresh(manager, registries) : known;
    }

    public static synchronized Snapshot refresh(RecipeManager manager, HolderLookup.Provider registries) {
        var read = Malum182Bridge.read(manager, registries);
        var runic = Malum182Bridge.readRuneworking(manager, registries);
        var repair = Malum182Bridge.readRepairs(manager, registries);
        List<String> skipped = new ArrayList<>(read.skipped());
        skipped.addAll(runic.skipped());
        skipped.addAll(repair.skipped());
        Snapshot fresh = new Snapshot(++nextRevision, read.recipes(), runic.recipes(), repair.recipes(), skipped);
        CATALOGS.put(manager, fresh);
        for (String unsupported : fresh.skipped()) MekanismMagic.LOGGER.warn("Skipping unsupported Malum recipe: {}", unsupported);
        return fresh;
    }

    public static synchronized void clear() { CATALOGS.clear(); }
}
