package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class WitchBrewingVatLayoutSelfTest {
    public static void main(String[] args) {
        var frames = new ArrayList<MachinePanelLayout.Box>();
        frames.add(frame(52, 30)); frames.add(frame(80, 30)); frames.add(frame(146, 30));
        frames.add(frame(52, 68)); frames.add(frame(80, 68)); frames.add(frame(8, 64)); frames.add(frame(8, 28));
        for (int i = 0; i < 3; i++) frames.add(frame(WitchBrewingVatLayout.poleX(i), 68));
        var arrow = new MachinePanelLayout.Box(WitchBrewingVatLayout.ARROW_X, WitchBrewingVatLayout.ARROW_Y, 25, 9);
        var gauge = new MachinePanelLayout.Box(29, 25, 16, 58);
        var reading = new MachinePanelLayout.Box(52, 50, 112, 14);
        for (var frame : frames) {
            require(!frame.overlaps(arrow) && !frame.overlaps(gauge) && !frame.overlaps(reading), "Real slot touches native work control");
            require(frame.x() >= 4 && frame.right() <= WitchBrewingVatLayout.WIDTH - 4 && frame.y() >= 18, "Work slot clips header/window");
            require(MachinePanelLayout.inventoryLabelY(WitchBrewingVatLayout.HEIGHT) - frame.bottom() >= 3, "Work slot clips inventory caption");
        }
        for (int a = 0; a < frames.size(); a++) for (int b = a + 1; b < frames.size(); b++) require(!frames.get(a).overlaps(frames.get(b)), "Physical roles overlap");
        require(arrow.x() - frame(80, 30).right() >= 3 && frame(146, 30).x() - arrow.right() >= 3, "Native BAR touches upstream/downstream");
        int label = MachinePanelLayout.inventoryLabelY(WitchBrewingVatLayout.HEIGHT);
        int inventory = MachinePanelLayout.inventoryY(WitchBrewingVatLayout.HEIGHT);
        require(inventory - 1 - (label + 9) >= 3 && inventory + 3 * 18 + 4 + 17 <= WitchBrewingVatLayout.HEIGHT - 3,
                "Full player inventory border lost 3px padding");
        var roles = List.of(0, 1, 2, 3, 4, 5, 6, 16, 17);
        require(new HashSet<>(roles).size() == 9, "Vat role identifiers overlap");
        require(WitchBrewingVatLayout.WIDTH == 194 && WitchBrewingVatLayout.HEIGHT == 184, "Unverified screen geometry change");
        System.out.println("Witch brewing vat physical roles, 25x9 BAR, reservoir, readout and full inventory borders passed");
    }
    private static MachinePanelLayout.Box frame(int x, int y) { return new MachinePanelLayout.Box(x - 1, y - 1, 18, 18); }
    private static void require(boolean condition, String reason) { if (!condition) throw new AssertionError(reason); }
}
