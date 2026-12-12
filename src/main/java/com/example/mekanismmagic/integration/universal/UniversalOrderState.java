package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

final class UniversalOrderState {
    private String rejection = "";

    String rejection() { return rejection; }
    void reject(ResourceLocation id, String product) {
        String label = id == null ? product : id.toString();
        rejection = java.time.Instant.now() + "  " + label;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        if (!rejection.isEmpty()) tag.putString("rejection", rejection);
        return tag;
    }
    void load(CompoundTag tag) { rejection = tag.getString("rejection"); }

    void track(mekanism.common.inventory.container.MekanismContainer menu) {
        menu.track(mekanism.common.inventory.container.sync.SyncableByteArray.create(
                () -> rejection.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                bytes -> rejection = new String(bytes, java.nio.charset.StandardCharsets.UTF_8)));
    }

    static boolean enter(UniversalOrderHost host, ServerLevel level, ResourceLocation id, ResourceLocation branch,
            List<ItemStack> items, List<FluidStack> liquids, List<IInventorySlot> destination, IFluidHandler port, UniversalFluidInventory tank) {
        if (id == null || !host.orderSelection().accepts(id, branch) || !level.getServer().isSameThread()
                || destination.stream().anyMatch(slot -> !slot.isEmpty())) return false;
        var recipe = UniversalProcessRecipe.find(level, id).orElse(null);
        if (recipe == null) {
            if (tank.hasInput()) return false;
            return enterRetainedImbuement(host, level, id, branch, items, liquids, destination)
                    || enterDynamic(host, level, id, branch, items, liquids, destination);
        }
        if ((!recipe.supportsFixedPattern() && !recipe.supportsComponentPattern())
                || recipe.profile() != host.orderProfile() || !recipe.branch().equals(branch)
                || recipe.patternRequiresRecipeLock() && !host.orderSelection().locked()) return false;
        if (recipe.requiresEnvironment()
                && (!(host instanceof com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity machine)
                    || !machine.ignoresMagicEnvironment())) return false;
        var split = splitItems(items, destination.size());
        if (split == null) return false;
        var trial = trialStock(split);
        var resolver = recipe.paidResolver();
        if (!recipe.media().isEmpty() || resolver != null) {
            if (!(host instanceof com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity machine)) return false;
            copyMedia(machine, trial);
            var reserved = recipe.reserveMedia(trial, ignored -> 0);
            if (reserved.isEmpty() || resolver != null && !resolver.acceptsPatternMedia(level, trial, () -> reserved)) return false;
        }
        var testTank = recipe.patternFluidStock(liquids, tank);
        if (testTank == null || tank.hasInput() && testTank != tank) return false;
        for (var input : liquids) {
            if (port.fill(input, IFluidHandler.FluidAction.SIMULATE) != input.getAmount()) return false;
        }
        var match = recipe.prepare(id, trial, testTank).orElse(null);
        if (match == null || match.inputs().stream().mapToInt(use -> use.count()).sum() != split.stream().mapToInt(ItemStack::getCount).sum()) return false;
        boolean rememberProduct = resolver != null && resolver.remembersPatternProduct();
        if (rememberProduct && resolver.componentPatternProducts(level, trial, match.inputs())
                .filter(outcome -> ItemStack.matches(outcome.output(), match.output()) && outcome.byproduct().isEmpty()).isEmpty()) return false;
        var before = tank.save(level.registryAccess(), List.of());
        for (var input : liquids) {
            if (port.fill(input, IFluidHandler.FluidAction.EXECUTE) != input.getAmount()) {
                tank.load(before, level.registryAccess());
                return false;
            }
        }
        for (int i = 0; i < split.size(); i++) destination.get(i).setStack(split.get(i));
        if (rememberProduct) host.orderSelection().expectExact(match, level.registryAccess());
        else host.orderSelection().expect(id);
        return true;
    }

    static boolean verifyPatternProduct(UniversalRecipeSelection selection, UniversalProcessRecipe.PaidResolver resolver,
            ServerLevel level, ItemStackHandler stock, List<com.example.mekanismmagic.integration.common.recipe.InputUse> used) {
        return !selection.hasExactOrder() || !resolver.remembersPatternProduct()
                || resolver.componentPatternProducts(level, stock, used)
                    .filter(product -> product.byproduct().isEmpty() && selection.matchesExactOutput(product.output(), level.registryAccess()))
                    .isPresent();
    }

    static void copyMedia(NativeMagicMachineBlockEntity machine, ItemStackHandler stock) {
        for (int slot : UniversalMediaRef.DEDICATED) {
            var medium = machine.getLogicalSlot(slot);
            if (medium != null) stock.setStackInSlot(slot, medium.getStack().copy());
        }
    }

    static List<ItemStack> splitItems(List<ItemStack> items, int capacity) {
        var split = new ArrayList<ItemStack>();
        for (var input : items) {
            int remaining = input.getCount();
            while (remaining > 0) {
                int amount = Math.min(remaining, input.getMaxStackSize());
                split.add(input.copyWithCount(amount));
                remaining -= amount;
                if (split.size() > capacity) return null;
            }
        }
        return split;
    }

    static ItemStackHandler trialStock(List<ItemStack> split) {
        var stock = new ItemStackHandler(com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.MACHINE_INVENTORY_SIZE);
        for (int index = 0; index < split.size(); index++) stock.setStackInSlot(index, split.get(index).copy());
        return stock;
    }

    private static boolean enterDynamic(UniversalOrderHost host, ServerLevel level, ResourceLocation id,
            ResourceLocation branch, List<ItemStack> items, List<FluidStack> liquids, List<IInventorySlot> destination) {
        if (!liquids.isEmpty() || !UniversalProcessRecipe.DEFAULT_BRANCH.equals(branch)) return false;
        var split = splitItems(items, destination.size());
        if (split == null) return false;
        var plans = UniversalRecipeCatalog.exactDynamicOrders(level, host, items, id);
        if (plans.size() != 1) return false;
        host.orderSelection().expectExact(plans.getFirst(), level.registryAccess());
        for (int index = 0; index < split.size(); index++) destination.get(index).setStack(split.get(index));
        return true;
    }

    private static boolean enterRetainedImbuement(UniversalOrderHost host, ServerLevel level, ResourceLocation id,
            ResourceLocation branch, List<ItemStack> items, List<FluidStack> liquids, List<IInventorySlot> destination) {
        if (host.orderProfile() != UniversalMachineProfile.ASSEMBLY || !UniversalProcessRecipe.DEFAULT_BRANCH.equals(branch)
                || items.size() != 1 || !liquids.isEmpty() || destination.isEmpty()
                || !com.example.mekanismmagic.integration.ModCompatibility.arsNouveauMachineContentEnabled()
                || !(host instanceof com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity machine)) return false;
        var medium = machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT);
        if (medium == null || !UniversalArsAdapter.acceptsRetainedOrder(level, id, items.getFirst(), medium.getStack())) return false;
        destination.getFirst().setStack(items.getFirst().copy());
        host.orderSelection().expect(id);
        return true;
    }
}
