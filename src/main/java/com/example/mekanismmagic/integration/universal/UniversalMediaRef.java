package com.example.mekanismmagic.integration.universal;

import net.minecraft.nbt.CompoundTag;

import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.*;

/** Stable inventory role and relative offset; neither menu order nor widget positions are persisted. */
record UniversalMediaRef(Group group, int relativeIndex) {
    static final int FIRST_EXTRA = CHALK_SLOT_START;
    static final int END = FIRST_EXTRA + 3;
    static final int[] DEDICATED = {CONTAINMENT_SLOT, FIRST_EXTRA, FIRST_EXTRA + 1, FIRST_EXTRA + 2};
    private static final int[] MEDIA_SLOTS = {CONTAINMENT_SLOT, FIRST_EXTRA, FIRST_EXTRA + 1, FIRST_EXTRA + 2, SACRIFICE_SLOT, RITUAL_SLOT, ACTIVATION_SLOT};
    static boolean shared(int slot) {
        return slot == CONTAINMENT_SLOT || slot == SACRIFICE_SLOT || slot >= FIRST_EXTRA && slot < END;
    }

    enum Group { MEDIA, MATERIAL }

    static UniversalMediaRef fromLogical(int slot) {
        for (int i = 0; i < MEDIA_SLOTS.length; i++) {
            if (MEDIA_SLOTS[i] == slot) return new UniversalMediaRef(Group.MEDIA, i);
        }
        return slot >= 0 && slot < INPUT_SLOTS ? new UniversalMediaRef(Group.MATERIAL, slot) : null;
    }

    static UniversalMediaRef read(CompoundTag tag) {
        int index = tag.getInt("index");
        return switch (tag.getString("group")) {
            case "media" -> index >= 0 && index < MEDIA_SLOTS.length ? new UniversalMediaRef(Group.MEDIA, index) : null;
            case "material" -> index >= 0 && index < INPUT_SLOTS ? new UniversalMediaRef(Group.MATERIAL, index) : null;
            default -> null;
        };
    }

    int logicalSlot() { return group == Group.MEDIA ? MEDIA_SLOTS[relativeIndex] : relativeIndex; }

    CompoundTag save(int count) {
        var tag = new CompoundTag();
        tag.putString("group", group == Group.MEDIA ? "media" : "material");
        tag.putInt("index", relativeIndex);
        tag.putInt("count", count);
        return tag;
    }
}
