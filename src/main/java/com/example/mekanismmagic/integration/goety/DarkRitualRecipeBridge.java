package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.crafting.RitualRecipe;
import com.Polarice3.Goety.common.ritual.ConvertRitual;
import com.Polarice3.Goety.common.ritual.CraftItemRitual;
import com.Polarice3.Goety.common.ritual.EnchantItemRitual;
import com.Polarice3.Goety.common.ritual.LocateRitual;
import com.Polarice3.Goety.common.ritual.SummonRitual;
import com.Polarice3.Goety.common.ritual.TeleportRitual;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Complete live native definitions, not a manufactured list of fixed item-output recipes. */
public final class DarkRitualRecipeBridge {
    private static final Map<RecipeManager, List<View>> CACHE = new WeakHashMap<>();
    public enum Kind { CRAFT, ENCHANT, SUMMON, CONVERT, LOCATE, TELEPORT }
    private DarkRitualRecipeBridge() { }
    public static synchronized List<View> scan(RecipeManager manager) {
        return CACHE.computeIfAbsent(manager, key -> key.getAllRecipesFor(ModRecipeSerializer.RITUAL_TYPE.get()).stream()
                .map(DarkRitualRecipeBridge::view).flatMap(Optional::stream).toList());
    }
    public static synchronized void refresh(RecipeManager manager) { CACHE.remove(manager); scan(manager); }
    public static List<Display> displays(RecipeManager manager) {
        List<Display> result=new ArrayList<>(); for(var view:scan(manager))result.add(new Display(view,null));
        for(var profile:DarkRitualStructureModules.Profile.values())result.add(new Display(null,profile));return List.copyOf(result);
    }
    public static Optional<View> byId(RecipeManager manager, String id) { return scan(manager).stream().filter(v -> v.id.toString().equals(id)).findFirst(); }
    private static Optional<View> view(RecipeHolder<RitualRecipe> holder) {
        RitualRecipe recipe = holder.value();
        if (recipe.getClass() != RitualRecipe.class || recipe.getIngredients().size() > 12 || recipe.getDuration() < 0 || recipe.getSoulCost() < 0
                || DarkRitualStructureModules.Profile.byId(recipe.getCraftType()).isEmpty()) return Optional.empty();
        String factory = recipe.getRitualType().toString(); Class<?> type = recipe.getRitual().getClass(); Kind kind;
        if (factory.equals("goety:craft") && type == CraftItemRitual.class) kind = Kind.CRAFT;
        else if (factory.equals("goety:enchant") && type == EnchantItemRitual.class) kind = Kind.ENCHANT;
        else if (List.of("goety:summon", "goety:summon_tamed", "goety:summon_tamed_no_variant").contains(factory) && type == SummonRitual.class) kind = Kind.SUMMON;
        else if (List.of("goety:convert", "goety:convert_tamed", "goety:convert_complete_tamed").contains(factory) && type == ConvertRitual.class) kind = Kind.CONVERT;
        else if (factory.equals("goety:locate") && type == LocateRitual.class) kind = Kind.LOCATE;
        else if (factory.equals("goety:teleport") && type == TeleportRitual.class) kind = Kind.TELEPORT;
        else return Optional.empty();
        return Optional.of(new View(holder.id(), recipe, kind));
    }
    public static Optional<View> find(Level level, Player player, ItemStack activation, List<ItemStack> materials) {
        if (activation.getCount() != 1) return Optional.empty();
        var physical = materials.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        for (var holder : level.getRecipeManager().getAllRecipesFor(ModRecipeSerializer.RITUAL_TYPE.get())) {
            var known = view(holder);
            // Unknown factory/subclass methods can have unrepresented conditions or side effects.
            // Never skip one to execute a later weaker recipe under an invented identify method.
            if (known.isEmpty()) return Optional.empty();
            var view = known.get(); var recipe = view.recipe;
            if (!recipe.getRitual().matchesAdditionalIngredients(player, recipe.getIngredients(), physical)) continue;
            boolean activationMatches = switch (view.kind) {
                case ENCHANT -> recipe.getEnchantmentHolder() != null;
                case LOCATE -> recipe.getStructureTag() != null;
                default -> recipe.getActivationItem().test(activation);
            };
            if (activationMatches) return known;
        }
        return Optional.empty();
    }
    /** Native greedy one-pedestal-per-ingredient ordering, expressed as stable physical slot indices. */
    public static Optional<List<Integer>> allocate(View view, List<ItemStack> materials) {
        List<Integer> remaining = new ArrayList<>(); for (int i = 0; i < materials.size(); i++) if (!materials.get(i).isEmpty()) remaining.add(i);
        if (remaining.size() != view.recipe.getIngredients().size()) return Optional.empty();
        List<Integer> allocation = new ArrayList<>();
        for (var ingredient : view.recipe.getIngredients()) {
            var typed = (Ingredient)ingredient; int matched = -1;
            for (int index : remaining) if (typed.test(materials.get(index))) { matched = index; break; }
            if (matched < 0) return Optional.empty(); allocation.add(matched); remaining.remove(Integer.valueOf(matched));
        }
        return Optional.of(List.copyOf(allocation));
    }
    public static String signature(View view, Level level) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        JsonElement definition = (JsonElement)RitualRecipe.SERIALIZER.codec().codec().encodeStart(ops, view.recipe).getOrThrow();
        String expanded = view.recipe.getIngredients().stream().map(raw -> Arrays.stream(((Ingredient)raw).getItems())
                .map(s -> NecroticFabricationRecipeBridge.canonical(ItemStack.CODEC.encodeStart(ops, s).getOrThrow())).sorted().toList().toString()).toList().toString();
        String activation = Arrays.stream(view.recipe.getActivationItem().getItems()).map(s -> NecroticFabricationRecipeBridge.canonical(ItemStack.CODEC.encodeStart(ops, s).getOrThrow())).sorted().toList().toString();
        String payload = "dark-ritual-v1|" + view.id + "|" + view.kind + "|" + NecroticFabricationRecipeBridge.canonical(definition) + "|" + expanded + "|" + activation;
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    public record View(ResourceLocation id, RitualRecipe recipe, Kind kind) {
        public DarkRitualStructureModules.Profile profile() { return DarkRitualStructureModules.Profile.byId(recipe.getCraftType()).orElseThrow(); }
        public boolean tame() { return recipe.getRitualType().getPath().contains("tamed"); }
        public boolean newEquipment() { return recipe.getRitualType().getPath().equals("convert_complete_tamed"); }
        public boolean noVariant() { return recipe.getRitualType().getPath().equals("summon_tamed_no_variant"); }
    }
    public record Display(View ritual,DarkRitualStructureModules.Profile assembly){
        public ResourceLocation id(){return ritual!=null?ritual.id():ResourceLocation.fromNamespaceAndPath("mekanism_magic","dark_ritual_structure/"+assembly.id());}
    }
}
