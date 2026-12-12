package com.example.mekanismmagic.integration.universal;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Keeps data loading aligned with the two independent registry gates. */
public record UniversalProductionEnabledCondition(Profile profile) implements ICondition {
    public static final MapCodec<UniversalProductionEnabledCondition> CODEC = StringRepresentable.fromEnum(Profile::values)
            .optionalFieldOf("profile", Profile.ANY)
            .xmap(UniversalProductionEnabledCondition::new, UniversalProductionEnabledCondition::profile);

    @Override
    public boolean test(IContext context) {
        return switch (profile) {
            case ANY -> UniversalProductionRegistries.isEnabled();
            case RESOURCE -> UniversalProductionRegistries.isResourceEnabled();
            case COLLECTOR -> UniversalProductionRegistries.isCollectorEnabled();
        };
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    public enum Profile implements StringRepresentable {
        ANY("any"),
        RESOURCE("resource"),
        COLLECTOR("collector");

        private final String name;

        Profile(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
