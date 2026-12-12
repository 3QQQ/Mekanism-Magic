package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;

import java.util.ArrayList;
import java.util.List;

/** Full 18px visual frames, native progress dimensions and compact readouts across all eight Goety machines. */
public final class GoetyCompactLayoutSelfTest {
    public static void main(String[] args) {
        cursed();
        grim();
        necrotic();
        pulverization();
        witch();
        darkRitual();
        absorption();
        mending();
        System.out.println("Eight Goety machine decks: real frame borders, centered native arrows, caption gaps and compact readouts passed");
    }

    private static void cursed() {
        Box input = frame(64, 35), output = frame(116, 35);
        Box arrow = bar(GoetyCompactLayout.CURSED_ARROW_X, GoetyCompactLayout.CURSED_ARROW_Y);
        deck(GoetyCompactLayout.WIDTH, GoetyCompactLayout.CURSED_HEIGHT,
                List.of(input, output, frame(64, 53)), List.of(arrow));
        centeredBar(input, output, arrow);
    }

    private static void grim() {
        List<Box> slots = new ArrayList<>(), arrows = new ArrayList<>();
        for (int lane = 0; lane < GrimInfusionLayout.LANES; lane++) {
            Box input = frame(GrimInfusionLayout.inputX(lane), GrimInfusionLayout.slotY(lane));
            Box output = frame(GrimInfusionLayout.outputX(lane), GrimInfusionLayout.slotY(lane));
            Box arrow = bar(GrimInfusionLayout.arrowX(lane), GrimInfusionLayout.arrowY(lane));
            slots.add(input); slots.add(output); arrows.add(arrow);
            centeredBar(input, output, arrow);
        }
        slots.add(frame(GrimInfusionLayout.ENERGY_X, GrimInfusionLayout.ENERGY_Y));
        deck(GrimInfusionLayout.WIDTH, GrimInfusionLayout.HEIGHT, slots, arrows);
        require(GrimInfusionLayout.WIDTH - 12 - frame(GrimInfusionLayout.outputX(3), GrimInfusionLayout.slotY(3)).right() >= 4,
                "Grim output must leave four pixels before the power bar");
    }

    private static void necrotic() {
        List<Box> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) slots.add(frame(NecroticFabricationLayout.inputX(i), NecroticFabricationLayout.inputY(i)));
        Box output = frame(148, 39), arrow = bar(NecroticFabricationLayout.ARROW_X, NecroticFabricationLayout.ARROW_Y);
        slots.add(output); slots.add(frame(8, 28)); slots.add(frame(8, 60));
        deck(NecroticFabricationLayout.WIDTH, NecroticFabricationLayout.HEIGHT, slots, List.of(arrow));
        // The source is the complete multi-slot bank, not whichever individual input happened to be populated.
        centeredBar(new Box(41, 30, 54, 36), output, arrow);
        require(MachinePanelLayout.inventoryLabelY(NecroticFabricationLayout.HEIGHT) - frame(8, 60).bottom() >= 5,
                "Necrotic source needs five pixels before the inventory caption");
    }

    private static void pulverization() {
        Box focus = frame(44, 36), input = frame(64, 64), sideProduct = frame(126, 36), blockProduct = frame(126, 64);
        List<Box> slots = List.of(frame(8, 36), focus, frame(44, 64), input, sideProduct, blockProduct);
        Box worldArrow = bar(PulverizationLayout.ARROW_X, PulverizationLayout.ARROW_Y);
        Box internalArrow = bar(PulverizationLayout.INTERNAL_ARROW_X, PulverizationLayout.INTERNAL_ARROW_Y);
        deck(PulverizationLayout.WIDTH, PulverizationLayout.HEIGHT, slots, List.of(worldArrow));
        deck(PulverizationLayout.WIDTH, PulverizationLayout.HEIGHT, slots, List.of(internalArrow));
        centeredBar(focus, sideProduct, worldArrow);
        centeredBar(input, blockProduct, internalArrow);
    }

    private static void witch() {
        List<Box> slots = new ArrayList<>(List.of(frame(52, 30), frame(80, 30), frame(146, 30), frame(52, 68),
                frame(80, 68), frame(8, 64), frame(8, 28)));
        for (int i = 0; i < 3; i++) slots.add(frame(WitchBrewingVatLayout.poleX(i), 68));
        Box arrow = bar(WitchBrewingVatLayout.ARROW_X, WitchBrewingVatLayout.ARROW_Y);
        deck(WitchBrewingVatLayout.WIDTH, WitchBrewingVatLayout.HEIGHT, slots,
                List.of(arrow, new Box(29, 25, 16, 58), new Box(52, 50, 112, 14)));
        centeredBar(frame(80, 30), frame(146, 30), arrow);
    }

    private static void darkRitual() {
        List<Box> slots = new ArrayList<>();
        for (int i = 0; i < 12; i++) slots.add(frame(DarkRitualLayout.materialX(i), DarkRitualLayout.materialY(i)));
        for (int i = 0; i < 4; i++) slots.add(frame(DarkRitualLayout.productX(i), DarkRitualLayout.productY(i)));
        Box activation = frame(DarkRitualLayout.ACTIVATION_X, DarkRitualLayout.ACTIVATION_Y);
        slots.add(activation);
        slots.addAll(List.of(frame(8, 22), frame(8, 44), frame(8, 66), frame(8, 88), frame(42, 91), frame(96, 91), frame(114, 91)));
        Box arrow = new Box(DarkRitualLayout.ARROW_X, DarkRitualLayout.ARROW_Y, 8, 20);
        deck(DarkRitualLayout.WIDTH, DarkRitualLayout.HEIGHT, slots,
                List.of(arrow, new Box(116, 25, 16, 28), new Box(116, 55, 16, 28)));
        Box bank = new Box(DarkRitualLayout.productX(0) - 1, DarkRitualLayout.productY(0) - 1, 36, 36);
        require(Math.abs(2 * arrow.x() + arrow.width() - (2 * activation.x() + activation.width())) <= 1,
                "Dark ritual DOWN must be centered beneath the activation slot");
        require(Math.abs(2 * arrow.x() + arrow.width() - (2 * bank.x() + bank.width())) <= 1,
                "Dark ritual DOWN must point to the whole two-column product bank");
        require(arrow.y() - activation.bottom() == bank.y() - arrow.bottom(), "Dark ritual DOWN vertical gaps differ");
    }

    private static void absorption() {
        Box button = new Box(GoetyCompactLayout.ABSORPTION_RECIPE_X, GoetyCompactLayout.ABSORPTION_RECIPE_Y, 14, 14);
        deck(GoetyCompactLayout.WIDTH, GoetyCompactLayout.ABSORPTION_HEIGHT, List.of(frame(28, 38), frame(64, 38)),
                List.of(GoetyCompactLayout.SOURCE, GoetyCompactLayout.ABSORPTION_RATE, GoetyCompactLayout.ABSORPTION_PROGRESS, button));
        require(GoetyCompactLayout.ABSORPTION_RATE.bottom() < GoetyCompactLayout.ABSORPTION_PROGRESS.y(),
                "Absorption actual progress must never cover the rate value");
    }

    private static void mending() {
        Box button = new Box(GoetyCompactLayout.MENDING_RECIPE_X, GoetyCompactLayout.MENDING_RECIPE_Y, 14, 14);
        deck(GoetyCompactLayout.WIDTH, GoetyCompactLayout.MENDING_HEIGHT,
                List.of(frame(28, 38), frame(64, 38), frame(100, 38), frame(136, 38)),
                List.of(GoetyCompactLayout.SOURCE, GoetyCompactLayout.MENDING_STEP, button));
        require(GoetyCompactLayout.SOURCE.width() == 126, "Mending source status lost its full-width readout");
    }

    private static void deck(int width, int height, List<Box> slots, List<Box> widgets) {
        int caption = MachinePanelLayout.inventoryLabelY(height);
        List<Box> all = new ArrayList<>(slots); all.addAll(widgets);
        for (Box box : all) {
            require(box.x() >= 4 && box.right() <= width - 4 && box.y() >= 18, "Work content touches a window border/header: " + box);
            require(caption - box.bottom() >= 3, "Work content touches the inventory caption: " + box);
        }
        for (int first = 0; first < all.size(); first++) for (int second = first + 1; second < all.size(); second++)
            require(!all.get(first).overlaps(all.get(second)), "Real frames/widgets overlap: " + all.get(first) + " / " + all.get(second));
        int inventoryX = MachinePanelLayout.inventoryX(width), inventoryY = MachinePanelLayout.inventoryY(height);
        require(inventoryX - 1 >= 4 && inventoryX - 1 + 9 * 18 <= width - 4, "Full inventory frame needs four-pixel horizontal borders");
        require(inventoryY - 1 - (caption + 9) >= 3, "Inventory caption touches the first slot border");
        require(inventoryY + 3 * 18 + 4 + 17 <= height - 4, "Full hotbar frame clips the bottom border");
    }

    private static void centeredBar(Box source, Box output, Box arrow) {
        require(arrow.width() == 25 && arrow.height() == 9, "Native BAR must stay 25 by 9");
        require(arrow.x() - source.right() >= 3 && output.x() - arrow.right() >= 3, "Native BAR touches upstream or downstream frame");
        require(Math.abs(2 * arrow.x() + arrow.width() - (source.right() + output.x())) <= 1,
                "Native BAR not centered in the true horizontal frame gap");
        require(Math.abs(2 * arrow.y() + arrow.height() - (source.y() + source.height() / 2 + output.y() + output.height() / 2)) <= 1,
                "Native BAR not centered on the actual work-lane axis");
    }

    private static Box frame(int x, int y) { return new Box(x - 1, y - 1, 18, 18); }
    private static Box bar(int x, int y) { return new Box(x, y, 25, 9); }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
