package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.item.crystal.RockCrystalItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.focal.place.ActiveFocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Native focal timing and typed starlight over real inventory blocks, without a stand-in level or world block. */
public final class AstralInternalFocalExecution {
    private static final String RECEIPT = "focal_internal_receipt";
    private AstralInternalFocalExecution() { }
    private record Context(BaseConstellation constellation, boolean focused, int pulses) { }
    private record Plan(RecipeHolder<FocalTransmutationRecipe> holder, Context context, BlockState input) { }

    /** Real crystal attributes are required; paper carrying a constellation component is not a focus crystal. */
    public static Optional<BaseConstellation> crystalConstellation(AstralAdvancedMachineBlockEntity machine) {
        var crystal = machine.stack(42);
        if (crystal.getCount() != 1 || !(crystal.getItem() instanceof RockCrystalItem)
                || crystal.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty()).isEmpty()) return Optional.empty();
        return crystal.getOrDefault(DataComponentsAS.ATTUNED_CONSTELLATION, AttunedConstellationComponent.EMPTY).getConstellation();
    }

    static List<BaseConstellation> ambientConstellations(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.live() || !DayTimeHelper.isNight(machine.server())
                || !MiscUtil.canSeeSky(machine.server(), machine.getBlockPos().above(), false, false, false)) return List.of();
        return crystalConstellation(machine).map(List::of).orElseGet(List::of);
    }

    private static List<Context> contexts(AstralAdvancedMachineBlockEntity machine) {
        List<Context> result = new ArrayList<>();
        for (var packet : machine.receivedPackets()) {
            if (packet == null || packet.constellation() == null || !Float.isFinite(packet.amount()) || packet.amount() <= 0
                    || RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(packet.constellation()) == null
                    || result.stream().anyMatch(context -> context.focused() && context.constellation().equals(packet.constellation()))) continue;
            int pulses = (int) machine.receivedPackets().stream().filter(candidate -> candidate != null
                    && Float.isFinite(candidate.amount()) && candidate.amount() > 0 && packet.constellation().equals(candidate.constellation())).count();
            result.add(new Context(packet.constellation(), true, pulses));
        }
        for (var constellation : ambientConstellations(machine)) result.add(new Context(constellation, false, 1));
        return result;
    }

    private static Optional<BlockState> inputState(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item) || item.getClass() != BlockItem.class
                || !stack.getComponentsPatch().isEmpty()) return Optional.empty();
        var state = item.getBlock().defaultBlockState();
        return plainOutput(state).isEmpty() ? Optional.empty() : Optional.of(state);
    }

    /** An item only represents the block's default state; block entities and non-default properties cannot be conserved. */
    private static Optional<ItemStack> plainOutput(BlockState state) {
        if (state.hasBlockEntity() || !state.isSolid() || !state.getFluidState().isEmpty()
                || state.getBlock().defaultDestroyTime() < 0 || state != state.getBlock().defaultBlockState() || state.getBlock().asItem() == Items.AIR
                || !(state.getBlock().asItem() instanceof BlockItem item) || item.getClass() != BlockItem.class
                || item.getBlock() != state.getBlock()) return Optional.empty();
        return Optional.of(new ItemStack(item));
    }

    private static boolean representable(FocalTransmutationRecipe recipe) {
        if (recipe.getOutputStates().isEmpty()) return false;
        for (var output : recipe.getOutputStates()) if (output.getWeight().asInt() <= 0 || plainOutput(output.data()).isEmpty()) return false;
        return true;
    }

    private static Optional<Plan> plan(AstralAdvancedMachineBlockEntity machine, List<Context> contexts) {
        var input = inputState(machine.stack(58));
        if (input.isEmpty()) return Optional.empty();
        for (var context : contexts) for (var holder : machine.server().getRecipeManager().getAllRecipesFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get())) {
            var recipe = holder.value();
            if (recipe.getClass() != FocalTransmutationRecipe.class) return Optional.empty();
            if (recipe.requiresFocusedStarlight() && !context.focused() || !recipe.isRequiredConstellation(context.constellation())) continue;
            var matching = AstralInternalBlockPredicates.matches(machine.server(), recipe.getInputPredicates(), input.get());
            // An unsupported earlier native condition might be the true first winner. Never skip to a weaker recipe.
            if (matching.isEmpty()) return Optional.empty();
            if (!matching.get()) continue;
            if (!representable(recipe)) return Optional.empty();
            return Optional.of(new Plan(holder, context, input.get()));
        }
        return Optional.empty();
    }

    public static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        if (machine.process().contains(RECEIPT)) { finishEvents(machine); return false; }
        long generation = machine.loadGeneration();
        long now = machine.server().getGameTime();
        if (machine.process().contains("focal_recipe") && now - machine.process().getLong("focal_last_tick") > 20) AstralFocalExecution.clear(machine);
        var contexts = contexts(machine);
        var selection = plan(machine, contexts);
        if (selection.isEmpty()) { machine.status(contexts.isEmpty() ? Status.NO_CONSTELLATION : Status.NO_RECIPE); return false; }
        var selected = selection.get(); var recipe = selected.holder().value();
        String signature = AstralFocalExecution.signature(FocalTransmutationRecipe.CODEC.codec(), recipe, machine);
        var inputs = AstralFocalExecution.inputSnapshot(machine, 58, 59);
        String constellation = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(selected.context().constellation()).toString();
        var state = machine.process();
        if (!selected.holder().id().toString().equals(state.getString("focal_recipe"))
                || !signature.equals(state.getString("focal_signature")) || !constellation.equals(state.getString("focal_constellation"))
                || !inputs.equals(state.getList("focal_inputs", net.minecraft.nbt.Tag.TAG_COMPOUND))) {
            long revision = machine.inputRevision();
            if (!machine.allowStart(selected.holder().id())) return false;
            if (!machine.live() || machine.loadGeneration() != generation || revision != machine.inputRevision()) return false;
            var active = ActiveFocalTransmutationRecipe.create(selected.holder(), selected.context().constellation(), machine.getBlockPos(), now);
            var event = new RecipeEvent.FocalTransmutation.Start(active); NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled() || !machine.mayWork() || machine.loadGeneration() != generation || revision != machine.inputRevision()
                    || !inputs.equals(AstralFocalExecution.inputSnapshot(machine, 58, 59))) { machine.status(Status.CANCELED); return false; }
            var next = state.copy(); next.putString("focal_recipe", selected.holder().id().toString()); next.putString("focal_signature", signature);
            next.putString("focal_constellation", constellation); next.put("focal_inputs", inputs.copy());
            next.putInt("focal_progress", 0); next.putLong("focal_last_tick", now); machine.state(next);
        }
        if (!machine.hasOutputSpace()) { machine.status(Status.OUTPUT_FULL); return false; }
        long revision = machine.inputRevision();
        if (!machine.payWork()) return false;
        var fresh = plan(machine, contexts(machine));
        if (!machine.mayWork() || machine.loadGeneration() != generation || revision != machine.inputRevision()
                || !inputs.equals(AstralFocalExecution.inputSnapshot(machine, 58, 59)) || fresh.isEmpty()
                || fresh.get().holder().value() != recipe || !fresh.get().context().equals(selected.context())
                || !signature.equals(AstralFocalExecution.signature(FocalTransmutationRecipe.CODEC.codec(), recipe, machine))) {
            machine.refundWork(); return false;
        }
        int duration = Math.max(1, recipe.getDuration());
        int progress = (int) Math.min(duration, (long) machine.process().getInt("focal_progress") + selected.context().pulses());
        machine.progress(progress, duration); machine.status(Status.PROCESSING);
        if (progress < duration) {
            var next = machine.process().copy(); next.putInt("focal_progress", progress); next.putLong("focal_last_tick", now); machine.state(next); return true;
        }
        // Validate the entire weighted state family before selecting. The native weighted draw happens exactly
        // once, immediately before the shared journal owns both the physical debit and concrete paid result.
        BlockState outputState = recipe.getOutputState(machine.random());
        var output = plainOutput(outputState);
        if (output.isEmpty()) { machine.refundWork(); return false; }
        var remaining = machine.stack(58); remaining.shrink(1);
        var receipt = new CompoundTag(); receipt.putString("recipe", selected.holder().id().toString());
        receipt.putString("constellation", constellation); receipt.putInt("duration", duration);
        receipt.put("input", NbtUtils.writeBlockState(selected.input())); receipt.put("output", NbtUtils.writeBlockState(outputState));
        receipt.put("definition", FocalTransmutationRecipe.CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, machine.server().registryAccess()), recipe).getOrThrow());
        var next = AstralFocalExecution.clearState(machine.process()); next.put(RECEIPT, receipt);
        next.putString("completed_recipe", selected.holder().id().toString());
        var completed = new CompoundTag(); completed.putString("kind", "focal_internal_transmutation");
        completed.put("input", receipt.getCompound("input").copy()); completed.put("output", receipt.getCompound("output").copy());
        next.put("completed_receipt", completed);
        boolean paid = machine.commit(Map.of(58, remaining), List.of(output.get()), Map.of(), Map.of(), Map.of(), next);
        if (!paid) machine.refundWork();
        else if (machine.live() && machine.loadGeneration() == generation && !machine.hasUnsettledJournal()) finishEvents(machine);
        return paid;
    }

    /** Native focal End has no player field. A settled physical journal is sufficient, including old actor-tagged receipts. */
    public static void finishEvents(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.live() || machine.hasUnsettledJournal() || !machine.process().contains(RECEIPT)) return;
        var receipt = machine.process().getCompound(RECEIPT).copy();
        var id = ResourceLocation.tryParse(receipt.getString("recipe"));
        var constellationId = ResourceLocation.tryParse(receipt.getString("constellation"));
        var constellation = constellationId == null ? null : RegistriesAS.REGISTRY_CONSTELLATIONS.get(constellationId);
        var definition = FocalTransmutationRecipe.CODEC.codec().parse(RegistryOps.create(NbtOps.INSTANCE, machine.server().registryAccess()), receipt.get("definition")).result();
        if (id == null || constellation == null || definition.isEmpty()) { machine.status(Status.INPUT_CHANGED); return; }
        var next = machine.process().copy(); next.remove(RECEIPT); machine.state(next);
        var active = ActiveFocalTransmutationRecipe.create(new RecipeHolder<>(id, definition.get()), constellation, machine.getBlockPos(), machine.server().getGameTime());
        active.tick(machine.server().getGameTime(), Math.max(1, receipt.getInt("duration")));
        NeoForge.EVENT_BUS.post(new RecipeEvent.FocalTransmutation.End(active));
    }
}
