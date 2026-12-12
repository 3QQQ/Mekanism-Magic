package com.example.mekanismmagic.integration.universal;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** A selected exchange always debits its exact input type and credits its exact output type. */
public record UniversalMagicExchangeRecipe(ResourceLocation id, ResourceLocation input, int inputAmount,
                                            ResourceLocation output, int outputAmount, int duration) {
    private static final int MAGIC_PER_BATCH = 1_000;
    private static final int TICKS = 40;
    private static List<UniversalMagicExchangeRecipe> cached = List.of();
    private static List<EarlyMagicSource.ExchangeType> cachedTypes = List.of();

    public static synchronized List<UniversalMagicExchangeRecipe> available() {
        var types = EarlyMagicSource.exchangeTypes();
        if (!types.equals(cachedTypes)) {
            List<UniversalMagicExchangeRecipe> recipes = new ArrayList<>();
            for (var type : types) {
                addPair(recipes, type.id(), MAGIC_PER_BATCH * type.nativeUnitsPerMagic());
            }
            cached = List.copyOf(recipes);
            cachedTypes = List.copyOf(types);
        }
        return cached;
    }

    private static void addPair(List<UniversalMagicExchangeRecipe> recipes, ResourceLocation nativeType, int nativeAmount) {
        ResourceLocation common = UniversalMagicResources.COMMON;
        String path = "exchange/" + nativeType.getNamespace() + "/" + nativeType.getPath();
        recipes.add(new UniversalMagicExchangeRecipe(ResourceLocation.fromNamespaceAndPath("mekanism_magic", path + "/to_magic"),
                nativeType, nativeAmount, common, MAGIC_PER_BATCH, TICKS));
        recipes.add(new UniversalMagicExchangeRecipe(ResourceLocation.fromNamespaceAndPath("mekanism_magic", path + "/from_magic"),
                common, MAGIC_PER_BATCH, nativeType, nativeAmount, TICKS));
    }
}
