package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.tile.TileAltar;
import mekanism.api.text.ILangEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.List;

/** Registry identities and physical inventory roles, never selected from a client packet. */
public enum AstralAdvancedMachineKind implements ILangEntry {
    ILLUMINATION_ALTAR_ASSEMBLER("illumination_altar_assembler", Family.ALTAR, 0),
    RESONANCE_ALTAR_ASSEMBLER("resonance_altar_assembler", Family.ALTAR, 1),
    LUMINANCE_ALTAR_ASSEMBLER("luminance_altar_assembler", Family.ALTAR, 2),
    RADIANCE_ALTAR_ASSEMBLER("radiance_altar_assembler", Family.ALTAR, 3),
    FOCAL_TRANSMUTER("focal_transmuter", Family.TRANSMUTATION, -1),
    FOCAL_COMBINER("focal_combiner", Family.COMBINATION, -1),
    LUMEN_GENERATOR("lumen_generator", Family.GENERATION, -1),
    LUMEN_ALCHEMY_FURNACE("lumen_alchemy_furnace", Family.ALCHEMY, -1),
    LUMEN_CRYSTALLIZATION_CHAMBER("lumen_crystallization_chamber", Family.CRYSTALLIZATION, -1),
    CELESTIAL_CRYSTAL_CULTIVATOR("celestial_crystal_cultivator", Family.CELESTIAL, -1),
    DYNAMISM_GEM_CULTIVATOR("dynamism_gem_cultivator", Family.GEM, -1),
    ITEM_ATTUNEMENT_STATION("item_attunement_station", Family.ATTUNEMENT, -1),
    STARMETAL_CHISELING_WORKBENCH("starmetal_chiseling_workbench", Family.CHISELING, -1),
    TREE_BEACON_HARVESTER("tree_beacon_harvester", Family.TREE, -1);

    public static final int WIDTH = AstralWorkAreaLayout.WIDTH, HEIGHT = AstralWorkAreaLayout.COMPLEX_HEIGHT;
    public final String id;
    public final Family family;
    public final int tier;
    AstralAdvancedMachineKind(String id, Family family, int tier) { this.id = id; this.family = family; this.tier = tier; }
    @Override public String getTranslationKey() { return "container.mekanism_magic." + id; }
    public TileAltar.AltarType altarType() { if (tier < 0) throw new IllegalStateException("Not an altar"); return TileAltar.AltarType.values()[tier]; }
    public static AstralAdvancedMachineKind from(BlockState state) {
        var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!key.getNamespace().equals("mekanism_magic")) throw new IllegalArgumentException("Foreign Astral workstation");
        return Arrays.stream(values()).filter(k -> k.id.equals(key.getPath())).findFirst().orElseThrow();
    }
    public int mainCount() { return switch (family) { case ALTAR, COMBINATION -> 9; case CELESTIAL, GEM -> 5; case GENERATION, ALCHEMY, CRYSTALLIZATION, ATTUNEMENT, CHISELING -> 1; default -> 0; }; }
    public boolean hasFluid() { return family == Family.ALTAR || family == Family.GENERATION || family == Family.ALCHEMY || family == Family.CRYSTALLIZATION || family == Family.CELESTIAL || family == Family.GEM; }
    public boolean producesLumen() { return family == Family.GENERATION || family == Family.ALCHEMY; }
    public int height() {
        return switch (family) {
            case GENERATION, ALCHEMY -> AstralWorkAreaLayout.LUMEN_HEIGHT;
            case ATTUNEMENT, TRANSMUTATION -> AstralWorkAreaLayout.SIMPLE_HEIGHT;
            case TREE, CHISELING -> AstralWorkAreaLayout.MULTI_OUTPUT_HEIGHT;
            default -> HEIGHT;
        };
    }
    public int instrumentY() { return switch (family) {
        case GENERATION, ALCHEMY -> AstralWorkAreaLayout.LUMEN_FOOTER_Y;
        case ATTUNEMENT, TRANSMUTATION -> AstralWorkAreaLayout.SIMPLE_FOOTER_Y;
        case TREE, CHISELING -> AstralWorkAreaLayout.MULTI_OUTPUT_FOOTER_Y;
        default -> AstralWorkAreaLayout.COMPLEX_FOOTER_Y;
    }; }
    public int outputCount() { return switch (family) { case GENERATION, ALCHEMY -> 0; case GEM, ATTUNEMENT, CRYSTALLIZATION, TRANSMUTATION -> 1; case CELESTIAL -> 2; default -> 4; }; }
    public boolean hasFocusCrystal() { return family == Family.ALTAR || family == Family.TRANSMUTATION || family == Family.COMBINATION || family == Family.TREE; }
    public List<Integer> moduleRoles() {
        java.util.ArrayList<Integer> roles = new java.util.ArrayList<>();
        if (family == Family.ALTAR) {
            for (int i = 9; i < 34; i++) if (i != 21) roles.add(i);
            for (int i = 34; i < 42; i++) roles.add(i);
            roles.add(56); roles.add(57);
        }
        if (hasFocusCrystal()) roles.add(42);
        if (family == Family.CHISELING) roles.add(43);
        if (family == Family.ATTUNEMENT) roles.add(55);
        return List.copyOf(roles);
    }
    public static int slotX(int logical) {
        if (logical < 9) return AstralWorkAreaLayout.mainX(logical);
        if (logical == 45 || logical == 46) return 8;
        if (logical == 44) return 74;
        if (logical >= 47 && logical < 55) return AstralWorkAreaLayout.outputX(logical - 47);
        return 220 + ((logical - 9) % 6) * 18;
    }
    public static int slotY(int logical) {
        if (logical < 9) return AstralWorkAreaLayout.mainY(logical);
        if (logical == 45) return AstralWorkAreaLayout.COMPLEX_VESSEL_Y;
        if (logical == 46) return AstralWorkAreaLayout.COMPLEX_VESSEL_Y + AstralWorkAreaLayout.VESSEL_STEP;
        if (logical == 44) return AstralWorkAreaLayout.mainY(5);
        if (logical >= 47 && logical < 55) return AstralWorkAreaLayout.outputY(logical - 47);
        return 108 + ((logical - 9) / 6) * 18;
    }
    public enum Family { ALTAR, TRANSMUTATION, COMBINATION, GENERATION, ALCHEMY, CRYSTALLIZATION, CELESTIAL, GEM, ATTUNEMENT, CHISELING, TREE }
}
