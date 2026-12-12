package com.example.mekanismmagic.integration.malum;

import com.sammy.malum.core.systems.artifice.ArtificeAttributeData;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeType;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/** Native CODEC omits the three core attribute values. Preserve all thirteen, including tuning modifiers. */
final class FocusingAttributeState {
    private FocusingAttributeState() { }
    static CompoundTag save(ArtificeAttributeData attributes) {
        CompoundTag tag = (CompoundTag) ArtificeAttributeData.CODEC.encodeStart(NbtOps.INSTANCE, attributes).getOrThrow();
        ListTag complete = new ListTag();
        for (var type : ArtificeAttributeType.CRUCIBLE_ATTRIBUTES) complete.add(ArtificeAttributeValue.CODEC
                .encodeStart(NbtOps.INSTANCE, type.getAttributeValue(attributes)).getOrThrow());
        tag.put("completeValues", complete);
        return tag;
    }
    static ArtificeAttributeData load(CompoundTag tag) {
        var attributes = ArtificeAttributeData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        for (Tag encoded : tag.getList("completeValues", Tag.TAG_COMPOUND)) {
            var value = ArtificeAttributeValue.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
            value.type.getAttributeValue(attributes).copyFrom(value);
        }
        return attributes;
    }
    static void copyValues(ArtificeAttributeData source, ArtificeAttributeData target) {
        for (var type : ArtificeAttributeType.CRUCIBLE_ATTRIBUTES) type.getAttributeValue(target).copyFrom(type.getAttributeValue(source));
        target.tunedAttribute = source.tunedAttribute;
        target.demandsFuel = source.demandsFuel;
        target.chainProcessingBonus = source.chainProcessingBonus;
        target.sympathyDamageStacks = source.sympathyDamageStacks;
        target.sympathyBuffStrength = source.sympathyBuffStrength;
        target.sympathyBuffedCycles = source.sympathyBuffedCycles;
    }
}
