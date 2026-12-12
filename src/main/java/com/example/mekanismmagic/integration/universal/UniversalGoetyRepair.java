package com.example.mekanismmagic.integration.universal;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.goety.SoulMendingPolicy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;
import java.util.Map;
import java.util.Optional;

final class UniversalGoetyRepair {
    static final ResourceLocation MENDING = ResourceLocation.parse("mekanism_magic:soul_mending_equipment");

    private UniversalGoetyRepair() { }

    static void match(EarlyMagicSource.Request request, List<MachineRecipeResult> results) {
        if (request.profile() != UniversalMachineProfile.CONVERSION
                || request.choice() != null && !MENDING.equals(request.choice())) return;
        for (int slot = 0; slot < 9; slot++) {
            plan(request.level(), request.stock().getStackInSlot(slot), slot).ifPresent(results::add);
        }
    }

    static Optional<ItemStack> preview(Level level, ItemStack target) {
        return plan(level, target, 0).map(MachineRecipeResult::output);
    }

    private static Optional<MachineRecipeResult> plan(Level level, ItemStack original, int slot) {
        if (original.getCount() != 1 || !original.isDamaged() || !original.isRepairable()
                || original.getItem() instanceof ITotem) return Optional.empty();
        int period = SoulMendingPolicy.period();
        if (period <= 0 || period > NativeProcessProjection.MAX_DURATION) return Optional.empty();
        int threshold = SoulMendingPolicy.threshold(level, original);
        if (threshold < 0) return Optional.empty();
        int price = Math.max(1, threshold);
        int repair = Math.min(original.getDamageValue(), Math.min(NativeProcessProjection.MAX_DURATION / period,
                UniversalMagicResources.MAGIC_CAPACITY / price));
        if (repair <= 0) return Optional.empty();
        var result = original.copy();
        result.setDamageValue(original.getDamageValue() - repair);
        return Optional.of(new MachineRecipeResult(MENDING, result, repair * period, List.of(new InputUse(slot, 1)), -1,
                -1, null, null, Map.of(UniversalMagicResources.COMMON, repair * price)));
    }

    static void display(Level level, List<UniversalRecipeDisplay> out) {
        var gear = new ItemStack(Items.IRON_PICKAXE);
        gear.setDamageValue(1);
        int period = SoulMendingPolicy.period();
        if (period > 0 && period <= NativeProcessProjection.MAX_DURATION) {
            out.add(new UniversalRecipeDisplay(MENDING, UniversalMachineProfile.CONVERSION,
                    List.of(new UniversalRecipeDisplay.Slot(0, UniversalRecipeDisplay.Role.CONSUMED, List.of(gear))),
                    SoulMendingPolicy.applyOneStep(gear), period, Map.of(), Map.of(), false, List.of(), 0,
                    List.of(), FluidStack.EMPTY, true));
        }
    }
}
