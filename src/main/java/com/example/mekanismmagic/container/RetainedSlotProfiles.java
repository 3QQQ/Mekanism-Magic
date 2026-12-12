package com.example.mekanismmagic.container;

import com.example.mekanismmagic.api.IMekanismMagicAutomation;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.List;

/** Explicit optional sidebar roles. Miner, Drygmy samples and resident spirits remain visible in their main work areas. */
public final class RetainedSlotProfiles {
    private RetainedSlotProfiles() { }
    public record Spec(int logicalSlot, String tooltipKey) { }
    public record Entry(IInventorySlot inventory, String tooltipKey) { }

    public static List<Spec> specs(String id) {
        if (id.endsWith("_universal_conversion_factory")) {
            return List.of(new Spec(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT,
                    "gui.mekanism_magic.universal.slot.context"));
        }
        if (id.endsWith("_universal_assembly_factory")) {
            return List.of(universalSpec(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT, "slot.context"),
                    spec(NativeMagicMachineBlockEntity.SACRIFICE_SLOT, "enhancer"));
        }
        return switch (id) {
            case "universal_magic_machine" ->
                    List.of(universalSpec(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT, "slot.context"));
            case "universal_magic_assembly" ->
                    List.of(universalSpec(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT, "slot.context"),
                            universalSpec(NativeMagicMachineBlockEntity.SACRIFICE_SLOT, "slot.forge_enhancer"));
            case "universal_magic_ritual" ->
                    List.of(spec(NativeMagicMachineBlockEntity.RITUAL_SLOT, "ritual"),
                            universalSpec(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT, "slot.context"));
            case "ritual_engine" -> List.of(spec(18, "ritual"));
            case "nature_altar_processor" -> List.of(
                    spec(17, "catalyst"), spec(38, "catalyst"));
            case "offering_processor" -> List.of(spec(20, "wither_roses"));
            case "clibano_processor" -> List.of(spec(11, "enhancer"));
            case "spirit_rite_engine" -> List.of(new Spec(6, "gui.mekanism_magic.malum_work.totem_base"));
            case "dark_ritual_matrix" -> java.util.stream.IntStream.range(26, 40)
                    .mapToObj(index -> new Spec(index, "gui.mekanism_magic.dark_ritual.module")).toList();
            case "spirit_focusing_crucible" -> List.of(
                    new Spec(10, "gui.mekanism_magic.focusing.augment"), new Spec(11, "gui.mekanism_magic.focusing.augment"),
                    new Spec(12, "gui.mekanism_magic.focusing.augment"), new Spec(13, "gui.mekanism_magic.focusing.augment"),
                    new Spec(14, "gui.mekanism_magic.focusing.core"), new Spec(15, "gui.mekanism_magic.focusing.catalyzer"),
                    new Spec(20, "gui.mekanism_magic.focusing.catalyzer_augment"), new Spec(21, "gui.mekanism_magic.focusing.catalyzer_augment"),
                    new Spec(22, "gui.mekanism_magic.focusing.catalyzer_augment"), new Spec(23, "gui.mekanism_magic.focusing.catalyzer_augment"),
                    new Spec(24, "gui.mekanism_magic.focusing.catalyzer_augment"), new Spec(25, "gui.mekanism_magic.focusing.catalyzer_augment"),
                    new Spec(26, "gui.mekanism_magic.focusing.catalyzer_augment"), new Spec(27, "gui.mekanism_magic.focusing.catalyzer_augment"));
            case "hephaestus_forge_processor" -> List.of(
                    spec(24, "enhancer"), spec(25, "enhancer"),
                    spec(26, "enhancer"), spec(27, "enhancer"));
            default -> List.of();
        };
    }

    private static Spec spec(int index, String name) { return new Spec(index, "gui.mekanism_magic.retained." + name); }
    private static Spec universalSpec(int index, String name) { return new Spec(index, "gui.mekanism_magic.universal." + name); }

    public static List<Entry> entries(TileEntityMekanism tile) {
        var id = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
        if (id == null || !id.getNamespace().equals("mekanism_magic")) return List.of();
        if (tile instanceof NativeMagicMachineBlockEntity nativeTile) {
            List<Entry> result = new ArrayList<>();
            for (Spec spec : specs(id.getPath())) {
                IInventorySlot inventory = nativeTile.getLogicalSlot(spec.logicalSlot());
                if (inventory == null) throw new IllegalStateException("Missing retained slot " + id + "/" + spec.logicalSlot());
                result.add(new Entry(inventory, spec.tooltipKey()));
            }
            return List.copyOf(result);
        }
        if (tile instanceof IMekanismMagicAutomation automation) {
            String role = id.getPath().endsWith("_nature_altar_factory") ? "catalyst" : null;
            // The first two are the stable physical work-screen slots.
            // Paged overflow entries are storage views, not menu slots;
            // their presentation belongs to Nature's catalyst popup.
            if (role != null) return automation.mekanismMagicPersistentInputs().stream()
                    .limit(2)
                    .map(slot -> new Entry(slot, "gui.mekanism_magic.retained." + role)).toList();
        }
        return List.of();
    }
}
