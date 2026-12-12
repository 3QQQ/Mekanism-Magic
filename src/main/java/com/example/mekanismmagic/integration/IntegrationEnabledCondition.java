package com.example.mekanismmagic.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Data resources use the same installed-version gate as their machine registrations. */
public record IntegrationEnabledCondition(String modId) implements ICondition {
    public static final MapCodec<IntegrationEnabledCondition> CODEC = Codec.STRING
            .fieldOf("mod_id").xmap(IntegrationEnabledCondition::new, IntegrationEnabledCondition::modId);

    @Override
    public boolean test(IContext context) {
        return ModCompatibility.verifiedIntegrationEnabled(modId);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
