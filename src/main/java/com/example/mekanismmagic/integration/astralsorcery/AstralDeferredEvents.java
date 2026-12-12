package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.AdvancementsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.research.ResearchHelper;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import hellfirepvp.astralsorcery.common.research.ResearchMessageHelper;
import hellfirepvp.astralsorcery.common.research.ResearchTier;
import hellfirepvp.astralsorcery.common.util.RecipeUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.advancements.CriteriaTriggers;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;

import java.util.Arrays;
import java.util.UUID;

/** Paid completion events survive a normal save between slot listeners without firing twice. */
public final class AstralDeferredEvents {
    static final String RESEARCH_REWARDS = "research_rewards", ATTUNEMENT_REWARDS = "item_attunement_rewards";
    static final String TOOL_BREAK_REWARDS = "tool_break_rewards", TOOL_DURABILITY_REWARDS = "tool_durability_rewards";
    private AstralDeferredEvents() { }
    /** Merge idempotent research progress by its original real recipient, never by the next GUI visitor. */
    public static void queueResearch(CompoundTag next, UUID actor, ResearchTier tier) {
        if (actor == null || tier == null) return;
        var rewards = next.getList(RESEARCH_REWARDS, Tag.TAG_COMPOUND).copy();
        for (int index = 0; index < rewards.size(); index++) {
            var reward = rewards.getCompound(index);
            if (!reward.hasUUID("actor") || !actor.equals(reward.getUUID("actor"))) continue;
            var previous = researchTier(reward.getString("tier"));
            if (previous != null && !tier.isThisLater(previous)) return;
            rewards.remove(index); break;
        }
        var reward = new CompoundTag(); reward.putUUID("actor", actor); reward.putString("tier", tier.getSerializedName());
        rewards.add(reward); next.put(RESEARCH_REWARDS, rewards);
    }
    public static void queueAttunement(AstralAdvancedMachineBlockEntity machine, CompoundTag next, ResourceLocation constellation, ItemStack result) {
        UUID actor = machine.boundOperatorId();
        if (actor == null || constellation == null || result.isEmpty()) return;
        var reward = new CompoundTag(); reward.putUUID("actor", actor); reward.putString("constellation", constellation.toString());
        reward.put("result", result.save(machine.server().registryAccess())); queueLatest(next, ATTUNEMENT_REWARDS, reward);
    }
    public static void queueChiselBreak(AstralAdvancedMachineBlockEntity machine, CompoundTag next, ItemStack brokenTool) {
        var reward = toolReward(machine, brokenTool);
        if (reward != null) queueLatest(next, TOOL_BREAK_REWARDS, reward);
    }
    public static void queueChiselDurability(AstralAdvancedMachineBlockEntity machine, CompoundTag next, ItemStack toolBefore, int newDamage) {
        var reward = toolReward(machine, toolBefore);
        if (reward != null) { reward.putInt("damage", newDamage); queueLatest(next, TOOL_DURABILITY_REWARDS, reward); }
    }
    private static CompoundTag toolReward(AstralAdvancedMachineBlockEntity machine, ItemStack tool) {
        if (machine.boundOperatorId() == null || tool.isEmpty()) return null;
        var reward = new CompoundTag(); reward.putUUID("actor", machine.boundOperatorId());
        reward.put("tool", tool.save(machine.server().registryAccess())); return reward;
    }
    private static void queueLatest(CompoundTag next, String key, CompoundTag reward) {
        var rewards = next.getList(key, Tag.TAG_COMPOUND).copy();
        // Optional personal observations must not grow once per unattended stroke or per custom item component.
        // Actual material/result/durability accounting remains exact in the shared paid resource journal.
        rewards.removeIf(raw -> {
            var old = (CompoundTag) raw;
            return old.hasUUID("actor") && old.getUUID("actor").equals(reward.getUUID("actor"))
                    && (!key.equals(ATTUNEMENT_REWARDS) || old.getString("constellation").equals(reward.getString("constellation")));
        });
        rewards.add(reward); next.put(key, rewards);
    }
    private static ResearchTier researchTier(String name) {
        return Arrays.stream(ResearchTier.values()).filter(tier -> tier.getSerializedName().equals(name)).findFirst().orElse(null);
    }
    public static void flush(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.live() || machine.hasUnsettledJournal()) return;
        long generation = machine.loadGeneration();
        var process = machine.process();
        if (process.contains("liquid_end_id")) {
            ResourceLocation id = ResourceLocation.tryParse(process.getString("liquid_end_id"));
            CompoundTag definition = process.getCompound("liquid_end_definition").copy();
            var next = process.copy(); next.remove("liquid_end_id"); next.remove("liquid_end_definition"); machine.state(next);
            if (id != null) LiquidStarlightRecipe.CODEC.codec().parse(RegistryOps.create(NbtOps.INSTANCE, machine.server().registryAccess()), definition)
                    .result().ifPresent(recipe -> NeoForge.EVENT_BUS.post(new RecipeEvent.LiquidStarlight.End(new RecipeHolder<>(id, recipe))));
        }
        if (!stable(machine, generation)) return;
        finishLumenDiscoveries(machine);
        if (!stable(machine, generation)) return;
        finishResearch(machine);
        if (!stable(machine, generation)) return;
        finishAttunements(machine);
        if (!stable(machine, generation)) return;
        finishChiselBreaks(machine);
        if (!stable(machine, generation)) return;
        if (stable(machine, generation)) AstralAttunementExecution.finishEvents(machine);
        if (stable(machine, generation)) AstralChiselingExecution.finishEvents(machine);
        if (stable(machine, generation)) AstralTreeExecution.finishWorldSteps(machine);
        if (stable(machine, generation)) AstralAltarExecution.finishEvents(machine);
        if (stable(machine, generation) && machine.process().contains("completed_recipe")) {
            ResourceLocation id = ResourceLocation.tryParse(machine.process().getString("completed_recipe"));
            var receipt = machine.process().getCompound("completed_receipt").copy();
            var next = machine.process().copy(); next.remove("completed_recipe"); next.remove("completed_receipt"); machine.state(next);
            if (id != null) NeoForge.EVENT_BUS.post(new AstralAdvancedCompletedEvent(machine, id, receipt));
        }
    }
    private static boolean stable(AstralAdvancedMachineBlockEntity machine, long generation) {
        return machine.live() && !machine.hasUnsettledJournal() && machine.loadGeneration() == generation;
    }
    private static net.minecraft.server.level.ServerPlayer recipient(AstralAdvancedMachineBlockEntity machine, CompoundTag reward, String key) {
        var player = reward.hasUUID(key) ? machine.server().getServer().getPlayerList().getPlayer(reward.getUUID(key)) : null;
        return machine.canRewardFor(player) ? player : null;
    }
    private static void removeReward(AstralAdvancedMachineBlockEntity machine, String key, CompoundTag reward) {
        var next = machine.process().copy(); var rewards = next.getList(key, Tag.TAG_COMPOUND).copy(); rewards.remove(reward);
        if (rewards.isEmpty()) next.remove(key); else next.put(key, rewards); machine.state(next);
    }
    private static void finishResearch(AstralAdvancedMachineBlockEntity machine) {
        long generation = machine.loadGeneration();
        var rewards = machine.process().getList(RESEARCH_REWARDS, Tag.TAG_COMPOUND).copy();
        for (var raw : rewards) {
            if (!stable(machine, generation)) return;
            var reward = (CompoundTag) raw; var actor = recipient(machine, reward, "actor"); var tier = researchTier(reward.getString("tier"));
            if (actor == null || tier == null) continue;
            var progress = ResearchManager.getProgress(actor, LogicalSide.SERVER);
            if (!progress.isValid()) continue;
            removeReward(machine, RESEARCH_REWARDS, reward);
            var before = progress.getTierReached();
            if (tier.isThisLater(before) && ResearchHelper.setResearchProgress(actor, tier)) ResearchMessageHelper.sendResearchTierDiscovery(actor, before, progress.getTierReached());
        }
    }
    private static void finishAttunements(AstralAdvancedMachineBlockEntity machine) {
        long generation = machine.loadGeneration();
        var rewards = machine.process().getList(ATTUNEMENT_REWARDS, Tag.TAG_COMPOUND).copy();
        for (var raw : rewards) {
            if (!stable(machine, generation)) return;
            var reward = (CompoundTag) raw; var actor = recipient(machine, reward, "actor");
            var id = ResourceLocation.tryParse(reward.getString("constellation"));
            var constellation = id == null ? null : RegistriesAS.REGISTRY_CONSTELLATIONS.get(id);
            var result = ItemStack.parseOptional(machine.server().registryAccess(), reward.getCompound("result"));
            if (actor == null || constellation == null || result.isEmpty()) continue;
            removeReward(machine, ATTUNEMENT_REWARDS, reward);
            AdvancementsAS.ITEM_ATTUNEMENT.get().trigger(actor, constellation, result);
        }
    }
    public static void finishChiselBreaks(AstralAdvancedMachineBlockEntity machine) {
        if (!machine.live() || machine.hasUnsettledJournal()) return;
        // Legacy paid notices used the same persistent operator binding; new writes include their recipient explicitly.
        if (machine.process().contains("chisel_break_notice")) {
            var next = machine.process().copy(); var tool = ItemStack.parseOptional(machine.server().registryAccess(), next.getCompound("chisel_break_notice"));
            queueChiselBreak(machine, next, tool); next.remove("chisel_break_notice"); machine.state(next);
        }
        long generation = machine.loadGeneration();
        for (String key : new String[]{TOOL_DURABILITY_REWARDS, TOOL_BREAK_REWARDS}) {
            var rewards = machine.process().getList(key, Tag.TAG_COMPOUND).copy();
            for (var raw : rewards) {
                if (!stable(machine, generation)) return;
                var reward = (CompoundTag) raw; var actor = recipient(machine, reward, "actor");
                var tool = ItemStack.parseOptional(machine.server().registryAccess(), reward.getCompound("tool"));
                if (actor == null || tool.isEmpty()) continue;
                removeReward(machine, key, reward);
                if (key.equals(TOOL_BREAK_REWARDS)) EventHooks.onPlayerDestroyItem(actor, tool, InteractionHand.MAIN_HAND);
                else CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(actor, tool, reward.getInt("damage"));
            }
        }
    }
    private static void finishLumenDiscoveries(AstralAdvancedMachineBlockEntity machine) {
        long generation = machine.loadGeneration();
        var receipts = machine.process().getList("lumen_discoveries", Tag.TAG_COMPOUND).copy();
        for (int index = receipts.size() - 1; index >= 0; index--) {
            if (!stable(machine, generation)) return;
            var receipt = receipts.getCompound(index);
            var type = AstralLumenBuffer.resolve(ResourceLocation.tryParse(receipt.getString("type")));
            var owner = receipt.hasUUID("operator") ? machine.server().getServer().getPlayerList().getPlayer(receipt.getUUID("operator")) : null;
            if (type != null && receipt.hasUUID("operator") && !machine.canRewardFor(owner)) continue;
            // Bind the original paid operator; a later GUI visitor cannot claim someone else's discovery.
            removeReward(machine, "lumen_discoveries", receipt);
            if (type != null && owner != null) {
                var discovered = ResearchHelper.discoverLumen(owner, RecipeUtil.findAnyLumenMakingUp(machine.server(), type));
                if (!discovered.isEmpty()) ResearchMessageHelper.sendLumenDiscovery(owner, discovered);
            }
        }
    }
}
