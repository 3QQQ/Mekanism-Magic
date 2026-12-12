package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.ritual.RitualType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Only static structure predicates become paid modules. Real world/working media remain live. */
public final class DarkRitualEnvironment {
    private DarkRitualEnvironment() { }
    public static boolean qualifies(DarkRitualStructureModules.Profile profile, ServerLevel level, BlockPos pos,
                                    ItemStack module, ItemStack book, FluidStack medium) {
        if (DarkRitualStructureModules.profile(module).filter(p -> p == profile).isEmpty()) return false;
        if (!nativeProfile(profile)) return false;
        return switch (profile) {
            case NECROTURGY -> level.getSkyDarken() >= 4 && level.dimensionType().hasSkyLight();
            case ADEPT_NETHER, EXPERT_NETHER -> level.dimensionType().ultraWarm() || level.getBiome(pos).is(BiomeTags.IS_NETHER);
            case END -> level.dimension() == Level.END || level.getBiome(pos).is(BiomeTags.IS_END);
            case STORM -> level.canSeeSky(pos.above()) && level.isThundering();
            case FORGE -> medium.getFluid() == Fluids.LAVA && medium.getAmount() >= 1_000;
            case DEEP -> medium.getFluid() == Fluids.WATER && medium.getAmount() >= 1_000;
            case MAGIC -> book.getCount() == 1 && book.is(ItemTags.LECTERN_BOOKS);
            case SABBATH, DIVINATION -> DarkRitualStructureModules.lights(module) == 15;
            // Their original environmental alternatives are OR paid static structures, not extra hard gates.
            case ANIMATION, GEOTURGY, FROST, SKY, OVERGROWN -> true;
        };
    }

    public static boolean inventoryProfile(DarkRitualStructureModules.Profile profile) {
        return switch (profile) {
            case ANIMATION, GEOTURGY, FROST, SKY, OVERGROWN, FORGE, DEEP, MAGIC -> nativeProfile(profile);
            default -> false;
        };
    }

    /** Unlocks structure-dependent manufacturing through a fitted environment upgrade. */
    public static boolean inventoryCraftProfile(DarkRitualStructureModules.Profile profile) {
        return inventoryProfile(profile) || requiresInventoryEnvironment(profile) && nativeProfile(profile);
    }

    public static boolean requiresInventoryEnvironment(DarkRitualStructureModules.Profile profile) {
        return switch (profile) {
            case NECROTURGY, ADEPT_NETHER, EXPERT_NETHER, END, STORM -> true;
            default -> false;
        };
    }

    private static boolean nativeProfile(DarkRitualStructureModules.Profile profile) {
        var nativeType = RitualType.getRitualType(profile.id());
        // A third-party override can add new requirements/callbacks that this version bridge cannot represent.
        String expected = "com.Polarice3.Goety.common.ritual.type." + switch (profile) {
            case ADEPT_NETHER -> "AdeptNether"; case EXPERT_NETHER -> "ExpertNether";
            default -> profile.name().charAt(0) + profile.name().substring(1).toLowerCase(java.util.Locale.ROOT);
        } + "RitualType";
        return nativeType != null && nativeType.getClass().getName().equals(expected);
    }
}
