package com.example.mekanismmagic.integration.universal;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Recipe/loot availability follows the same optional-content gate as registration. */
public record UniversalMachineEnabledCondition(Availability profile) implements ICondition {
    public static final MapCodec<UniversalMachineEnabledCondition> CODEC =
            StringRepresentable.fromEnum(Availability::values)
                    .optionalFieldOf("profile", Availability.CONVERSION)
                    .xmap(UniversalMachineEnabledCondition::new, UniversalMachineEnabledCondition::profile);

    @Override
    public boolean test(IContext context) {
        return switch (profile) {
            case CONVERSION -> UniversalMachineContentModule.isConversionEnabled();
            case ASSEMBLY -> UniversalMachineContentModule.isAssemblyEnabled();
            case RITUAL -> UniversalMachineContentModule.isRitualEnabled();
            case MATRIX -> UniversalMachineContentModule.isMatrixEnabled();
            case CONVERSION_FACTORY_EXTRAS -> UniversalFactoryRegistries.extrasEnabled(UniversalMachineProfile.CONVERSION);
            case ASSEMBLY_FACTORY_EXTRAS -> UniversalFactoryRegistries.extrasEnabled(UniversalMachineProfile.ASSEMBLY);
        };
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    public enum Availability implements StringRepresentable {
        CONVERSION("conversion"),
        ASSEMBLY("assembly"),
        RITUAL("ritual"),
        MATRIX("matrix"),
        CONVERSION_FACTORY_EXTRAS("conversion_factory_extras"),
        ASSEMBLY_FACTORY_EXTRAS("assembly_factory_extras");

        private final String name;

        Availability(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
