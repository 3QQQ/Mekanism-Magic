package com.example.mekanismmagic.integration.common.resource;

import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.minecraft.resources.ResourceLocation;

/** Stable native lumen identities. One point is one integer LumenStack amount, not one flask. */
public final class LumenResources {
    public static final List<String> NAMES = List.of("aevitas", "armara", "discidia", "evorsio", "vicio",
            "virel", "solyn", "nullae", "caldor", "hyle", "dynamis", "aion", "akasha", "prismatic");
    public static final List<ResourceLocation> IDS = NAMES.stream()
            .map(name -> ResourceLocation.fromNamespaceAndPath("astralsorcery", name)).toList();
    public static final int CHANNELS = 14;
    public static final int FLASK_POINTS = 500;
    private static volatile ToIntFunction<ResourceLocation> colors = ignored -> 0x88DDFF;

    private LumenResources() { }

    public static boolean contains(ResourceLocation id) { return id != null && IDS.contains(id); }
    public static int channel(ResourceLocation id) { return id == null ? -1 : IDS.indexOf(id); }
    public static boolean validChannel(int channel) { return channel >= 0 && channel < CHANNELS; }
    public static void registerColors(ToIntFunction<ResourceLocation> provider) { colors = Objects.requireNonNull(provider); }
    public static int color(int channel) {
        return validChannel(channel) ? colors.applyAsInt(IDS.get(channel)) & 0xFFFFFF : 0x88DDFF;
    }
}
