package com.example.mekanismmagic.integration.astralsorcery;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Pure, bounded interpretation of native predicates which refer only to one retained default block state. */
public final class AstralInternalBlockPredicates {
    private AstralInternalBlockPredicates() { }

    /** Native FocalTransmutationRecipe ORs its top-level predicates; unsupported conditions never become false. */
    public static Optional<Boolean> matches(ServerLevel level, List<BlockPredicate> predicates, BlockState input) {
        return matches(level.registryAccess(), predicates, input);
    }

    public static Optional<Boolean> matches(HolderLookup.Provider registries, List<BlockPredicate> predicates, BlockState input) {
        return inventoryPredicate(registries, predicates).map(test -> test.test(input));
    }

    /** Prevalidate the whole OR expression before scanning the registry for real item variants. */
    public static Optional<Predicate<BlockState>> inventoryPredicate(HolderLookup.Provider registries, List<BlockPredicate> predicates) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var conditions = new ArrayList<JsonElement>();
        for (var predicate : predicates) {
            try {
                var encoded = BlockPredicate.CODEC.encodeStart(ops, predicate).result();
                // Evaluating the syntax on a neutral state checks every branch, even when an earlier
                // branch would match. A condition that reads an adjacent block always stays native.
                if (encoded.isEmpty() || evaluate(encoded.get(), Blocks.STONE.defaultBlockState(), 0).isEmpty()) return Optional.empty();
                conditions.add(encoded.get());
            } catch (RuntimeException unsupported) {
                return Optional.empty();
            }
        }
        return Optional.of(state -> conditions.stream().anyMatch(condition -> evaluate(condition, state, 0).orElse(false)));
    }

    private static Optional<Boolean> evaluate(JsonElement encoded, BlockState state, int depth) {
        if (depth > 32 || !encoded.isJsonObject()) return Optional.empty();
        JsonObject json = encoded.getAsJsonObject();
        if (!json.has("type") || !json.get("type").isJsonPrimitive() || !zeroOffset(json)) return Optional.empty();
        String type = json.get("type").getAsString();
        return switch (type) {
            case "minecraft:matching_blocks" -> matchingSet(json.get("blocks"), state, false);
            case "minecraft:matching_block_tag" -> {
                if (!json.has("tag") || !json.get("tag").isJsonPrimitive()) yield Optional.empty();
                var id = ResourceLocation.tryParse(json.get("tag").getAsString());
                yield id == null ? Optional.empty() : Optional.of(state.is(TagKey.create(Registries.BLOCK, id)));
            }
            case "minecraft:matching_fluids" -> matchingSet(json.get("fluids"), state, true);
            case "minecraft:any_of", "minecraft:all_of" -> {
                if (!json.has("predicates") || !json.get("predicates").isJsonArray()
                        || json.getAsJsonArray("predicates").size() > 256) yield Optional.empty();
                boolean value = type.equals("minecraft:all_of");
                for (var child : json.getAsJsonArray("predicates")) {
                    var evaluated = evaluate(child, state, depth + 1);
                    if (evaluated.isEmpty()) yield Optional.empty();
                    value = type.equals("minecraft:all_of") ? value && evaluated.get() : value || evaluated.get();
                }
                yield Optional.of(value);
            }
            case "minecraft:not" -> {
                if (!json.has("predicate")) yield Optional.empty();
                yield evaluate(json.get("predicate"), state, depth + 1).map(value -> !value);
            }
            default -> Optional.empty();
        };
    }

    private static boolean zeroOffset(JsonObject json) {
        if (!json.has("offset")) return true;
        if (!json.get("offset").isJsonArray() || json.getAsJsonArray("offset").size() != 3) return false;
        try {
            for (var coordinate : json.getAsJsonArray("offset")) if (!coordinate.isJsonPrimitive() || coordinate.getAsDouble() != 0D) return false;
            return true;
        } catch (RuntimeException invalid) { return false; }
    }

    private static Optional<Boolean> matchingSet(JsonElement encoded, BlockState state, boolean fluid) {
        if (encoded == null) return Optional.empty();
        if (encoded.isJsonArray()) {
            boolean result = false;
            for (var entry : encoded.getAsJsonArray()) {
                var matching = matchingSet(entry, state, fluid);
                if (matching.isEmpty()) return Optional.empty();
                result |= matching.get();
            }
            return Optional.of(result);
        }
        if (!encoded.isJsonPrimitive() || !encoded.getAsJsonPrimitive().isString()) return Optional.empty();
        String name = encoded.getAsString(); boolean tag = name.startsWith("#");
        var id = ResourceLocation.tryParse(tag ? name.substring(1) : name);
        if (id == null) return Optional.empty();
        if (fluid) return Optional.of(tag ? state.getFluidState().is(TagKey.create(Registries.FLUID, id))
                : BuiltInRegistries.FLUID.getOptional(id).filter(state.getFluidState()::is).isPresent());
        return Optional.of(tag ? state.is(TagKey.create(Registries.BLOCK, id))
                : BuiltInRegistries.BLOCK.getOptional(id).filter(state::is).isPresent());
    }
}
