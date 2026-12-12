package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.astralsorcery.AstralWorkAreaLayout;
import com.example.mekanismmagic.integration.astralsorcery.StarlightImmersionLayout;

import java.util.ArrayList;
import java.util.List;

/** Pure geometry over the same coordinates used by the real inventories and native widgets. */
public final class AstralWorkAreaLayoutSelfTest {
    private AstralWorkAreaLayoutSelfTest() { }
    public static void main(String[] args) {
        advanced(9, 4, true, false, false, false, AstralWorkAreaLayout.COMPLEX_HEIGHT, AstralWorkAreaLayout.COMPLEX_FOOTER_Y);
        advanced(9, 4, false, false, false, false, AstralWorkAreaLayout.COMPLEX_HEIGHT, AstralWorkAreaLayout.COMPLEX_FOOTER_Y);
        advanced(5, 2, true, false, true, false, AstralWorkAreaLayout.COMPLEX_HEIGHT, AstralWorkAreaLayout.COMPLEX_FOOTER_Y);
        advanced(5, 1, true, false, false, false, AstralWorkAreaLayout.COMPLEX_HEIGHT, AstralWorkAreaLayout.COMPLEX_FOOTER_Y);
        advanced(1, 1, true, false, false, false, AstralWorkAreaLayout.COMPLEX_HEIGHT, AstralWorkAreaLayout.COMPLEX_FOOTER_Y);
        advanced(1, 0, true, true, false, false, AstralWorkAreaLayout.LUMEN_HEIGHT, AstralWorkAreaLayout.LUMEN_FOOTER_Y);
        advanced(0, 4, false, false, false, true, AstralWorkAreaLayout.MULTI_OUTPUT_HEIGHT, AstralWorkAreaLayout.MULTI_OUTPUT_FOOTER_Y);
        advanced(1, 4, false, false, false, false, AstralWorkAreaLayout.MULTI_OUTPUT_HEIGHT, AstralWorkAreaLayout.MULTI_OUTPUT_FOOTER_Y);
        advanced(1, 1, false, false, false, false, AstralWorkAreaLayout.SIMPLE_HEIGHT, AstralWorkAreaLayout.SIMPLE_FOOTER_Y);
        advanced(0, 1, false, false, false, false, AstralWorkAreaLayout.SIMPLE_HEIGHT, AstralWorkAreaLayout.SIMPLE_FOOTER_Y);
        condenser(); infusion(); dualFluid(); immersion();
        require(AstralWorkAreaLayout.COMPLEX_HEIGHT == 194 && AstralWorkAreaLayout.LUMEN_HEIGHT == 184
                && AstralWorkAreaLayout.MULTI_OUTPUT_HEIGHT == 180 && AstralWorkAreaLayout.SIMPLE_HEIGHT == 170,
                "Advanced work surfaces exceeded their compact verified height classes");
        System.out.println("AstralWorkAreaLayoutSelfTest: all 18 machine layouts retain full slot frames, 25x9 native arrows, real reservoirs and caption clearance");
    }
    private static void advanced(int inputs, int outputs, boolean fluid, boolean lumen, boolean celestial,
                                 boolean tree, int height, int footer) {
        List<MachinePanelLayout.Box> slots = new ArrayList<>(), widgets = new ArrayList<>();
        slots.add(frame(8, lumen ? AstralWorkAreaLayout.LUMEN_ENERGY_Y : AstralWorkAreaLayout.COMPLEX_ENERGY_Y));
        for (int i = 0; i < inputs; i++) slots.add(frame(AstralWorkAreaLayout.mainX(i), AstralWorkAreaLayout.mainY(i)));
        if (inputs == 0) slots.add(frame(38, 28));
        if (tree) slots.add(frame(56, 28));
        if (celestial) slots.add(frame(AstralWorkAreaLayout.mainX(5), AstralWorkAreaLayout.mainY(5)));
        for (int i = 0; i < outputs; i++) slots.add(frame(AstralWorkAreaLayout.outputX(i), AstralWorkAreaLayout.outputY(i)));
        if (fluid) {
            slots.add(frame(8, AstralWorkAreaLayout.vesselY(lumen, 0)));
            slots.add(frame(8, AstralWorkAreaLayout.vesselY(lumen, 1)));
            widgets.add(new MachinePanelLayout.Box(lumen ? AstralWorkAreaLayout.LUMEN_GAUGE_X : AstralWorkAreaLayout.COMPLEX_GAUGE_X,
                    lumen ? AstralWorkAreaLayout.LUMEN_GAUGE_Y : AstralWorkAreaLayout.COMPLEX_GAUGE_Y, 16,
                    lumen ? AstralWorkAreaLayout.LUMEN_GAUGE_HEIGHT : AstralWorkAreaLayout.COMPLEX_GAUGE_HEIGHT));
            require(AstralWorkAreaLayout.vesselY(lumen, 0) - 1 - slots.getFirst().bottom() >= 4,
                    "Fluid vessel crowded the energy slot's full native border");
        }
        widgets.add(new MachinePanelLayout.Box(lumen ? 38 : 28, footer, lumen ? 84 : 142, 12));
        if (!lumen) {
            int x = tree ? AstralWorkAreaLayout.TREE_ARROW_X : inputs <= 1 ? AstralWorkAreaLayout.SINGLE_ARROW_X : AstralWorkAreaLayout.BANK_ARROW_X;
            var arrow = new MachinePanelLayout.Box(x, AstralWorkAreaLayout.ARROW_Y, 25, 9); widgets.add(arrow);
            var source = frame(tree ? 56 : inputs > 1 ? 74 : 38, 28);
            var target = frame(AstralWorkAreaLayout.outputX(0), AstralWorkAreaLayout.outputY(0));
            axis(arrow, source, target);
            require(Math.abs((arrow.x() - source.right()) - (target.x() - arrow.right())) <= 1,
                    "Advanced native arrow is not centered between complete source/result banks");
        }
        layout(AstralWorkAreaLayout.WIDTH, height, slots, widgets);
    }
    private static void condenser() {
        layout(176, 176, List.of(frame(8, 38), frame(44, 38), frame(80, 38), frame(116, 38), frame(116, 59)),
                List.of(new MachinePanelLayout.Box(138, 21, 16, 58), new MachinePanelLayout.Box(30, 63, 75, 16), recipe()));
    }
    private static void infusion() {
        var source = frame(AstralWorkAreaLayout.INFUSION_WORKING_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y);
        var target = frame(AstralWorkAreaLayout.INFUSION_OUTPUT_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y);
        var arrow = new MachinePanelLayout.Box(AstralWorkAreaLayout.INFUSION_ARROW_X, AstralWorkAreaLayout.INFUSION_ARROW_Y, 25, 9);
        axis(arrow, source, target);
        layout(176, 176, List.of(frame(8, 38), frame(AstralWorkAreaLayout.INFUSION_INPUT_X, AstralWorkAreaLayout.INFUSION_MATERIAL_Y), source, target,
                        frame(AstralWorkAreaLayout.INFUSION_INPUT_X, AstralWorkAreaLayout.INFUSION_VESSEL_Y),
                        frame(AstralWorkAreaLayout.INFUSION_REMAINDER_X, AstralWorkAreaLayout.INFUSION_VESSEL_Y)),
                List.of(new MachinePanelLayout.Box(AstralWorkAreaLayout.INFUSION_GAUGE_X, 21, 16, 58), arrow, recipe()));
    }
    private static void dualFluid() {
        var slots = List.of(frame(8, 38), frame(AstralWorkAreaLayout.DUAL_VESSEL_A_X, AstralWorkAreaLayout.DUAL_VESSEL_Y),
                frame(AstralWorkAreaLayout.DUAL_VESSEL_B_X, AstralWorkAreaLayout.DUAL_VESSEL_Y),
                frame(AstralWorkAreaLayout.DUAL_VESSEL_A_X, AstralWorkAreaLayout.DUAL_REMAINDER_Y),
                frame(AstralWorkAreaLayout.DUAL_VESSEL_B_X, AstralWorkAreaLayout.DUAL_REMAINDER_Y),
                frame(AstralWorkAreaLayout.DUAL_OUTPUT_X, AstralWorkAreaLayout.DUAL_OUTPUT_Y));
        var arrow = new MachinePanelLayout.Box(AstralWorkAreaLayout.DUAL_ARROW_X, AstralWorkAreaLayout.DUAL_ARROW_Y, 25, 9);
        require(arrow.x() - slots.get(2).right() >= 3 && slots.getLast().x() - arrow.right() >= 3,
                "Reaction axis overlaps the second fluid-container column or result");
        require(arrow.y() + 4 == AstralWorkAreaLayout.DUAL_OUTPUT_Y + 8, "Reaction arrow missed the result center line");
        layout(176, AstralWorkAreaLayout.DUAL_HEIGHT, slots, List.of(
                new MachinePanelLayout.Box(AstralWorkAreaLayout.DUAL_GAUGE_A_X, AstralWorkAreaLayout.DUAL_GAUGE_Y, 16, AstralWorkAreaLayout.DUAL_GAUGE_HEIGHT),
                new MachinePanelLayout.Box(AstralWorkAreaLayout.DUAL_GAUGE_B_X, AstralWorkAreaLayout.DUAL_GAUGE_Y, 16, AstralWorkAreaLayout.DUAL_GAUGE_HEIGHT),
                arrow, new MachinePanelLayout.Box(AstralWorkAreaLayout.DUAL_RECIPE_X, AstralWorkAreaLayout.DUAL_RECIPE_Y, 14, 14)));
    }
    private static void immersion() {
        List<MachinePanelLayout.Box> slots = new ArrayList<>(List.of(frame(8, 28), frame(8, 56), frame(8, 77)));
        for (int i = 0; i < 5; i++) slots.add(frame(StarlightImmersionLayout.inputX(i), StarlightImmersionLayout.inputY(i)));
        for (int i = 0; i < 4; i++) slots.add(frame(StarlightImmersionLayout.outputX(i), StarlightImmersionLayout.outputY(i)));
        var arrow = new MachinePanelLayout.Box(StarlightImmersionLayout.ARROW_X, StarlightImmersionLayout.ARROW_Y, 25, 9);
        axis(arrow, slots.get(3), slots.get(8));
        require(Math.abs(arrow.x() - slots.get(3).right() - (slots.get(8).x() - arrow.right())) <= 1,
                "Immersion native arrow is not centered between full primary/result frames");
        layout(176, StarlightImmersionLayout.HEIGHT, slots,
                List.of(arrow, new MachinePanelLayout.Box(86, 54, 16, 42), new MachinePanelLayout.Box(106, 80, 46, 12)));
    }
    private static MachinePanelLayout.Box recipe() {
        require(AstralWorkAreaLayout.RECIPE_BUTTON_SIZE == 14, "Recipe shortcut became an oversized text control");
        return new MachinePanelLayout.Box(AstralWorkAreaLayout.RECIPE_BUTTON_X, AstralWorkAreaLayout.RECIPE_BUTTON_Y, 14, 14);
    }
    private static void axis(MachinePanelLayout.Box arrow, MachinePanelLayout.Box source, MachinePanelLayout.Box target) {
        require(arrow.x() - source.right() >= 3 && target.x() - arrow.right() >= 3, "Native BAR touches source/result frames");
        require(Math.abs(2 * arrow.x() + arrow.width() - source.right() - target.x()) <= 1,
                "Native BAR is not centered between complete source/result frames");
        require(arrow.y() + 4 == source.y() + 9 && arrow.y() + 4 == target.y() + 9,
                "Native BAR is not on the actual processing row");
    }
    private static void layout(int width, int height, List<MachinePanelLayout.Box> slots, List<MachinePanelLayout.Box> widgets) {
        var all = new ArrayList<>(slots); all.addAll(widgets); all.add(new MachinePanelLayout.Box(width - 12, 16, 6, 52));
        int caption = MachinePanelLayout.inventoryLabelY(height);
        for (var box : all) {
            require(box.x() >= 4 && box.right() <= width - 4 && box.y() >= 18 || box.y() == 16 && box.x() == width - 12,
                    "Complete native work frame clips the case/header");
            require(caption - box.bottom() >= 3, "Work frame/widget crowded the inventory caption");
        }
        for (int a = 0; a < all.size(); a++) for (int b = a + 1; b < all.size(); b++)
            require(!all.get(a).overlaps(all.get(b)), "Astral physical slot, reservoir or processing widget overlaps");
        int inventoryX = MachinePanelLayout.inventoryX(width), inventoryY = MachinePanelLayout.inventoryY(height);
        require(inventoryX - 1 >= 4 && inventoryX + 8 * 18 + 17 <= width - 4, "Player inventory lost full side borders");
        require(inventoryY - 1 - (caption + 9) >= 3 && inventoryY + 3 * 18 + 4 + 17 <= height - 4,
                "Caption or hotbar lost full-frame clearance");
    }
    private static MachinePanelLayout.Box frame(int x, int y) { return new MachinePanelLayout.Box(x - 1, y - 1, 18, 18); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
