package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Optional;

/** Native two-role runeworking in one electric block, including every auxiliary item rather than a hardcoded spirit whitelist. */
public final class RunicInscriberBlockEntity extends MalumCompactMachineBlockEntity {
    public static final int SCREEN_HEIGHT = MalumMachineLayout.RUNIC_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.ASSEMBLY;
    public static final long ENERGY_CAPACITY = 1_000_000L;
    public RunicInscriberBlockEntity(BlockPos pos, BlockState state) {
        super(MalumRegistries.RUNIC_INSCRIBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }
    @Override protected boolean compactLayout() { return true; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected boolean acceptsPrimary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack) {
        return catalog.runicRecipes().stream().anyMatch(recipe -> recipe.primary().accepts(stack));
    }
    @Override protected boolean acceptsAuxiliary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack) {
        return catalog.runicRecipes().stream().anyMatch(recipe -> recipe.secondary().accepts(stack));
    }
    @Override protected Optional<Prepared> prepare(MalumRecipeCatalog.Snapshot catalog, ItemStackHandler inventory) {
        for (var recipe : catalog.runicRecipes()) {
            var planned = recipe.prepare(inventory);
            if (planned.isPresent()) return Optional.of(new Prepared(recipe.id() + ":" + recipe.signature(), planned.get()));
        }
        return Optional.empty();
    }
}
