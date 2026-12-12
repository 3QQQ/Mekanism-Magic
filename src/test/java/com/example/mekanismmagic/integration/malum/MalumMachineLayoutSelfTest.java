package com.example.mekanismmagic.integration.malum;

import java.util.ArrayList;
import java.util.List;

/** Pure geometry for all nine Malum decks; native role identities remain covered by the client suite. */
public final class MalumMachineLayoutSelfTest {
    private record Box(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
        boolean overlaps(Box other) {
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
    }
    private record Deck(String name, int width, int height, List<Box> slots, List<Box> summaries, Box arrow) { }

    private MalumMachineLayoutSelfTest() { }

    public static void main(String[] args) {
        var decks = new ArrayList<Deck>();
        decks.add(grid("spirit_infusion_chamber"));
        decks.add(grid("spirit_repair_chamber"));
        var focusing = new ArrayList<Box>();
        focusing.add(slot(SpiritFocusingLayout.IMPETUS_X, SpiritFocusingLayout.IMPETUS_Y));
        focusing.add(slot(SpiritFocusingLayout.ENERGY_X, SpiritFocusingLayout.ENERGY_Y));
        focusing.add(slot(SpiritFocusingLayout.FUEL_X, SpiritFocusingLayout.FUEL_Y));
        for (int i = 0; i < 4; i++) {
            focusing.add(slot(SpiritFocusingLayout.spiritX(i), SpiritFocusingLayout.spiritY(i)));
            focusing.add(slot(SpiritFocusingLayout.outputX(i), SpiritFocusingLayout.outputY(i)));
        }
        decks.add(new Deck("spirit_focusing_crucible", SpiritFocusingLayout.WIDTH, SpiritFocusingLayout.HEIGHT, focusing, List.of(),
                arrow(SpiritFocusingLayout.PROGRESS_X, SpiritFocusingLayout.PROGRESS_Y)));
        decks.add(new Deck("runic_inscriber", 176, MalumMachineLayout.RUNIC_HEIGHT, List.of(
                slot(MalumMachineLayout.RUNIC_PRIMARY_X, MalumMachineLayout.RUNIC_PRIMARY_Y),
                slot(MalumMachineLayout.RUNIC_AUXILIARY_X, MalumMachineLayout.RUNIC_AUXILIARY_Y),
                slot(MalumMachineLayout.RUNIC_AUXILIARY_X, MalumMachineLayout.RUNIC_AUXILIARY_Y + 18),
                slot(MalumMachineLayout.RUNIC_OUTPUT_X, MalumMachineLayout.RUNIC_OUTPUT_Y),
                slot(MalumMachineLayout.RUNIC_ENERGY_X, MalumMachineLayout.RUNIC_ENERGY_Y)), List.of(),
                arrow(MalumMachineLayout.RUNIC_PROGRESS_X, MalumMachineLayout.RUNIC_PROGRESS_Y)));
        var binding = worldEnergy();
        for (int i = 0; i < 9; i++) {
            binding.add(slot(MalumWorldWorkLayout.bindingMaterialX(i), MalumWorldWorkLayout.bindingY(i)));
            binding.add(slot(MalumWorldWorkLayout.bindingSpiritX(i), MalumWorldWorkLayout.bindingY(i)));
        }
        binding.add(slot(MalumWorldWorkLayout.BINDING_IGNITER_X, MalumWorldWorkLayout.BINDING_IGNITER_Y));
        decks.add(new Deck("soulbinding_furnace", MalumWorldWorkLayout.BINDING_WIDTH, MalumWorldWorkLayout.BINDING_HEIGHT,
                binding, List.of(summary(MalumWorldWorkLayout.BINDING_SUMMARY_X, MalumWorldWorkLayout.BINDING_SUMMARY_Y, MalumWorldWorkLayout.BINDING_SUMMARY_WIDTH)), null));
        var collector = worldEnergy();
        for (int i = 0; i < 9; i++) collector.add(slot(MalumWorldWorkLayout.collectorOutputX(i), MalumWorldWorkLayout.collectorOutputY(i)));
        decks.add(new Deck("spirit_collector", MalumWorldWorkLayout.COLLECTOR_WIDTH, MalumWorldWorkLayout.COLLECTOR_HEIGHT,
                collector, List.of(summary(MalumWorldWorkLayout.COLLECTOR_SUMMARY_X, MalumWorldWorkLayout.COLLECTOR_SUMMARY_Y, MalumWorldWorkLayout.COLLECTOR_SUMMARY_WIDTH)), null));
        var well = worldEnergy();
        well.add(slot(MalumWorldWorkLayout.WELL_FEED_X, MalumWorldWorkLayout.WELL_FEED_Y));
        for (int i = 0; i < 4; i++) well.add(slot(MalumWorldWorkLayout.wellOutputX(i), MalumWorldWorkLayout.wellOutputY(i)));
        decks.add(new Deck("miniature_weeping_well", MalumWorldWorkLayout.WELL_WIDTH, MalumWorldWorkLayout.WELL_HEIGHT,
                well, List.of(summary(MalumWorldWorkLayout.WELL_SUMMARY_X, MalumWorldWorkLayout.WELL_SUMMARY_Y, MalumWorldWorkLayout.WELL_SUMMARY_WIDTH)),
                arrow(MalumWorldWorkLayout.WELL_PROGRESS_X, MalumWorldWorkLayout.WELL_PROGRESS_Y)));
        var rite = worldEnergy();
        for (int i = 0; i < 5; i++) rite.add(slot(MalumWorldWorkLayout.riteRuneX(i), MalumWorldWorkLayout.RITE_RUNE_Y));
        rite.add(slot(MalumWorldWorkLayout.RITE_WOOD_X, MalumWorldWorkLayout.RITE_WOOD_Y));
        decks.add(new Deck("spirit_rite_engine", MalumWorldWorkLayout.RITE_WIDTH, MalumWorldWorkLayout.RITE_HEIGHT,
                rite, List.of(summary(MalumWorldWorkLayout.RITE_SUMMARY_X, MalumWorldWorkLayout.RITE_SUMMARY_Y, MalumWorldWorkLayout.RITE_SUMMARY_WIDTH)), null));
        var transmuter = worldEnergy();
        for (int x : new int[]{MalumWorldWorkLayout.TRANSMUTER_CATALYST_X, MalumWorldWorkLayout.TRANSMUTER_INPUT_X, MalumWorldWorkLayout.TRANSMUTER_OUTPUT_X}) {
            transmuter.add(slot(x, MalumWorldWorkLayout.TRANSMUTER_SLOT_Y));
        }
        decks.add(new Deck("unchained_transmuter", MalumWorldWorkLayout.TRANSMUTER_WIDTH, MalumWorldWorkLayout.TRANSMUTER_HEIGHT,
                transmuter, List.of(summary(MalumWorldWorkLayout.TRANSMUTER_SUMMARY_X, MalumWorldWorkLayout.TRANSMUTER_SUMMARY_Y, MalumWorldWorkLayout.TRANSMUTER_SUMMARY_WIDTH)),
                arrow(MalumWorldWorkLayout.TRANSMUTER_PROGRESS_X, MalumWorldWorkLayout.TRANSMUTER_PROGRESS_Y)));
        require(decks.size() == 9, "A Malum machine is not covered");
        for (Deck deck : decks) check(deck);
        checkFlow();
        System.out.println("MalumMachineLayoutSelfTest: nine compact decks, complete native frames, 4px clearances, real processing flows and 5+4 collector rows passed");
    }

    private static Deck grid(String name) {
        var slots = new ArrayList<Box>();
        slots.add(slot(MalumMachineLayout.PRIMARY_X, MalumMachineLayout.PRIMARY_Y));
        slots.add(slot(MalumMachineLayout.ENERGY_X, MalumMachineLayout.ENERGY_Y));
        slots.add(slot(MalumMachineLayout.OUTPUT_X, MalumMachineLayout.OUTPUT_Y));
        for (int i = 0; i < 15; i++) slots.add(slot(MalumMachineLayout.auxiliaryX(i), MalumMachineLayout.auxiliaryY(i)));
        require(slots.size() == 18, "The 15 auxiliary roles were flattened or lost");
        return new Deck(name, MalumMachineLayout.GRID_WIDTH, MalumMachineLayout.GRID_HEIGHT, slots, List.of(),
                arrow(MalumMachineLayout.PROGRESS_X, MalumMachineLayout.PROGRESS_Y));
    }

    private static void check(Deck deck) {
        int caption = deck.height - 94;
        require(deck.height <= 194, deck.name + ": no oversized work deck");
        var obstacles = new ArrayList<Box>(deck.slots);
        obstacles.addAll(deck.summaries);
        if (deck.arrow != null) obstacles.add(deck.arrow);
        for (int i = 0; i < obstacles.size(); i++) {
            Box current = obstacles.get(i);
            require(current.x >= 4 && current.right() <= deck.width - 16, deck.name + ": side inset/power bar clearance");
            require(current.y >= 22 && current.bottom() <= caption - 4, deck.name + ": header or inventory caption clearance");
            for (int j = 0; j < i; j++) require(!current.overlaps(obstacles.get(j)), deck.name + ": slot/widget overlap " + i + "/" + j);
        }
        for (Box frame : deck.slots) require(frame.width == 18 && frame.height == 18, deck.name + ": actual slot frame is not native 18px");
        if (deck.arrow != null) require(deck.arrow.width == 25 && deck.arrow.height == 9, deck.name + ": progress arrow was stretched");
    }

    private static void checkFlow() {
        flow(MalumMachineLayout.PROGRESS_X, MalumMachineLayout.PROGRESS_Y, MalumMachineLayout.auxiliaryX(4) + 17,
                MalumMachineLayout.OUTPUT_X - 1, MalumMachineLayout.PRIMARY_Y + 8);
        flow(SpiritFocusingLayout.PROGRESS_X, SpiritFocusingLayout.PROGRESS_Y, SpiritFocusingLayout.spiritX(1) + 17,
                SpiritFocusingLayout.outputX(0) - 1, SpiritFocusingLayout.spiritY(0) + 17);
        flow(MalumMachineLayout.RUNIC_PROGRESS_X, MalumMachineLayout.RUNIC_PROGRESS_Y, MalumMachineLayout.RUNIC_AUXILIARY_X + 17,
                MalumMachineLayout.RUNIC_OUTPUT_X - 1, MalumMachineLayout.RUNIC_PRIMARY_Y + 8);
        flow(MalumWorldWorkLayout.WELL_PROGRESS_X, MalumWorldWorkLayout.WELL_PROGRESS_Y, MalumWorldWorkLayout.WELL_FEED_X + 17,
                MalumWorldWorkLayout.wellOutputX(0) - 1, MalumWorldWorkLayout.WELL_FEED_Y + 8);
        flow(MalumWorldWorkLayout.TRANSMUTER_PROGRESS_X, MalumWorldWorkLayout.TRANSMUTER_PROGRESS_Y, MalumWorldWorkLayout.TRANSMUTER_INPUT_X + 17,
                MalumWorldWorkLayout.TRANSMUTER_OUTPUT_X - 1, MalumWorldWorkLayout.TRANSMUTER_SLOT_Y + 8);
        require(MalumWorldWorkLayout.collectorOutputX(0) == 54 && MalumWorldWorkLayout.collectorOutputX(4) == 126
                && MalumWorldWorkLayout.collectorOutputX(5) == 63 && MalumWorldWorkLayout.collectorOutputX(8) == 117,
                "The collector's 5+4 row frame centers differ");
    }

    private static void flow(int x, int y, int inputRight, int outputLeft, int centerY) {
        require(x - inputRight >= 4 && outputLeft - (x + 25) >= 4, "Native arrow does not sit between actual input and output frames");
        require(Math.abs(2 * x + 25 - inputRight - outputLeft) <= 1, "Native arrow is not centered between the complete slot frames");
        require(Math.abs(y + 4.5 - centerY) <= .5, "Native arrow is not vertically centered on its input/output bank");
    }
    private static Box slot(int x, int y) { return new Box(x - 1, y - 1, 18, 18); }
    private static Box arrow(int x, int y) { return new Box(x, y, 25, 9); }
    private static Box summary(int x, int y, int width) { return new Box(x, y, width, 12); }
    private static ArrayList<Box> worldEnergy() { return new ArrayList<>(List.of(slot(8, 28))); }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
