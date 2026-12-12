package com.example.mekanismmagic.integration.universal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Stores a paid batch without serializing an overfilled ItemStack. */
record UniversalPendingOutput(ItemStack sample, int count) {
    static final Codec<UniversalPendingOutput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.CODEC.fieldOf("sample").forGetter(UniversalPendingOutput::sample),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(UniversalPendingOutput::count)
    ).apply(instance, UniversalPendingOutput::new));
    static final StreamCodec<RegistryFriendlyByteBuf, UniversalPendingOutput> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, UniversalPendingOutput::sample,
            ByteBufCodecs.VAR_INT, UniversalPendingOutput::count,
            UniversalPendingOutput::new);

    UniversalPendingOutput(ItemStack result) {
        this(result.copyWithCount(1), result.getCount());
    }

    ItemStack stack() {
        return count > 0 ? sample.copyWithCount(count) : ItemStack.EMPTY;
    }
}
