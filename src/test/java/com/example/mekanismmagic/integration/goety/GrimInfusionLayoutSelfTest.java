package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Pure four-lane geometry; real widgets and recipe click routing are verified in client smoke. */
public final class GrimInfusionLayoutSelfTest {
    public static void main(String[] args) {
        List<MachinePanelLayout.Box> frames = new ArrayList<>(), arrows = new ArrayList<>();
        var logical = new HashSet<Integer>();
        for (int lane = 0; lane < GrimInfusionLayout.LANES; lane++) {
            require(logical.add(lane) && logical.add(GrimInfusionLayout.outputLogicalIndex(lane)), "Logical slot collision");
            var input = frame(GrimInfusionLayout.inputX(lane), GrimInfusionLayout.slotY(lane));
            var output = frame(GrimInfusionLayout.outputX(lane), GrimInfusionLayout.slotY(lane));
            var arrow = new MachinePanelLayout.Box(GrimInfusionLayout.arrowX(lane), GrimInfusionLayout.arrowY(lane), 25, 9);
            require(arrow.x() - input.right() >= 3 && output.x() - arrow.right() >= 3,
                    "Native BAR must retain 3px separation from both slot frames");
            frames.add(input); frames.add(output); arrows.add(arrow);
        }
        frames.add(frame(GrimInfusionLayout.ENERGY_X, GrimInfusionLayout.ENERGY_Y));
        int caption = MachinePanelLayout.inventoryLabelY(GrimInfusionLayout.HEIGHT);
        int inventory = MachinePanelLayout.inventoryY(GrimInfusionLayout.HEIGHT);
        for (var box : frames) {
            require(box.x() >= 4 && box.right() <= GrimInfusionLayout.WIDTH - 4 && box.y() >= 18,
                    "Work cell touches window border/header");
            require(caption - box.bottom() >= 3, "Work cell touches inventory caption");
            for (var arrow : arrows) require(!box.overlaps(arrow), "Native BAR overlaps a real slot frame");
        }
        for (int first = 0; first < frames.size(); first++) for (int second = first + 1; second < frames.size(); second++)
            require(!frames.get(first).overlaps(frames.get(second)), "Physical work slots overlap");
        int powerBarX = GrimInfusionLayout.WIDTH - 12;
        require(powerBarX - frame(GrimInfusionLayout.outputX(3), GrimInfusionLayout.slotY(3)).right() >= 4,
                "Last work slot touches the power bar");
        require(inventory - 1 - (caption + 9) >= 3, "Player inventory full border touches its caption");
        require(MachinePanelLayout.inventoryX(GrimInfusionLayout.WIDTH) - 1 >= 3, "Player inventory left border clipped");
        require(inventory + 3 * 18 + 4 + 17 <= GrimInfusionLayout.HEIGHT - 3, "Hotbar full border clipped");
        for (int first = 0; first < 4; first++) {
            var order = new HashSet<Integer>();
            for (int offset = 0; offset < 4; offset++) order.add(GrimInfusionLayout.laneAt(first, offset));
            require(order.size() == 4, "Energy fairness cursor skipped/duplicated a lane");
        }
        for (int invalid : new int[]{-1, 4, Integer.MAX_VALUE}) {
            try { GrimInfusionLayout.inputX(invalid); throw new AssertionError("Invalid lane accepted"); }
            catch (IndexOutOfBoundsException expected) { }
        }
        System.out.println("Grim infusion four-lane geometry, logical outputs, native BAR and 3px borders passed");
    }
    private static MachinePanelLayout.Box frame(int x, int y) { return new MachinePanelLayout.Box(x - 1, y - 1, 18, 18); }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
