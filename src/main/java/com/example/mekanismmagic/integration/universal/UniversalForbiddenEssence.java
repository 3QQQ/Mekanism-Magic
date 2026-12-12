package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.forbiddenarcanus.NativeEssenceVessel261Bridge;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Uses the native sample rates and vessel formats over the resource machine's scalar bank. */
public final class UniversalForbiddenEssence {
    public static final int VESSEL_TICKS = 20;

    private UniversalForbiddenEssence() { }

    static int vesselDemand(ItemStack vessel, int channel) {
        int demand = NativeEssenceVessel261Bridge.pointsToFill(vessel, channel);
        return demand <= UniversalMagicResources.capacity(EssenceResources.IDS.get(channel)) ? demand : 0;
    }

    static UniversalResourceContainerWork fill(ItemStack vessel, int channel, int available, int ticks) {
        int demand = vesselDemand(vessel, channel);
        if (demand <= 0 || demand > available) return null;
        return NativeEssenceVessel261Bridge.previewFill(vessel, channel, demand)
                .filter(plan -> plan.debitedPoints() == demand)
                .map(plan -> new UniversalResourceContainerWork(vessel, plan.result(), ItemStack.EMPTY, demand, 0, 0,
                        1, 1, ticks, 0, ItemStack.EMPTY, null, EssenceResources.IDS.get(channel))).orElse(null);
    }

    public static List<ItemStack> vesselExamples(int channel, boolean full) {
        return NativeEssenceVessel261Bridge.vesselExamples(channel, full);
    }
}
