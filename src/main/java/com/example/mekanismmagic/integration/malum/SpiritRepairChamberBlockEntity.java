package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Optional;

/** One native repair action, with an explicit no-change pause instead of consuming materials forever on an unrepaired mapping. */
public final class SpiritRepairChamberBlockEntity extends MalumCompactMachineBlockEntity {
    public static final int SCREEN_HEIGHT = MalumMachineLayout.GRID_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public enum RepairStatus { NO_TARGET, NO_RECIPE, NO_CHANGE, MISSING_RESOURCES, READY }
    private RepairStatus status = RepairStatus.NO_TARGET;

    public SpiritRepairChamberBlockEntity(BlockPos pos, BlockState state) {
        super(MalumRegistries.SPIRIT_REPAIR_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected boolean compactLayout() { return false; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected boolean acceptsPrimary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack) {
        return catalog.repairRecipes().stream().anyMatch(recipe -> recipe.acceptsTarget(stack));
    }
    @Override protected boolean acceptsAuxiliary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack) {
        return catalog.repairRecipes().stream().anyMatch(recipe -> recipe.acceptsAuxiliary(stack));
    }
    @Override protected Optional<Prepared> prepare(MalumRecipeCatalog.Snapshot catalog, ItemStackHandler inventory) {
        boolean known = false;
        boolean meaningful = false;
        ItemStack target = inventory.getStackInSlot(0);
        for (var recipe : catalog.repairRecipes()) {
            if (!recipe.acceptsTarget(target)) continue;
            known = true;
            if (recipe.result(target).isEmpty()) continue;
            meaningful = true;
            var planned = recipe.prepare(inventory);
            if (planned.isPresent()) {
                status = RepairStatus.READY;
                return Optional.of(new Prepared(recipe.id() + ":" + recipe.signature(), planned.get()));
            }
        }
        status = !known ? RepairStatus.NO_RECIPE : meaningful ? RepairStatus.MISSING_RESOURCES : RepairStatus.NO_CHANGE;
        return Optional.empty();
    }
    @Override protected boolean onUpdateServer() {
        boolean changed = super.onUpdateServer();
        if (inputSlot.isEmpty()) status = RepairStatus.NO_TARGET;
        return changed;
    }
    public RepairStatus getRepairStatus() { return status; }
    public Component getRepairStatusText() {
        return Component.translatable("gui.mekanism_magic.spirit_repair." + status.name().toLowerCase(java.util.Locale.ROOT));
    }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> status.ordinal(), value -> status = RepairStatus.values()[Math.clamp(value, 0, RepairStatus.values().length - 1)]));
    }
}
