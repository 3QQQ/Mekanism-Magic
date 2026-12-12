package com.example.mekanismmagic.integration.malum.client;

import com.example.mekanismmagic.integration.malum.MalumRegistries;
import com.example.mekanismmagic.integration.malum.SpiritRiteEngineBlockEntity;
import com.sammy.malum.common.recipe.SoulBindingRecipe;
import com.sammy.malum.common.recipe.UnchainedTransmutationRecipe;
import com.sammy.malum.common.recipe.VoidFavorRecipe;
import com.sammy.malum.core.systems.registry.SpiritHolder;
import com.sammy.malum.core.systems.rite.SpiritRiteType;
import com.sammy.malum.core.systems.spirit.type.SpiritArcanaType;
import com.sammy.malum.registry.common.block.MalumBlocks;
import com.sammy.malum.registry.common.item.MalumItems;
import com.sammy.malum.registry.common.magic.MalumSpiritTypes;
import com.sammy.malum.registry.common.magic.rite.MalumSpiritRiteTypes;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Independently cached new-machine cards; no old recipe snapshot/algorithm was rewritten. */
public final class MalumRemainingJeiIntegration {
    private static final List<String> MACHINES = List.of("soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector");
    private static final Map<String, RecipeType<MalumWorldRecipeCard>> TYPES = new LinkedHashMap<>();
    static { for (String machine : MACHINES) TYPES.put(machine, new RecipeType<>(MalumRemainingRecipeViewerTypes.id(machine), MalumWorldRecipeCard.class)); }
    private static IJeiRuntime runtime;
    private static Map<String, List<MalumWorldRecipeCard>> cached, published;
    private static RecipeManager manager;
    private static long generation;
    private static boolean queued;
    private MalumRemainingJeiIntegration() { }
    public static void categories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new MalumWorldJeiCategory(gui, TYPES.get(MACHINES.get(0)), MACHINES.get(0), MalumRegistries.SOULBINDING_FURNACE_BLOCK),
                new MalumWorldJeiCategory(gui, TYPES.get(MACHINES.get(1)), MACHINES.get(1), MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK),
                new MalumWorldJeiCategory(gui, TYPES.get(MACHINES.get(2)), MACHINES.get(2), MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK),
                new MalumWorldJeiCategory(gui, TYPES.get(MACHINES.get(3)), MACHINES.get(3), MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK),
                new MalumWorldJeiCategory(gui, TYPES.get(MACHINES.get(4)), MACHINES.get(4), MalumRegistries.SPIRIT_COLLECTOR_BLOCK));
    }
    public static void catalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(MalumRegistries.SOULBINDING_FURNACE_BLOCK.asItem(), TYPES.get(MACHINES.get(0)));
        registration.addRecipeCatalyst(MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.asItem(), TYPES.get(MACHINES.get(1)));
        registration.addRecipeCatalyst(MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.asItem(), TYPES.get(MACHINES.get(2)));
        registration.addRecipeCatalyst(MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK.asItem(), TYPES.get(MACHINES.get(3)));
        registration.addRecipeCatalyst(MalumRegistries.SPIRIT_COLLECTOR_BLOCK.asItem(), TYPES.get(MACHINES.get(4)));
    }
    public static synchronized void recipes(IRecipeRegistration registration) {
        var fresh = current(); if (fresh == null) return;
        fresh.forEach((machine, cards) -> registration.addRecipes(TYPES.get(machine), cards)); published = fresh;
    }
    private static Map<String, List<MalumWorldRecipeCard>> current() {
        var level = Minecraft.getInstance().level; if (level == null) return null;
        if (cached != null && manager == level.getRecipeManager()) return cached;
        Map<String, List<MalumWorldRecipeCard>> result = new LinkedHashMap<>(); MACHINES.forEach(machine -> result.put(machine, new ArrayList<>()));
        for (var holder : level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.SOUL_BINDING.get())) {
            var recipe = holder.value(); if (recipe.getClass() != SoulBindingRecipe.class || recipe.extraInputs.size() > 8 || recipe.spirits.size() > 9) continue;
            List<List<ItemStack>> inputs = new ArrayList<>(); inputs.add(Arrays.stream(recipe.input.getItems()).toList());
            recipe.extraInputs.forEach(extra -> inputs.add(Arrays.stream(extra.getItems()).toList()));
            recipe.spirits.forEach(spirit -> inputs.add(spirit.getItems().map(s -> s.copyWithCount(spirit.count())).toList()));
            result.get(MACHINES.get(0)).add(new MalumWorldRecipeCard(holder.id(), MACHINES.get(0), inputs,
                    List.of(List.of(MalumItems.ETHER.get().getDefaultInstance(), MalumItems.PARACAUSAL_FLAME.get().getDefaultInstance())), recipe.result.createDefaultStack(), false));
        }
        for (var holder : level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.UNCHAINED_TRANSMUTATION.get())) {
            var recipe = holder.value(); if (recipe.getClass() != UnchainedTransmutationRecipe.class) continue;
            result.get(MACHINES.get(1)).add(new MalumWorldRecipeCard(holder.id(), MACHINES.get(1), List.of(Arrays.stream(recipe.ingredient.getItems()).toList()),
                    List.of(List.of(new ItemStack(MalumBlocks.BLIGHTED_EARTH.get()))), recipe.output, false));
        }
        for (var holder : level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.VOID_FAVOR.get())) {
            var recipe = holder.value(); if (recipe.getClass() != VoidFavorRecipe.class) continue;
            result.get(MACHINES.get(2)).add(new MalumWorldRecipeCard(holder.id(), MACHINES.get(2), List.of(Arrays.stream(recipe.input.getItems()).toList()), List.of(), recipe.result, true));
        }
        result.get(MACHINES.get(2)).add(new MalumWorldRecipeCard(ResourceLocation.fromNamespaceAndPath("mekanism_magic", "guide/well_streak"), MACHINES.get(2),
                List.of(List.of(MalumItems.BLIGHTED_GUNK.get().getDefaultInstance())), List.of(), com.sammy.malum.registry.common.magic.MalumGeasEffectTypes.CREED_OF_THE_BLIGHT_EATER.get().createDefaultStack(), false));
        for (SpiritRiteType rite : MalumSpiritRiteTypes.RITE_REGISTRY) {
            if (!SpiritRiteEngineBlockEntity.supported(rite)) continue;
            List<List<ItemStack>> inputs = new ArrayList<>();
            for (Object raw : rite.getSpirits()) inputs.add(List.of(((SpiritArcanaType) ((SpiritHolder<?>) raw).get()).getSpiritShard().getDefaultInstance()));
            inputs.add(List.of(new ItemStack(rite.isCorrupted() ? MalumBlocks.SOULWOOD_LOG.get() : MalumBlocks.RUNEWOOD_LOG.get(), rite.getSpirits().size())));
            result.get(MACHINES.get(3)).add(new MalumWorldRecipeCard(rite.getRegistryName(), MACHINES.get(3), inputs,
                    List.of(List.of(new ItemStack(rite.isCorrupted() ? MalumBlocks.SOULWOOD_TOTEM_BASE.get() : MalumBlocks.RUNEWOOD_TOTEM_BASE.get()))), ItemStack.EMPTY, false));
        }
        for (var holder : MalumSpiritTypes.SPIRIT_TYPES.getEntries()) {
            if (!(holder.get() instanceof SpiritArcanaType spirit)) continue;
            result.get(MACHINES.get(4)).add(new MalumWorldRecipeCard(spirit.getRegistryName(), MACHINES.get(4), List.of(),
                    List.of(List.of(spirit.getSpiritShard().getDefaultInstance())), ItemStack.EMPTY, false));
        }
        Map<String, List<MalumWorldRecipeCard>> frozen = new LinkedHashMap<>(); result.forEach((key, cards) -> frozen.put(key, List.copyOf(cards)));
        cached = Map.copyOf(frozen); manager = level.getRecipeManager(); return cached;
    }
    public static synchronized void runtimeAvailable(IJeiRuntime value) { runtime = value; queue(); }
    public static synchronized void changed() { cached = null; queue(); }
    public static synchronized void clear() { runtime = null; cached = published = null; manager = null; queued = false; generation++; }
    private static void queue() {
        if (runtime == null || queued) return; queued = true; long owner = generation;
        Minecraft.getInstance().execute(() -> { synchronized (MalumRemainingJeiIntegration.class) {
            if (owner != generation) return; queued = false;
            if (runtime == null) return; var fresh = current(); if (fresh == null || fresh == published) return;
            for (String machine : MACHINES) {
                var type = TYPES.get(machine); var previous = published == null ? List.<MalumWorldRecipeCard>of() : published.get(machine);
                if (!previous.isEmpty()) runtime.getRecipeManager().hideRecipes(type, previous);
                runtime.getRecipeManager().addRecipes(type, fresh.get(machine)); runtime.getRecipeManager().unhideRecipes(type, fresh.get(machine));
            }
            published = fresh;
        }});
    }
}
