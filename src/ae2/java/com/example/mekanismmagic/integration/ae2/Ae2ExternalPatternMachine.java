package com.example.mekanismmagic.integration.ae2;

import appeng.api.AECapabilities;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalOrderHost;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack;
import com.example.mekanismmagic.integration.arsnouveau.CatalystIdentifierSelectionHost;
import com.example.mekanismmagic.integration.common.recipe.ExternalItemPatternRouter;
import com.example.mekanismmagic.integration.naturesaura.NatureAltarAutomationHost;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ordinary AE2 providers deliver a complete item pattern through one configured face. */
public final class Ae2ExternalPatternMachine implements ICraftingMachine {
    private final TileEntityMekanism tile;
    private final IMekanismMagicAutomation host;
    private final Direction face;

    private Ae2ExternalPatternMachine(TileEntityMekanism tile,
                                     IMekanismMagicAutomation host, Direction face) {
        this.tile = tile;
        this.host = host;
        this.face = face;
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            if (BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type).getNamespace().equals(MekanismMagic.MOD_ID)) {
                registerType(event, type);
            }
        }
    }

    private static <T extends BlockEntity> void registerType(
            RegisterCapabilitiesEvent event, BlockEntityType<T> type) {
        event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, type, (blockEntity, side) -> {
            if (side == null || !(blockEntity instanceof TileEntityMekanism machine)
                    || !(blockEntity instanceof IMekanismMagicAutomation automation)
                    || automation.mekanismMagicPatternInputs().isEmpty()) {
                return null;
            }
            List<IInventorySlot> exposed = machine.getInventorySlots(side);
            return automation.mekanismMagicPatternInputs().stream().anyMatch(exposed::contains)
                    ? new Ae2ExternalPatternMachine(machine, automation, side) : null;
        });
    }

    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        ItemStack icon = new ItemStack(tile.getBlockState().getBlock().asItem());
        AEItemKey key = AEItemKey.of(icon);
        return key == null ? PatternContainerGroup.nothing()
                : new PatternContainerGroup(key, icon.getHoverName(), List.of());
    }

    @Override
    public boolean acceptsPlans() {
        // Keep ownership of this face while busy: returning false would make
        // AE2 fall back to individual stack insertion and bypass role routing.
        return true;
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] supplied, Direction side) {
        if (side != face || tile.isRemoved() || tile.getLevel() == null
                || tile.getLevel().isClientSide() || pattern == null
                || pattern.getDefinition() == null || supplied == null) return false;
        try {
            KeyCounter[] owned = validateAndCopy(pattern, supplied);
            if (owned == null || !pattern.supportsPushInputsToExternalInventory()) return false;
            List<IInventorySlot> exposed = tile.getInventorySlots(face);
            if (exposed.isEmpty()) return false;
            if (tile instanceof UniversalMagicResourceBlockEntity resource) {
                var products = outputs(pattern);
                if (products.size() != 1 || pattern.getOutputs().size() != 1) return false;
                var actual = collectInputs(pattern, owned, inputAmounts(owned));
                return actual != null && resource.admitContainerOrder(actual.items(), actual.fluids(), products.getFirst(), face);
            }
            if (tile instanceof UniversalOrderHost universal
                    && universal.orderProfile() != com.example.mekanismmagic.integration.universal.UniversalMachineProfile.MATRIX) {
                var admitted = admitUniversal(universal, pattern, owned);
                if (admitted != null) return admitted;
                owned = validateAndCopy(pattern, supplied);
                if (owned == null) return false;
            }
            List<PatternStack> outputs = outputs(pattern);
            if (outputs.isEmpty()) return false;

            CatalystIdentifierSelectionHost catalystHost = null;
            String catalystId = null;
            if (pattern instanceof Ae2IdentifierImbuementPattern imbuement
                    && imbuement.requiresCatalystIdentifier()) {
                if (!(tile instanceof CatalystIdentifierSelectionHost selection)) return false;
                catalystId = selection.catalystIdentifierIdForRecipe(imbuement.recipeId());
                if (catalystId.isEmpty() || !selection.canSelectCatalystIdentifierId(catalystId)) return false;
                catalystHost = selection;
            }

            // Altar contexts have a dedicated transaction that also maintains
            // factory lane locks. The supplier remains an ordinary AE2 block.
            if (pattern instanceof Ae2NatureAltarPattern altar
                    && tile instanceof NatureAltarAutomationHost altarHost) {
                if (!exposed.containsAll(host.mekanismMagicPatternInputs())) return false;
                ItemStack reagent = altar.collectInput(owned, tile.getLevel());
                return !reagent.isEmpty() && altarHost.acceptNatureAltarPattern(altar.recipeId(), reagent);
            }

            Map<AEItemKey, Long> dispatched = new LinkedHashMap<>();
            pattern.pushInputsToExternalInventory(owned, (key, amount) -> {
                if (!(key instanceof AEItemKey item) || amount <= 0 || amount > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("External provider accepts item batches only");
                }
                dispatched.merge(item, amount, Math::addExact);
            });
            long originalAmount = amount(supplied);
            long dispatchedAmount = dispatched.values().stream().reduce(0L, Math::addExact);
            if (originalAmount <= 0 || dispatchedAmount != originalAmount) return false;
            List<PatternStack> inputs = dispatched.entrySet().stream()
                    .map(entry -> new PatternStack(entry.getKey().toStack(1), entry.getValue())).toList();
            Map<IInventorySlot, ItemStack> before = new IdentityHashMap<>();
            if (catalystHost != null) {
                host.mekanismMagicPatternInputs().forEach(slot -> before.put(slot, slot.getStack().copy()));
            }
            if (!ExternalItemPatternRouter.push(host, exposed, inputs, outputs)) return false;
            // A factory's shared catalyst must be reserved during this same
            // server-thread call, before another provider can fill a lane.
            if (catalystHost != null) {
                try {
                    if (!catalystHost.selectCatalystIdentifierId(catalystId)) {
                        before.forEach(IInventorySlot::setStack);
                        return false;
                    }
                } catch (RuntimeException | Error failure) {
                    before.forEach(IInventorySlot::setStack);
                    throw failure;
                }
            }
            return true;
        } catch (RuntimeException invalidOrUnsupportedPattern) {
            return false;
        }
    }

    private Boolean admitUniversal(UniversalOrderHost host, IPatternDetails pattern, KeyCounter[] offered) {
        var original = inputAmounts(offered);
        if (pattern instanceof Ae2IdentifierImbuementPattern imbuement) {
            // Ars encodes receipt metadata on dispatch, while the CPU supplies real inventory keys.
            // The universal order already pins the validated recipe ID, so it receives the clean item.
            var id = imbuement.requiresCatalystIdentifier()
                    ? com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeBridge.retainedImbuementId(imbuement.recipeId())
                    : imbuement.recipeId();
            var branch = UniversalProcessRecipe.DEFAULT_BRANCH;
            if (!host.orderSelection().accepts(id, branch)) {
                host.rejectOrder(id, "");
                return false;
            }
            if (!imbuement.matchesCurrentRecipe(tile.getLevel()) || original.size() != 1 || !(original.keySet().iterator().next() instanceof AEItemKey item)
                    || original.get(item) != 1) return false;
            return host.admitOrder(id, branch, List.of(item.toStack(1)), List.of(), face);
        }
        if (pattern instanceof Ae2NatureAltarPattern altar) {
            var id = altar.recipeId();
            var branch = UniversalProcessRecipe.DEFAULT_BRANCH;
            if (!host.orderSelection().accepts(id, branch)) {
                host.rejectOrder(id, "");
                return false;
            }
            var reagent = altar.collectInput(offered, tile.getLevel());
            return !reagent.isEmpty() && host.admitOrder(id, branch, List.of(reagent), List.of(), face);
        }
        var actual = collectInputs(pattern, offered, original);
        if (actual == null || !(tile.getLevel() instanceof ServerLevel server)) return false;
        var items = actual.items();
        var fluids = actual.fluids();
        var declared = new LinkedHashMap<AEKey, Long>();
        for (var output : pattern.getOutputs()) declared.merge(output.what(), output.amount(), Math::addExact);
        // A fitted spirit qualifies its native job even when a different mod
        // advertises the same item recipe with a different required setup.
        var selection = host.orderSelection();
        if (fluids.isEmpty() && declared.size() == 1) {
            var branch = UniversalProcessRecipe.DEFAULT_BRANCH;
            var spirit = com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog
                    .exactSpiritOrder(server, host, items)
                    .filter(match -> declared.getOrDefault(AEItemKey.of(match.output()), 0L) == match.output().getCount())
                    .filter(match -> selection.accepts(match.id(), branch));
            if (spirit.isPresent()) return host.admitOrder(spirit.get().id(), branch, items, fluids, face);
        }
        var candidates = UniversalProcessRecipe.all(server).stream()
                .filter(entry -> entry.value().profile() == host.orderProfile())
                .filter(entry -> {
                    var recipe = entry.value();
                    if (recipe.patternRequiresRecipeLock() && (!selection.locked() || !selection.accepts(entry.id(), recipe.branch()))) return false;
                    var result = recipe.result();
                    if (!result.isEmpty() && !recipe.supportsComponentPattern() && !declared.containsKey(AEItemKey.of(result))) return false;
                    if (recipe.supportsComponentPattern() && !recipe.patternUsesInstalledMedia() && declared.keySet().stream()
                            .noneMatch(key -> key instanceof AEItemKey item && item.getItem() == result.getItem())) return false;
                    var produced = recipe.exactPatternItems(server, items, fluids,
                            tile instanceof NativeMagicMachineBlockEntity machine ? machine : null).orElse(null);
                    if (produced == null) return false;
                    var products = new LinkedHashMap<AEKey, Long>();
                    for (var item : produced) products.merge(AEItemKey.of(item), (long) item.getCount(), Math::addExact);
                    if (!recipe.fluidResult().isEmpty()) products.put(AEFluidKey.of(recipe.fluidResult()), (long) recipe.fluidResult().getAmount());
                    return products.equals(declared);
                }).toList();
        // Two native definitions can intentionally share the same exact items and output.
        if (fluids.isEmpty() && tile instanceof com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity machine
                && candidates.stream().noneMatch(entry -> selection.accepts(entry.id(), entry.value().branch()))) {
            var admitted = machine.admitExactOccultismOrder(items, outputs(pattern), face);
            if (admitted != null) return admitted;
        }
        var selected = candidates.size() == 1 ? candidates.getFirst() : selection.locked()
                ? candidates.stream().filter(entry -> selection.accepts(entry.id(), entry.value().branch())).findFirst().orElse(null)
                : null;
        if (selected != null) {
            if (!host.orderSelection().accepts(selected.id(), selected.value().branch())) {
                host.rejectOrder(selected.id(), "");
                return false;
            }
            return host.admitOrder(selected.id(), selected.value().branch(), items, fluids, face);
        }
        if (fluids.isEmpty() && declared.size() == 1) {
            var branch = UniversalProcessRecipe.DEFAULT_BRANCH;
            var dynamic = com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog
                    .exactDynamicOrders(server, host, items, null).stream()
                    .filter(match -> declared.getOrDefault(AEItemKey.of(match.output()), 0L) == match.output().getCount())
                    .filter(match -> selection.accepts(match.id(), branch)).toList();
            if (dynamic.size() == 1) return host.admitOrder(dynamic.getFirst().id(), branch, items, fluids, face);
            if (!dynamic.isEmpty()) return false;
        }
        if (fluids.isEmpty() && declared.keySet().stream().anyMatch(key -> key instanceof AEItemKey item
                && com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog
                        .matchesContextOrderShape(server, host, items, item.toStack(1)))) return false;
        if (host.orderSelection().locked()) {
            host.rejectOrder(null, pattern.getPrimaryOutput().what().getDisplayName().getString());
            return false;
        }
        if (com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog.matchesDynamicInputs(
                tile.getLevel(), host.orderProfile(), items)) return false;
        return candidates.isEmpty() && fluids.isEmpty() ? null : false;
    }

    private record OrderInputs(List<ItemStack> items, List<FluidStack> fluids) { }

    private static Map<AEKey, Long> inputAmounts(KeyCounter[] offered) {
        var amounts = new LinkedHashMap<AEKey, Long>();
        for (var counter : offered) for (var entry : counter) amounts.merge(entry.getKey(), entry.getLongValue(), Math::addExact);
        return amounts;
    }

    private static OrderInputs collectInputs(IPatternDetails pattern, KeyCounter[] offered, Map<AEKey, Long> original) {
        var supplied = new LinkedHashMap<AEKey, Long>();
        pattern.pushInputsToExternalInventory(offered, (key, amount) -> supplied.merge(key, amount, Math::addExact));
        if (!supplied.equals(original)) return null;
        var items = new ArrayList<ItemStack>();
        var fluids = new ArrayList<FluidStack>();
        for (var entry : supplied.entrySet()) {
            if (entry.getValue() <= 0 || entry.getValue() > Integer.MAX_VALUE) return null;
            int count = entry.getValue().intValue();
            if (entry.getKey() instanceof AEItemKey item) items.add(item.toStack(count));
            else if (entry.getKey() instanceof AEFluidKey fluid) fluids.add(fluid.toStack(count));
            else return null;
        }
        return new OrderInputs(items, fluids);
    }

    private KeyCounter[] validateAndCopy(IPatternDetails pattern, KeyCounter[] supplied) {
        IPatternDetails.IInput[] declared = pattern.getInputs();
        if (declared == null || declared.length == 0 || declared.length != supplied.length) return null;
        KeyCounter[] owned = new KeyCounter[supplied.length];
        for (int index = 0; index < supplied.length; index++) {
            KeyCounter counter = supplied[index];
            if (counter == null || counter.size() != 1 || declared[index] == null) return null;
            var entry = counter.iterator().next();
            AEKey item = entry.getKey();
            boolean acceptsFluids = tile instanceof UniversalOrderHost || tile instanceof UniversalMagicResourceBlockEntity;
            if (!(item instanceof AEItemKey) && (!acceptsFluids || !(item instanceof AEFluidKey))
                    || entry.getLongValue() <= 0
                    || entry.getLongValue() > Integer.MAX_VALUE
                    || !declared[index].isValid(item, tile.getLevel())) return null;
            boolean exact = false;
            for (GenericStack choice : declared[index].getPossibleInputs()) {
                if (choice != null && item.equals(choice.what()) && choice.amount() > 0
                        && Math.multiplyExact(choice.amount(), declared[index].getMultiplier()) == entry.getLongValue()) {
                    exact = true;
                    break;
                }
            }
            if (!exact) return null;
            owned[index] = new KeyCounter();
            owned[index].addAll(counter);
        }
        return owned;
    }

    private static List<PatternStack> outputs(IPatternDetails pattern) {
        List<PatternStack> outputs = new ArrayList<>();
        for (GenericStack output : pattern.getOutputs()) {
            if (output == null) continue;
            if (!(output.what() instanceof AEItemKey item) || output.amount() <= 0
                    || output.amount() > Integer.MAX_VALUE) return List.of();
            outputs.add(new PatternStack(item.toStack(1), output.amount()));
        }
        return List.copyOf(outputs);
    }

    private static long amount(KeyCounter[] supplied) {
        long total = 0;
        for (KeyCounter counter : supplied) {
            for (var entry : counter) total = Math.addExact(total, entry.getLongValue());
        }
        return total;
    }
}
