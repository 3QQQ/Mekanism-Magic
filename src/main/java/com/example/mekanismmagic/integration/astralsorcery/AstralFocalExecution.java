package com.example.mekanismmagic.integration.astralsorcery;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.focal.node.BasicFocalPointNode;
import hellfirepvp.astralsorcery.common.lib.DataAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.focal.drop.FocalCombineRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.ActiveFocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationCraftingInput;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import mekanism.api.security.IBlockSecurityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Real focal positions/predicates and exact input quantities; no display-item or item-entity surrogate. */
public final class AstralFocalExecution {
    private AstralFocalExecution() { }
    private record Epoch(long load, long material) { }
    private static final Map<AstralAdvancedMachineBlockEntity, Epoch> EPOCHS = new java.util.WeakHashMap<>();
    /** A physical withdrawal/reinsertion invalidates uncommitted work, but never a paid world receipt. */
    public static void materialChanged(AstralAdvancedMachineBlockEntity m) {
        if (m.process().contains("focal_recipe")) { m.state(clearState(m.process())); m.progress(0, 1); }
    }
    public record Combination(RecipeHolder<FocalCombineRecipe> holder, int[] debit, BaseConstellation constellation) { }
    private record Transmutation(RecipeHolder<FocalTransmutationRecipe> holder, BaseConstellation constellation, int pulses) { }
    public static boolean tick(AstralAdvancedMachineBlockEntity m) {
        Epoch previous = EPOCHS.put(m, new Epoch(m.loadGeneration(), m.materialRevision()));
        if (previous != null && previous.load() == m.loadGeneration() && previous.material() != m.materialRevision()) materialChanged(m);
        if (m.process().contains("focal_world_receipt")) return finishWorld(m);
        if (m.isInternalMode() && m.kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION) return AstralInternalFocalExecution.tick(m);
        return m.kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION ? transmute(m) : combine(m);
    }
    /** Same real-column/constellation gate used before native focus crystal nodes receive their attributes. */
    public static boolean hasEligibleFocus(AstralAdvancedMachineBlockEntity m, BaseConstellation constellation) {
        return m.live() && constellation != null && DataAS.DOMAIN_AS.getData(m.server(), DataAS.KEY_FOCAL_POINT_DATA)
                .getNode(m.getBlockPos()).filter(node -> constellation.equals(node.getConstellation())).isPresent();
    }
    private static List<BaseConstellation> ambientConstellations(AstralAdvancedMachineBlockEntity m) {
        if (m.isInternalMode()) return AstralInternalFocalExecution.ambientConstellations(m);
        if (!DayTimeHelper.isNight(m.server()) || !MiscUtil.canSeeSky(m.server(), m.getBlockPos().above(), false, false, false)) return List.of();
        return DataAS.DOMAIN_AS.getData(m.server(), DataAS.KEY_FOCAL_POINT_DATA).getNodesNear(m.getBlockPos(), 5).stream()
                .filter(node -> node.getClass() == BasicFocalPointNode.class
                        && Math.abs(node.getPos().x() - m.getBlockPos().getX()) <= 3
                        && Math.abs(node.getPos().z() - m.getBlockPos().getZ()) <= 3)
                .map(node -> node.getConstellation()).distinct().toList();
    }
    public static Optional<Combination> planCombination(AstralAdvancedMachineBlockEntity m) {
        var available = new ArrayList<ItemStack>(); for (int role = 0; role < 9; role++) available.add(m.stack(role));
        for (BaseConstellation constellation : ambientConstellations(m)) {
            for (var holder : m.server().getRecipeManager().getAllRecipesFor(RecipeTypesAS.FOCAL_COMBINE_TYPE.get())) {
                FocalCombineRecipe recipe = holder.value();
                // A custom first matching recipe cannot be evaluated without its real entity API.
                // Do not bypass an unknown definition to manufacture a later simpler result.
                if (recipe.getClass() != FocalCombineRecipe.class) return Optional.empty();
                if (!recipe.isRequiredConstellation(constellation) || recipe.getInputs().isEmpty()) continue;
                int[] capacity = available.stream().mapToInt(ItemStack::getCount).toArray(), needs = new int[recipe.getInputs().size()]; Arrays.fill(needs, 1);
                boolean[][] accepted = new boolean[needs.length][9];
                for (int d = 0; d < needs.length; d++) for (int slot = 0; slot < 9; slot++) accepted[d][slot] = recipe.getInputs().get(d).test(available.get(slot));
                var allocation = allocate(capacity, needs, accepted);
                if (allocation.isPresent()) return Optional.of(new Combination(holder, allocation.get(), constellation));
            }
        }
        return Optional.empty();
    }
    private static boolean combine(AstralAdvancedMachineBlockEntity m) {
        var selected = planCombination(m);
        if (selected.isEmpty()) { clear(m); m.status(ambientConstellations(m).isEmpty() ? Status.NO_CONSTELLATION : Status.NO_RECIPE); return false; }
        var plan = selected.get(); var recipe = plan.holder().value();
        String signature = signature(FocalCombineRecipe.CODEC.codec(), recipe, m);
        ListTag inputs = inputSnapshot(m, 0, 9);
        String constellation = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(plan.constellation()).toString();
        var state = m.process();
        if (!plan.holder().id().toString().equals(state.getString("focal_recipe")) || !signature.equals(state.getString("focal_signature"))
                || !constellation.equals(state.getString("focal_constellation")) || !inputs.equals(state.getList("focal_inputs", net.minecraft.nbt.Tag.TAG_COMPOUND))) {
            long revision = m.inputRevision();
            if (!m.allowStart(plan.holder().id()) || !m.mayWork() || revision != m.inputRevision() || !inputs.equals(inputSnapshot(m, 0, 9))) return false;
            var next = state.copy(); next.putString("focal_recipe", plan.holder().id().toString()); next.putString("focal_signature", signature);
            next.putString("focal_constellation", constellation); next.put("focal_inputs", inputs.copy()); next.putInt("focal_progress", 0); m.state(next);
        }
        if (!m.hasOutputSpace()) { m.status(Status.OUTPUT_FULL); return false; }
        long revision = m.inputRevision(); if (!m.payWork()) return false;
        var fresh = planCombination(m);
        if (!m.mayWork() || revision != m.inputRevision() || !inputs.equals(inputSnapshot(m, 0, 9)) || fresh.isEmpty()
                || fresh.get().holder().value() != recipe || !signature.equals(signature(FocalCombineRecipe.CODEC.codec(), recipe, m))) { m.refundWork(); return false; }
        int duration = Math.max(1, recipe.getDuration()), tick = m.process().getInt("focal_progress") + 1;
        m.progress(tick, duration); m.status(Status.PROCESSING);
        if (tick < duration) { var next = m.process().copy(); next.putInt("focal_progress", tick); m.state(next); return true; }
        Map<Integer, ItemStack> after = new LinkedHashMap<>();
        for (int role = 0; role < 9; role++) if (plan.debit()[role] > 0) { var stack = m.stack(role); stack.shrink(plan.debit()[role]); after.put(role, stack); }
        var next = clearState(m.process()); next.putString("completed_recipe", plan.holder().id().toString());
        CompoundTag receipt = new CompoundTag(); receipt.putString("kind", "focal_combine"); receipt.putString("constellation", constellation); receipt.putInt("duration", duration); next.put("completed_receipt", receipt);
        boolean paid = m.commit(after, recipe.getOutputs().stream().map(ItemStack::copy).toList(), Map.of(), Map.of(), Map.of(), next);
        if (!paid) m.refundWork(); return paid;
    }
    private static Optional<Transmutation> planTransmutation(AstralAdvancedMachineBlockEntity m) {
        BlockPos target = m.target();
        if (!m.server().hasChunkAt(target) || m.server().isOutsideBuildHeight(target) || !m.server().getWorldBorder().isWithinBounds(target)
                || m.server().getBlockEntity(target) != null) return Optional.empty();
        // Native focused transmission advances once per received packet, not by packet.amount.
        for (var packet : m.receivedPackets()) {
            if (packet == null || !Float.isFinite(packet.amount()) || packet.amount() <= 0 || packet.constellation() == null) continue;
            var input = new FocalTransmutationCraftingInput(packet.constellation(), m.server(), target, true);
            var holder = m.server().getRecipeManager().getRecipeFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get(), input, m.server());
            if (holder.isEmpty()) continue; if (holder.get().value().getClass() != FocalTransmutationRecipe.class) return Optional.empty();
            int pulses = (int) m.receivedPackets().stream().filter(p -> p != null && p.amount() > 0 && p.constellation().equals(packet.constellation())).count();
            return Optional.of(new Transmutation(holder.get(), packet.constellation(), Math.max(1, pulses)));
        }
        if (!MiscUtil.canSeeSky(m.server(), target.above(), false, false, false)) return Optional.empty();
        for (BaseConstellation constellation : ambientConstellations(m)) {
            var input = new FocalTransmutationCraftingInput(constellation, m.server(), target, false);
            var holder = m.server().getRecipeManager().getRecipeFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get(), input, m.server());
            if (holder.isPresent()) return holder.get().value().getClass() == FocalTransmutationRecipe.class
                    ? Optional.of(new Transmutation(holder.get(), constellation, 1)) : Optional.empty();
        }
        return Optional.empty();
    }
    private static boolean permitted(AstralAdvancedMachineBlockEntity m, ServerPlayer player, BlockPos target) {
        return player != null && m.server().hasChunkAt(target) && !m.server().isOutsideBuildHeight(target)
                && m.server().getWorldBorder().isWithinBounds(target) && m.server().mayInteract(player, target)
                && IBlockSecurityUtils.INSTANCE.canAccess(player, m.server(), target, m.server().getBlockEntity(target));
    }
    private static boolean transmute(AstralAdvancedMachineBlockEntity m) {
        long now = m.server().getGameTime();
        if (m.process().contains("focal_recipe") && now - m.process().getLong("focal_last_tick") > 20) clear(m);
        if (!permitted(m, m.operator(), m.target())) { m.status(Status.NO_PLAYER); return false; }
        var selected = planTransmutation(m); if (selected.isEmpty()) { m.status(Status.NO_CONSTELLATION); return false; }
        var plan = selected.get(); var recipe = plan.holder().value();
        String signature = signature(FocalTransmutationRecipe.CODEC.codec(), recipe, m); BlockState before = m.server().getBlockState(m.target());
        String constellation = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(plan.constellation()).toString(); var state = m.process();
        CompoundTag blockTag = net.minecraft.nbt.NbtUtils.writeBlockState(before);
        if (!plan.holder().id().toString().equals(state.getString("focal_recipe")) || !signature.equals(state.getString("focal_signature"))
                || !constellation.equals(state.getString("focal_constellation")) || !blockTag.equals(state.getCompound("focal_target"))) {
            var active = ActiveFocalTransmutationRecipe.create(plan.holder(), plan.constellation(), m.target(), now);
            var event = new RecipeEvent.FocalTransmutation.Start(active); long revision = m.inputRevision();
            if (!m.allowStart(plan.holder().id())) return false; NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled() || !m.mayWork() || revision != m.inputRevision() || m.server().getBlockState(m.target()) != before) { m.status(Status.CANCELED); return false; }
            var next = state.copy(); next.putString("focal_recipe", plan.holder().id().toString()); next.putString("focal_signature", signature);
            next.putString("focal_constellation", constellation); next.put("focal_target", blockTag); next.putInt("focal_progress", 0); next.putLong("focal_last_tick", now); m.state(next);
        }
        long revision = m.inputRevision(); if (!m.payWork()) return false;
        var fresh = planTransmutation(m);
        if (!m.mayWork() || revision != m.inputRevision() || !permitted(m, m.operator(), m.target()) || m.server().getBlockState(m.target()) != before
                || fresh.isEmpty() || fresh.get().holder().value() != recipe || !signature.equals(signature(FocalTransmutationRecipe.CODEC.codec(), recipe, m))) { m.refundWork(); return false; }
        int duration = Math.max(1, recipe.getDuration()), tick = Math.min(duration, m.process().getInt("focal_progress") + plan.pulses());
        m.progress(tick, duration); m.status(Status.PROCESSING);
        if (tick < duration) { var next = m.process().copy(); next.putInt("focal_progress", tick); next.putLong("focal_last_tick", now); m.state(next); return true; }
        BlockState result = recipe.getOutputState(m.random());
        CompoundTag receipt = new CompoundTag(); receipt.put("before", blockTag); receipt.put("after", net.minecraft.nbt.NbtUtils.writeBlockState(result));
        receipt.putLong("target", m.target().asLong()); receipt.putString("recipe", plan.holder().id().toString()); receipt.putString("constellation", constellation);
        receipt.put("definition", FocalTransmutationRecipe.CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), recipe).getOrThrow());
        var next = clearState(m.process()); next.put("focal_world_receipt", receipt);
        boolean paid = m.commit(Map.of(), List.of(), Map.of(), Map.of(), Map.of(), next);
        if (!paid) { m.refundWork(); return false; }
        if (m.live() && !m.hasUnsettledJournal()) finishWorld(m); return true;
    }
    private static boolean finishWorld(AstralAdvancedMachineBlockEntity m) {
        if (!m.live() || m.hasUnsettledJournal()) return false;
        var receipt = m.process().getCompound("focal_world_receipt").copy(); BlockPos target = BlockPos.of(receipt.getLong("target"));
        if (!permitted(m, m.operator(), target)) { m.status(Status.NO_PLAYER); return false; }
        BlockState before = net.minecraft.nbt.NbtUtils.readBlockState(m.server().registryAccess().lookupOrThrow(Registries.BLOCK), receipt.getCompound("before"));
        BlockState after = net.minecraft.nbt.NbtUtils.readBlockState(m.server().registryAccess().lookupOrThrow(Registries.BLOCK), receipt.getCompound("after"));
        BlockState current = m.server().getBlockState(target);
        if (current != before && current != after || m.server().getBlockEntity(target) != null) { m.status(Status.INPUT_CHANGED); return false; }
        if (current == before && current != after) {
            if (!m.server().setBlock(target, after, 3) || !m.live() || m.hasUnsettledJournal() || m.server().getBlockState(target) != after) return false;
        }
        var next = m.process().copy(); next.remove("focal_world_receipt"); m.state(next);
        // The native end event can carry a genuine active state without any original tile or entity.
        var recipe = FocalTransmutationRecipe.CODEC.codec().parse(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), receipt.get("definition")).result();
        ResourceLocation id = ResourceLocation.tryParse(receipt.getString("recipe")), cst = ResourceLocation.tryParse(receipt.getString("constellation"));
        if (recipe.isPresent() && id != null && cst != null) {
            var active = ActiveFocalTransmutationRecipe.create(new RecipeHolder<>(id, recipe.get()), RegistriesAS.REGISTRY_CONSTELLATIONS.get(cst), target, m.server().getGameTime());
            active.tick(m.server().getGameTime(), Math.max(1, recipe.get().getDuration())); NeoForge.EVENT_BUS.post(new RecipeEvent.FocalTransmutation.End(active));
        }
        return true;
    }
    static ListTag inputSnapshot(AstralAdvancedMachineBlockEntity m, int first, int lastExclusive) {
        ListTag snapshots = new ListTag(); for (int role = first; role < lastExclusive; role++) snapshots.add(m.stack(role).saveOptional(m.server().registryAccess())); return snapshots;
    }
    static CompoundTag clearState(CompoundTag state) {
        var next = state.copy(); for (String key : List.of("focal_recipe", "focal_signature", "focal_constellation", "focal_inputs", "focal_progress", "focal_last_tick", "focal_target")) next.remove(key); return next;
    }
    static void clear(AstralAdvancedMachineBlockEntity m) { if (m.process().contains("focal_recipe")) { m.state(clearState(m.process())); m.progress(0, 1); } }
    static <T> String signature(Codec<T> codec, T value, AstralAdvancedMachineBlockEntity m) {
        JsonElement definition = codec.encodeStart(RegistryOps.create(JsonOps.INSTANCE, m.server().registryAccess()), value).getOrThrow();
        JsonObject fingerprint = new JsonObject(); fingerprint.add("definition", definition);
        JsonArray resolved = new JsonArray();
        if (value instanceof FocalCombineRecipe recipe) for (var ingredient : recipe.getInputs()) resolved.add(resolvedItems(Arrays.asList(ingredient.getItems()), m));
        if (value instanceof hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe recipe) {
            for (var ingredient : recipe.getGrid().getInputs()) resolved.add(resolvedItems(ingredient.getItems().toList(), m));
            for (var ingredient : recipe.getGrid().getRelayInputs()) resolved.add(resolvedItems(ingredient.getItems().toList(), m));
            for (var ingredient : recipe.getRequiredAdditionalInputs()) resolved.add(resolvedItems(Arrays.asList(ingredient.ingredient().getItems()), m));
        }
        fingerprint.add("resolved_inputs", resolved);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical(fingerprint).toString().getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static JsonArray resolvedItems(List<ItemStack> items, AstralAdvancedMachineBlockEntity m) {
        JsonArray result = new JsonArray(); items.stream().filter(stack -> !stack.isEmpty()).map(stack -> canonical(ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, m.server().registryAccess()), stack).getOrThrow()))
                .sorted(java.util.Comparator.comparing(JsonElement::toString)).forEach(result::add); return result;
    }
    private static JsonElement canonical(JsonElement element) {
        if (element.isJsonObject()) { JsonObject result = new JsonObject(); element.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> result.add(e.getKey(), canonical(e.getValue()))); return result; }
        if (element.isJsonArray()) { JsonArray result = new JsonArray(); element.getAsJsonArray().forEach(e -> result.add(canonical(e))); return result; }
        return element.deepCopy();
    }
    /** Integral max-flow: overlapping ingredient/tag groups cannot spend the same material twice. */
    static Optional<int[]> allocate(int[] capacity, int[] needs, boolean[][] eligible) {
        int source = capacity.length + needs.length, sink = source + 1, required = 0; int[][] flow = new int[sink + 1][sink + 1];
        for (int i = 0; i < capacity.length; i++) { if (capacity[i] < 0) return Optional.empty(); flow[source][i] = capacity[i]; }
        for (int d = 0; d < needs.length; d++) {
            if (needs[d] <= 0 || required > Integer.MAX_VALUE - needs[d]) return Optional.empty(); required += needs[d]; flow[capacity.length + d][sink] = needs[d];
            for (int i = 0; i < capacity.length; i++) if (eligible[d][i]) flow[i][capacity.length + d] = Math.min(capacity[i], needs[d]);
        }
        int paid = 0; int[] parent = new int[sink + 1];
        while (paid < required) {
            Arrays.fill(parent, -1); parent[source] = source; var queue = new ArrayDeque<Integer>(); queue.add(source);
            while (!queue.isEmpty() && parent[sink] < 0) { int node = queue.remove(); for (int other = 0; other <= sink; other++) if (parent[other] < 0 && flow[node][other] > 0) { parent[other] = node; queue.add(other); } }
            if (parent[sink] < 0) return Optional.empty(); int amount = required - paid;
            for (int node = sink; node != source; node = parent[node]) amount = Math.min(amount, flow[parent[node]][node]);
            for (int node = sink; node != source; node = parent[node]) { flow[parent[node]][node] -= amount; flow[node][parent[node]] += amount; } paid += amount;
        }
        int[] result = new int[capacity.length]; for (int i = 0; i < capacity.length; i++) result[i] = capacity[i] - flow[source][i]; return Optional.of(result);
    }
}
