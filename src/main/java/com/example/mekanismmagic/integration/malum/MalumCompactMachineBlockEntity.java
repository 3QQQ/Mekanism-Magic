package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Shared revision/signature and quantity-safe transaction boundary for the compact runic and repair machines. */
public abstract class MalumCompactMachineBlockEntity extends NativeMagicMachineBlockEntity {
    protected record Prepared(String signature, MachineRecipeResult recipe) { }
    private long observedRevision = -1;
    private String signedRecipe = "";

    protected MalumCompactMachineBlockEntity(Holder<Block> block, BlockPos pos, BlockState state) { super(block, pos, state); }
    protected abstract boolean compactLayout();
    protected abstract boolean acceptsPrimary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack);
    protected abstract boolean acceptsAuxiliary(MalumRecipeCatalog.Snapshot catalog, ItemStack stack);
    protected abstract Optional<Prepared> prepare(MalumRecipeCatalog.Snapshot catalog, ItemStackHandler inventory);

    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        boolean compact = compactLayout();
        inputSlot = registerLogicalSlot(helper, 0, InputInventorySlot.at(stack -> !(level instanceof ServerLevel server)
                || acceptsPrimary(catalog(server), stack), listener, compact ? MalumMachineLayout.RUNIC_PRIMARY_X : MalumMachineLayout.PRIMARY_X,
                compact ? MalumMachineLayout.RUNIC_PRIMARY_Y : MalumMachineLayout.PRIMARY_Y));
        List<InputInventorySlot> inputs = new ArrayList<>();
        inputs.add(inputSlot);
        int auxiliaries = compact ? 2 : 15;
        for (int slot = 1; slot <= auxiliaries; slot++) {
            int x = compact ? MalumMachineLayout.RUNIC_AUXILIARY_X : MalumMachineLayout.auxiliaryX(slot - 1);
            int y = compact ? MalumMachineLayout.RUNIC_AUXILIARY_Y + (slot - 1) * 18 : MalumMachineLayout.auxiliaryY(slot - 1);
            inputs.add(registerLogicalSlot(helper, slot, InputInventorySlot.at(stack -> !(level instanceof ServerLevel server)
                    || acceptsAuxiliary(catalog(server), stack), listener, x, y)));
        }
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener,
                compact ? MalumMachineLayout.RUNIC_OUTPUT_X : MalumMachineLayout.OUTPUT_X,
                compact ? MalumMachineLayout.RUNIC_OUTPUT_Y : MalumMachineLayout.OUTPUT_Y));
        setupNativeItemIO(inputs, List.of(outputSlot), List.of());
    }

    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) {
        if (!(level instanceof ServerLevel server)) return Optional.empty();
        return prepare(catalog(server), inventory).map(selected -> {
            if (!signedRecipe.equals(selected.signature())) {
                progress = 0;
                activeRecipe = "";
                signedRecipe = selected.signature();
                setChanged();
            }
            return selected.recipe();
        });
    }

    @Override protected boolean onUpdateServer() {
        if (level instanceof ServerLevel server) {
            long revision = catalog(server).revision();
            if (observedRevision >= 0 && observedRevision != revision) {
                progress = 0;
                activeRecipe = signedRecipe = "";
                setChanged();
            }
            observedRevision = revision;
        }
        return super.onUpdateServer();
    }

    protected static MalumRecipeCatalog.Snapshot catalog(ServerLevel server) {
        return MalumRecipeCatalog.snapshot(server.getRecipeManager(), server.registryAccess());
    }
    @Override protected long recipeLookupRevision() { return level instanceof ServerLevel server ? catalog(server).revision() : 0; }
    @Override protected boolean hasAnyRecipeInput() { return inputSlot != null && !inputSlot.isEmpty(); }
    @Override protected int energySlotX() { return compactLayout() ? MalumMachineLayout.RUNIC_ENERGY_X : MalumMachineLayout.ENERGY_X; }
    @Override protected int energySlotY() { return compactLayout() ? MalumMachineLayout.RUNIC_ENERGY_Y : MalumMachineLayout.ENERGY_Y; }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }
    @Override public boolean mekanismMagicMatchesPattern(List<IMekanismMagicAutomation.PatternStack> inputs,
                                                        List<IMekanismMagicAutomation.PatternStack> outputs) { return false; }
    @Override public Optional<List<IMekanismMagicAutomation.ItemInputGroup>> mekanismMagicPlanExternalItemInputs(
            List<IMekanismMagicAutomation.PatternStack> inputs, List<IMekanismMagicAutomation.PatternStack> outputs) { return Optional.empty(); }
    @Override protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("malum_compact_recipe_signature", signedRecipe);
    }
    @Override protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        signedRecipe = tag.getString("malum_compact_recipe_signature");
        observedRevision = -1;
    }
}
