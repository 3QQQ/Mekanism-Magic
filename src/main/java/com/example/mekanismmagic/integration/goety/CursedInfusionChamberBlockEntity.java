package com.example.mekanismmagic.integration.goety;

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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Optional;

/** Single-block cursed infusion: the original infuser is paid for in construction. */
public final class CursedInfusionChamberBlockEntity extends NativeMagicMachineBlockEntity {
    private String preparedSignature = "";
    private long checkedRevision = Long.MIN_VALUE;
    private int checkedInputHash;

    public CursedInfusionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(GoetyRegistries.CURSED_INFUSION_CHAMBER_BLOCK.get().builtInRegistryHolder(), pos, state);
    }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        inputSlot = registerLogicalSlot(helper, 0, InputInventorySlot.at(
                stack -> CursedInfusionRecipeBridge.isInput(level, stack), listener, 64, 35));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, 116, 35));
        setupNativeItemIO(List.of(inputSlot), List.of(outputSlot), List.of());
    }

    @Override
    protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) {
        return CursedInfusionRecipeBridge.toMachineRecipe(level, inventory.getStackInSlot(0));
    }

    @Override
    protected long recipeLookupRevision() {
        return level == null ? 0 : CursedInfusionRecipeBridge.revision(level.getRecipeManager());
    }

    @Override
    protected boolean onUpdateServer() {
        if (level != null && canFunction() && inputSlot != null) {
            long revision = recipeLookupRevision();
            int inputHash = net.minecraft.world.item.ItemStack.hashItemAndComponents(inputSlot.getStack());
            if (revision != checkedRevision || inputHash != checkedInputHash) {
                String signature = CursedInfusionRecipeBridge.find(level, inputSlot.getStack())
                        .map(view -> CursedInfusionRecipeBridge.signature(view, level)).orElse("");
                if (!preparedSignature.equals(signature)) {
                    progress = 0;
                    activeRecipe = "";
                    preparedSignature = signature;
                    setChanged();
                }
                checkedRevision = revision;
                checkedInputHash = inputHash;
            }
        }
        return super.onUpdateServer();
    }

    @Override protected int baseEnergyPerTick() { return MagicMachineEnergyProfiles.MATERIAL_PROCESSING; }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveNativeMachineData(tag, registries);
        tag.putString("goety_infusion_signature", preparedSignature);
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadNativeMachineData(tag, registries);
        preparedSignature = tag.getString("goety_infusion_signature");
        checkedRevision = Long.MIN_VALUE;
    }
}
