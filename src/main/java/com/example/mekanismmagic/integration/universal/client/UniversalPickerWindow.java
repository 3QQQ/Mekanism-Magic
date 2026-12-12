package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.common.inventory.container.SelectedWindowData.WindowType;

/** An in-frame popup anchored to its icon, leaving the inventory and side controls interactive. */
abstract class UniversalPickerWindow extends GuiWindow {
    UniversalPickerWindow(NativeMagicMachineScreen<?, ?> screen, Box anchor, int width, int height) {
        this(screen, new Box(anchor.right() - width, anchor.bottom() + 2, width, height));
    }

    UniversalPickerWindow(NativeMagicMachineScreen<?, ?> screen, Box bounds) {
        super(screen, bounds.x(), bounds.y(), bounds.width(), bounds.height(), WindowType.UNSPECIFIED);
        move(bounds.x() - getRelativeX(), bounds.y() - getRelativeY());
        interactionStrategy = InteractionStrategy.ALL;
    }

    static boolean closeOpenPicker(NativeMagicMachineScreen<?, ?> screen, Class<? extends UniversalPickerWindow> type) {
        for (var window : screen.getWindows()) {
            if (window instanceof UniversalPickerWindow) {
                window.close();
                return type.isInstance(window);
            }
        }
        return false;
    }

    @Override public void onDrag(double mouseX, double mouseY, double deltaX, double deltaY) {
        // Keep the frame inside the work area when the player drags the heading.
    }
}
