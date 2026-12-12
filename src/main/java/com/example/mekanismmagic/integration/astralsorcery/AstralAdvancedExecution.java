package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/** Only the new family dispatches here; old machines keep their independent executors. */
public final class AstralAdvancedExecution {
    private AstralAdvancedExecution() { }
    /** Invalidate only UNPAID partial work, never paid crop state, receipts or world tickets. */
    public static void materialChanged(AstralAdvancedMachineBlockEntity machine) {
        switch (machine.kind().family) {
            case ALTAR -> AstralAltarExecution.materialChanged(machine);
            case TRANSMUTATION, COMBINATION -> AstralFocalExecution.materialChanged(machine);
            case CHISELING -> {
                var state = machine.process().copy();
                state.remove("chisel_input"); state.remove("chisel_tool"); state.remove("chisel_ticks");
                machine.state(state); machine.progress(0, AstralChiselingExecution.STROKE_TICKS);
            }
            case ATTUNEMENT -> {
                var state = machine.process().copy();
                state.remove("attunement_input"); state.remove("attunement_constellation"); state.remove("attunement_ticks");
                machine.state(state); machine.progress(0, 500);
            }
            case CELESTIAL, GEM -> {
                if (machine.process().contains("crop")) return;
                var state = machine.process().copy(); state.remove("formation_signature"); state.remove("formation_inputs");
                machine.state(state); machine.progress(0, 1);
            }
            default -> { }
        }
    }
    public static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        return switch (machine.kind().family) {
            case ALTAR -> AstralAltarExecution.tick(machine);
            case TRANSMUTATION, COMBINATION -> AstralFocalExecution.tick(machine);
            case GENERATION, ALCHEMY -> AstralLumenExecution.generation(machine);
            case CRYSTALLIZATION -> AstralLumenExecution.crystallization(machine);
            case CELESTIAL, GEM -> AstralCultivationExecution.tick(machine);
            case ATTUNEMENT -> AstralAttunementExecution.tick(machine);
            case CHISELING -> AstralChiselingExecution.tick(machine);
            case TREE -> machine.isInternalMode() ? AstralInternalTreeExecution.tick(machine) : AstralTreeExecution.tick(machine);
        };
    }
    public static Set<ResourceLocation> inputLumenTypes(AstralAdvancedMachineBlockEntity machine) {
        if (machine.server() == null) return Set.of();
        return switch (machine.kind().family) {
            case ALTAR -> AstralAltarExecution.inputLumenTypes(machine);
            case GENERATION, ALCHEMY, CRYSTALLIZATION -> AstralLumenExecution.inputTypes(machine);
            case TREE -> Set.of(AstralLumenBuffer.id(LumenAS.AEVITAS.get()));
            default -> Set.of();
        };
    }
}
