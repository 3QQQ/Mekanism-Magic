package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.container.MachinePanelLayout;

/** Client/menu geometry only. No item roles, processing rules or saved data are changed here. */
public final class GoetyCompactLayout {
    public static final int WIDTH = 176;
    public static final int CURSED_HEIGHT = 167, CURSED_ARROW_X = 85, CURSED_ARROW_Y = 39;
    public static final int ABSORPTION_HEIGHT = 176, MENDING_HEIGHT = 174;
    public static final MachinePanelLayout.Box SOURCE = new MachinePanelLayout.Box(28, 18, 126, 14);
    public static final MachinePanelLayout.Box ABSORPTION_RATE = new MachinePanelLayout.Box(28, 55, 126, 14);
    public static final MachinePanelLayout.Box ABSORPTION_PROGRESS = new MachinePanelLayout.Box(32, 74, 118, 2);
    public static final MachinePanelLayout.Box MENDING_STEP = new MachinePanelLayout.Box(78, 60, 76, 14);
    public static final int ABSORPTION_RECIPE_X = 126, ABSORPTION_RECIPE_Y = 39;
    public static final int MENDING_RECIPE_X = 60, MENDING_RECIPE_Y = 61;

    private GoetyCompactLayout() { }
}
