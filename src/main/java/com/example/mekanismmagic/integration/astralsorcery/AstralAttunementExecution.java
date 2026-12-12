package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.item.base.AttuneableItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.recipe.attunement.ItemAttunementRecipe;
import hellfirepvp.astralsorcery.common.util.ItemUtil;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Item attunement only. No player-attunement surrogate, item entity, altar tile or arbitrary constellation result. */
public final class AstralAttunementExecution {
    private AstralAttunementExecution() { }
    public static boolean tick(AstralAdvancedMachineBlockEntity m) {
        ItemStack input = m.stack(0);
        if (input.isEmpty()) { clear(m); m.status(Status.IDLE); return false; }
        if (!eligible(input)) { clear(m); m.status(Status.NO_RECIPE); return false; }
        var constellation = m.stack(55).getOrDefault(DataComponentsAS.CONSTELLATION_PAPER, ConstellationPaperComponent.EMPTY).getConstellation();
        if (constellation.isEmpty()) { clear(m); m.status(Status.NO_CONSTELLATION); return false; }
        BaseConstellation selected = constellation.get(); ResourceLocation id = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(selected);
        if (!DayTimeHelper.isNight(m.server()) || !MiscUtil.canSeeSky(m.server(), m.getBlockPos().above(), false, false, false)
                || !LevelSkyHandler.getContext(m.server()).map(context -> context.getConstellationHandler().isCurrentlyActive(selected)).orElse(false)) {
            clear(m); m.status(Status.NO_SKY); return false;
        }
        var state = m.process();
        ItemStack previous = ItemStack.parseOptional(m.server().registryAccess(), state.getCompound("attunement_input"));
        if (!ItemStack.matches(input, previous) || !id.toString().equals(state.getString("attunement_constellation"))) {
            if (!m.allowStart(ItemAttunementRecipe.ID)) return false;
            var next = state.copy(); next.putString("attunement_constellation", id.toString());
            next.put("attunement_input", input.save(m.server().registryAccess())); next.putInt("attunement_ticks", 0); m.state(next);
        }
        if (!m.hasOutputSpace()) { m.status(Status.OUTPUT_FULL); return false; }
        long revision = m.inputRevision(); if (!m.payWork()) return false;
        if (revision != m.inputRevision()) { m.refundWork(); m.status(Status.INPUT_CHANGED); return false; }
        int tick = m.process().getInt("attunement_ticks") + 1; m.progress(tick, 500); m.status(Status.PROCESSING);
        if (tick < 500) { var next = m.process().copy(); next.putInt("attunement_ticks", tick); m.state(next); return true; }
        ItemStack result = attuneItem(m.server().registryAccess(), input, selected);
        if (!m.mayWork() || revision != m.inputRevision()) { m.refundWork(); return false; }
        CompoundTag next = m.process().copy(); next.remove("attunement_ticks"); next.remove("attunement_input"); next.remove("attunement_constellation");
        AstralDeferredEvents.queueAttunement(m, next, id, result);
        next.putString("completed_recipe", ItemAttunementRecipe.ID.toString());
        CompoundTag receipt = new CompoundTag(); receipt.putString("constellation", id.toString()); receipt.putInt("duration", 500); next.put("completed_receipt", receipt);
        boolean committed = m.commit(Map.of(0, ItemStack.EMPTY), List.of(result), Map.of(), Map.of(), Map.of(), next);
        if (!committed) m.refundWork(); return committed;
    }
    /** The native item effect, independent of altar entities, skies and advancement recipients. */
    public static ItemStack attuneItem(RegistryAccess registries, ItemStack input, BaseConstellation constellation) {
        if (!eligible(input)) return ItemStack.EMPTY;
        ItemStack result = input.copy();
        if (input.getItem() instanceof AttuneableItem attuneable) {
            result = ItemUtil.swapItem(registries, result, attuneable.getAttunedItem()).orElse(result);
        }
        result.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(constellation));
        return result;
    }

    private static boolean eligible(ItemStack stack) {
        return stack.getCount() == 1 && stack.is(TagsAS.Items.FUNCTIONAL_ATTUNEABLE_ITEM)
                && stack.getOrDefault(DataComponentsAS.ATTUNED_CONSTELLATION, AttunedConstellationComponent.EMPTY).getConstellation().isEmpty();
    }
    private static void clear(AstralAdvancedMachineBlockEntity m) {
        if (!m.process().contains("attunement_input")) return;
        var next = m.process().copy(); next.remove("attunement_input"); next.remove("attunement_constellation"); next.remove("attunement_ticks"); m.state(next); m.progress(0, 500);
    }
    static void finishEvents(AstralAdvancedMachineBlockEntity m) {
        if (!m.process().contains("attunement_done")) return;
        var id = ResourceLocation.tryParse(m.process().getString("attunement_done"));
        var result = ItemStack.parseOptional(m.server().registryAccess(), m.process().getCompound("attunement_result"));
        var next = m.process().copy(); next.remove("attunement_done"); next.remove("attunement_result");
        // Upgrade old paid receipts using their persistent real binding, never a fake player or a newly minted UUID.
        AstralDeferredEvents.queueAttunement(m, next, id, result); m.state(next);
    }
}
