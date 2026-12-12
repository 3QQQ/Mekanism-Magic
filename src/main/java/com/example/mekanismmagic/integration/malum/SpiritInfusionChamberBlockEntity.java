package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Standalone electric infusion: actual items are allocated and committed by the shared transactional machine loop. */
public final class SpiritInfusionChamberBlockEntity extends NativeMagicMachineBlockEntity {
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.MAGIC_REACTION;
    public static final long ENERGY_CAPACITY = 2_000_000L;
    public static final int SCREEN_HEIGHT = MalumMachineLayout.GRID_HEIGHT;
    private long observedCatalogRevision = -1;
    private String signedRecipe = "";

    public SpiritInfusionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(MalumRegistries.SPIRIT_INFUSION_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        inputSlot = registerLogicalSlot(helper, 0, InputInventorySlot.at(this::acceptsPrimary, listener,
                MalumMachineLayout.PRIMARY_X, MalumMachineLayout.PRIMARY_Y));
        List<InputInventorySlot> inputs = new ArrayList<>();
        inputs.add(inputSlot);
        for (int slot = 1; slot < INPUT_SLOTS; slot++) {
            inputs.add(registerLogicalSlot(helper, slot, InputInventorySlot.at(this::acceptsAuxiliary, listener,
                    MalumMachineLayout.auxiliaryX(slot - 1), MalumMachineLayout.auxiliaryY(slot - 1))));
        }
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener,
                MalumMachineLayout.OUTPUT_X, MalumMachineLayout.OUTPUT_Y));
        setupNativeItemIO(inputs, List.of(outputSlot), List.of());
    }

    private boolean acceptsPrimary(ItemStack stack) {
        return !(level instanceof ServerLevel server) || catalog(server).recipes().stream().anyMatch(recipe -> recipe.primary().accepts(stack));
    }

    private boolean acceptsAuxiliary(ItemStack stack) {
        return !(level instanceof ServerLevel server) || catalog(server).recipes().stream().anyMatch(recipe -> recipe.acceptsAuxiliary(stack));
    }

    @Override
    protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) {
        if (!(level instanceof ServerLevel server)) return Optional.empty();
        for (MalumInfusionRecipe recipe : catalog(server).recipes()) {
            Optional<MachineRecipeResult> prepared = recipe.prepare(server, inventory);
            if (prepared.isEmpty()) continue;
            String signature = recipe.id() + ":" + recipe.signature();
            if (!signature.equals(signedRecipe)) {
                progress = 0;
                activeRecipe = "";
                signedRecipe = signature;
                setChanged();
            }
            return prepared;
        }
        return Optional.empty();
    }

    @Override
    protected boolean onUpdateServer() {
        if (level instanceof ServerLevel server) {
            long revision = catalog(server).revision();
            if (observedCatalogRevision >= 0 && observedCatalogRevision != revision) {
                // A completed datapack reload invalidates all work, even if an id has been reused.
                progress = 0;
                activeRecipe = "";
                signedRecipe = "";
                setChanged();
            }
            observedCatalogRevision = revision;
        }
        return super.onUpdateServer();
    }

    @Override protected long recipeLookupRevision() {
        return level instanceof ServerLevel server ? catalog(server).revision() : 0;
    }
    @Override protected boolean hasAnyRecipeInput() { return inputSlot != null && !inputSlot.isEmpty(); }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected int energySlotX() { return MalumMachineLayout.ENERGY_X; }
    @Override protected int energySlotY() { return MalumMachineLayout.ENERGY_Y; }

    public mekanism.api.inventory.IInventorySlot getInputSlot(int slot) {
        if (slot < 0 || slot >= INPUT_SLOTS) throw new IndexOutOfBoundsException(slot);
        return logicalSlots().get(slot);
    }

    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }

    @Override
    public boolean mekanismMagicMatchesPattern(
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> inputs,
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> outputs) { return false; }

    @Override
    public Optional<List<com.example.mekanismmagic.api.IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> inputs,
            List<com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack> outputs) {
        // Ordinary item ports remain available. External pattern providers need a future
        // signed role-aware adapter before they may submit primary/component-bearing jobs.
        return Optional.empty();
    }

    private static MalumRecipeCatalog.Snapshot catalog(ServerLevel level) {
        return MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
    }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("malum_infusion_recipe_signature", signedRecipe);
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        signedRecipe = tag.getString("malum_infusion_recipe_signature");
        observedCatalogRevision = -1;
    }
}
