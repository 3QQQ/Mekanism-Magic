package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.SerializerHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.list.SyncableList;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saved choices use recipe IDs. Each menu token stays bound to one ID for the life of a tile.
 */
public final class UniversalRecipeSelection {
    public static final int BUTTON_BASE = 1 << 20;

    public record Option(int token, ResourceLocation recipe, ItemStack output) {
    }

    private final Map<ResourceLocation, Integer> tokens = new HashMap<>();
    private final Map<String, ResourceLocation> preferences = new HashMap<>();
    private List<Option> options = List.of();
    private String group = "";
    private ResourceLocation locked;
    private ResourceLocation lockedBranch = UniversalProcessRecipe.DEFAULT_BRANCH;
    private int lockToken;
    private ResourceLocation legacyPreference;
    private ResourceLocation oneShot;
    private CompoundTag expectedOutput;
    private int expectedUnits;
    private ItemStack lockedPreview = ItemStack.EMPTY;
    private long previewRevision = -1;

    public ItemStack lockedPreview() { return lockedPreview; }

    private void clearPreview() {
        lockedPreview = ItemStack.EMPTY;
        previewRevision = -1;
    }

    void refreshLockedPreview(Level level, UniversalMachineProfile profile, long revision) {
        if (locked == null || previewRevision == revision) return;
        // A fluid-only recipe can legitimately have no item icon. Cache that result too.
        lockedPreview = UniversalIntake.validLock(level, this)
                ? UniversalIntake.preview(level, profile, locked).copy() : ItemStack.EMPTY;
        previewRevision = revision;
    }

    public List<Option> options() {
        return options;
    }

    public boolean locked() {
        return lockToken != 0;
    }

    public boolean hasAlternatives() {
        if (options.size() < 2) return false;
        var first = options.getFirst().output();
        return first.isEmpty() || options.stream().anyMatch(option -> !ItemStack.matches(first, option.output()));
    }

    public static int button(int lane, int token, boolean lock) {
        return BUTTON_BASE + token * 64 + lane * 2 + (lock ? 1 : 0);
    }

    static List<MachineRecipeResult> distinct(List<MachineRecipeResult> matches) {
        Map<ResourceLocation, MachineRecipeResult> unique = new LinkedHashMap<>();
        for (var match : matches) unique.putIfAbsent(match.id(), match);
        return List.copyOf(unique.values());
    }

    MachineRecipeResult resolve(List<MachineRecipeResult> matches, boolean hiddenTrade) {
        show(matches, hiddenTrade);
        return selected(matches);
    }

    void show(List<MachineRecipeResult> matches) {
        show(matches, false);
    }

    void show(List<MachineRecipeResult> matches, boolean hiddenTrade) {
        List<Option> next = new ArrayList<>(matches.size());
        for (var recipe : matches) {
            int token = tokens.computeIfAbsent(recipe.id(), ignored -> tokens.size() + 1);
            next.add(new Option(token, recipe.id(), hiddenTrade ? ItemStack.EMPTY : recipe.output()));
        }
        options = List.copyOf(next);
        group = groupOf(matches);
    }

    private static String groupOf(List<MachineRecipeResult> matches) {
        return matches.size() > 1 ? String.join(";", matches.stream().map(r -> r.id().toString()).sorted().toList()) : "";
    }

    MachineRecipeResult selected(List<MachineRecipeResult> matches) {
        ResourceLocation preferred = locked != null ? locked : preferences.getOrDefault(groupOf(matches), legacyPreference);
        for (var match : matches) if (match.id().equals(preferred)) return match;
        if (locked != null || matches.isEmpty()) return null;
        var first = matches.getFirst();
        for (int i = 1; i < matches.size(); i++) {
            if (first.output().isEmpty() || !ItemStack.matches(first.output(), matches.get(i).output())) return null;
        }
        return first;
    }

    boolean choose(int token, boolean lock) {
        if (token == 0 && lock && locked != null) {
            locked = null;
            lockToken = 0;
            return true;
        }
        for (Option option : options) {
            if (option.token() != token || !accepts(option.recipe())) continue;
            if (!group.isEmpty()) preferences.put(group, option.recipe());
            if (lock) {
                locked = option.recipe();
                lockToken = token;
            }
            legacyPreference = null;
            return true;
        }
        return false;
    }

    void clearCandidates() {
        options = List.of();
        group = "";
    }

    /**
     * Empty factory lines can be assigned directly from the products available at the common intake.
     */
    void showAvailable(List<Option> available) {
        var next = available.stream().map(option -> new Option(tokens.computeIfAbsent(option.recipe(),
                ignored -> tokens.size() + 1), option.recipe(), option.output())).toList();
        options = next;
        group = "";
    }

    void rememberDisplayedChoice(ResourceLocation id) {
        if (!group.isEmpty() && options.stream().anyMatch(option -> option.recipe().equals(id)))
            preferences.put(group, id);
    }

    boolean accepts(ResourceLocation id) {
        return locked == null || locked.equals(id);
    }

    ResourceLocation explicitChoice() { return locked == null ? oneShot : locked; }

    boolean chooseOperation(Level level, UniversalMachineProfile profile, int token, boolean lock) {
        if (expectedOutput != null) return false;
        if (token == 0 && lock && locked != null) {
            locked = null;
            lockToken = 0;
            oneShot = null;
            clearPreview();
            return true;
        }
        for (Option option : options) {
            if (option.token() != token || (!lock && !accepts(option.recipe()))) continue;
            if (lock) {
                var branch = UniversalIntake.branch(level, option.recipe());
                if (!UniversalIntake.catalogContains(level, profile, option.recipe(), branch)) return false;
                lock(option.recipe(), branch);
            } else {
                oneShot = option.recipe();
            }
            return true;
        }
        return false;
    }

    void operationStarted(ResourceLocation id) {
        if (id.equals(oneShot)) expect(null);
    }

    void expect(ResourceLocation id) {
        oneShot = id;
        expectedOutput = null;
        expectedUnits = 0;
    }

    void expectExact(MachineRecipeResult recipe, HolderLookup.Provider registries) {
        oneShot = recipe.id();
        expectedOutput = (CompoundTag) SerializerHelper.saveOversized(registries, recipe.output());
        expectedUnits = recipe.inputs().stream().mapToInt(use -> use.count()).sum();
    }

    boolean hasExactOrder() { return expectedOutput != null; }

    boolean clearExactOrder() {
        if (!hasExactOrder()) return false;
        expect(null);
        return true;
    }

    boolean matchesExactOrder(MachineRecipeResult result, HolderLookup.Provider registries) {
        return oneShot != null && oneShot.equals(result.id())
                && result.inputs().stream().mapToInt(use -> use.count()).sum() == expectedUnits
                && matchesExactOutput(result.output(), registries);
    }

    boolean matchesExactOutput(ItemStack result, HolderLookup.Provider registries) {
        return expectedOutput == null
                || SerializerHelper.parseOversized(registries, expectedOutput).filter(stack -> ItemStack.matches(stack, result)).isPresent();
    }

    ResourceLocation lockId() {
        return locked;
    }

    void shareChoiceWith(UniversalRecipeSelection other) {
        if (!group.isEmpty() && preferences.containsKey(group)) other.preferences.put(group, preferences.get(group));
    }

    void rememberLegacy(ResourceLocation id) {
        legacyPreference = id;
    }

    void inheritIdentifierMode(List<MachineRecipeResult> matches) {
        if (matches.size() < 2) return;
        for (var match : matches) {
            if (match.id().getNamespace().equals("mekanism_magic") && match.id().getPath().startsWith("catalyst/")) {
                preferences.putIfAbsent(groupOf(matches), match.id());
                break;
            }
        }
    }

    void rememberMatchingGroups(List<MachineRecipeResult> matches, ResourceLocation id) {
        if (matches.size() > 1 && matches.stream().anyMatch(match -> match.id().equals(id)))
            preferences.put(groupOf(matches), id);
    }

    CompoundTag save() {
        CompoundTag state = new CompoundTag();
        if (locked != null) {
            state.putString("lock", locked.toString());
            state.putString("branch", lockedBranch.toString());
        }
        if (oneShot != null) state.putString("next_operation", oneShot.toString());
        if (expectedOutput != null) {
            state.put("next_output", expectedOutput.copy());
            state.putInt("next_units", expectedUnits);
        }
        if (legacyPreference != null) state.putString("legacy", legacyPreference.toString());
        CompoundTag saved = new CompoundTag();
        preferences.forEach((key, id) -> saved.putString(key, id.toString()));
        if (!saved.isEmpty()) state.put("groups", saved);
        return state;
    }

    void load(CompoundTag state) {
        clearCandidates();
        clearPreview();
        locked = state.contains("lock") ? ResourceLocation.tryParse(state.getString("lock")) : null;
        var branch = ResourceLocation.tryParse(state.getString("branch"));
        lockedBranch = !state.contains("branch") || branch == null ? UniversalProcessRecipe.DEFAULT_BRANCH : branch;
        oneShot = state.contains("next_operation") ? ResourceLocation.tryParse(state.getString("next_operation")) : null;
        expectedOutput = state.contains("next_output", net.minecraft.nbt.Tag.TAG_COMPOUND) ? state.getCompound("next_output").copy() : null;
        expectedUnits = state.getInt("next_units");
        lockToken = locked == null ? 0 : tokens.computeIfAbsent(locked, ignored -> tokens.size() + 1);
        legacyPreference = state.contains("legacy") ? ResourceLocation.tryParse(state.getString("legacy")) : null;
        preferences.clear();
        CompoundTag saved = state.getCompound("groups");
        for (String key : saved.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(saved.getString(key));
            if (id != null) preferences.put(key, id);
        }
    }

    void track(MekanismContainer menu) {
        menu.track(mekanism.common.inventory.container.sync.SyncableItemStack.create(this::lockedPreview, item -> lockedPreview = item.copy()));
        menu.track(SyncableInt.create(() -> lockToken, value -> lockToken = value));
        menu.track(new SyncableList<Option>(this::options, value -> options = List.copyOf(value)) {
            @Override
            protected int getValueHashCode() {
                int hash = 1;
                for (Option option : options) {
                    hash = 31 * hash + option.token();
                    hash = 31 * hash + ItemStack.hashItemAndComponents(option.output());
                    hash = 31 * hash + option.output().getCount();
                }
                return hash;
            }

            @Override
            protected List<Option> deserializeList(RegistryFriendlyByteBuf buf) {
                return buf.readList(b -> new Option(b.readVarInt(), b.readResourceLocation(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
            }

            @Override
            protected void serializeListElement(RegistryFriendlyByteBuf buf, Option option) {
                buf.writeVarInt(option.token());
                buf.writeResourceLocation(option.recipe());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, option.output());
            }
        });
    }

    void lock(ResourceLocation recipe, ResourceLocation branch) {
        clearCandidates();
        clearPreview();
        locked = recipe;
        lockedBranch = branch;
        lockToken = tokens.computeIfAbsent(recipe, ignored -> tokens.size() + 1);
        expect(null);
    }

    public boolean accepts(ResourceLocation recipe, ResourceLocation branch) {
        return locked == null || locked.equals(recipe) && lockedBranch.equals(branch);
    }
}
