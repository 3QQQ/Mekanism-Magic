package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.integration.universal.UniversalFactoryContainer;
import com.example.mekanismmagic.integration.universal.UniversalFactoryLayout;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity.WorkStatus;
import com.example.mekanismmagic.integration.universal.UniversalMagicRecipeControls;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

final class UniversalFactoryWorkersWindow extends UniversalPickerWindow {
    private static final String KEY = "gui.mekanism_magic.universal.";
    private static final int COLUMNS = 3;
    private final UniversalFactoryContainer menu;
    private final Worker[] workers = new Worker[UniversalFactoryLayout.PAGE_SIZE];
    private final MekanismButton previous, next, cancel;
    private int displayedSelection;

    static void toggle(UniversalFactoryScreen screen, IntConsumer send) {
        if (!closeOpenPicker(screen, UniversalFactoryWorkersWindow.class)) {
            screen.addWindow(new UniversalFactoryWorkersWindow(screen, send));
        }
    }

    private UniversalFactoryWorkersWindow(UniversalFactoryScreen screen, IntConsumer send) {
        super(screen, UniversalPanelLayout.FACTORY.workerPicker());
        menu = screen.getMenu();
        previous = key(94, 5, 12, Component.literal("‹"), () -> send.accept(UniversalFactoryContainer.PREVIOUS_PAGE));
        next = key(109, 5, 12, Component.literal("›"), () -> send.accept(UniversalFactoryContainer.NEXT_PAGE));
        previous.setTooltip(Tooltip.create(UniversalResourceScreen.text("previous")));
        next.setTooltip(Tooltip.create(UniversalResourceScreen.text("next")));
        for (int i = 0; i < workers.length; i++) {
            workers[i] = addChild(new Worker(i, send));
        }
        cancel = key(107, 52, 14, Component.literal("×"),
                () -> {
                    int lane = menu.selectedLane();
                    if (lane == displayedSelection && menu.getTileEntity().hasPaidTask(lane)) {
                        send.accept(UniversalMagicRecipeControls.CANCEL_BUTTON - lane);
                    }
                });
        cancel.setTooltip(Tooltip.create(Component.translatable(KEY + "cancel_paid_work")));
        refresh();
    }

    private MekanismButton key(int x, int y, int width, Component text, Runnable action) {
        return addChild(new MekanismButton(gui(), relativeX + x, relativeY + y, width, 11, text,
                (button, mx, my) -> { action.run(); return true; }, null));
    }

    @Override public void renderBackgroundOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        // A container packet can change the page between ticks. Refresh before Mekanism paints our children.
        refresh();
        super.renderBackgroundOverlay(graphics, mouseX, mouseY);
    }

    private void refresh() {
        var layout = menu.layout();
        previous.visible = next.visible = layout.pageCount() > 1;
        previous.active = menu.page() > 0;
        next.active = menu.page() + 1 < layout.pageCount();
        displayedSelection = menu.selectedLane();
        cancel.visible = menu.getTileEntity().hasPaidTask(displayedSelection);
        for (Worker worker : workers) worker.refresh();
    }

    @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderForeground(graphics, mouseX, mouseY);
        drawTitleText(graphics, Component.translatable(KEY + "factory.workers"), 6);
        int lane = displayedSelection;
        int percent = (int) (menu.getTileEntity().getLaneProgress(lane) * 100);
        Component selection = Component.translatable(KEY + "factory.selected_lane", lane + 1).append(" · " + percent + "%");
        graphics.drawString(font(), selection, relativeX + 6, relativeY + 54, screenTextColor(), false);
    }

    private final class Worker extends MekanismButton {
        private final int index;
        private int displayedLane = -1;

        Worker(int index, IntConsumer send) {
            super(UniversalFactoryWorkersWindow.this.gui(),
                    UniversalFactoryWorkersWindow.this.relativeX + 6 + (index % COLUMNS) * 40,
                    UniversalFactoryWorkersWindow.this.relativeY + 19 + (index / COLUMNS) * 11,
                    36, 10, Component.empty(),
                    (button, x, y) -> ((Worker) button).select(send), null);
            this.index = index;
        }

        private int lane() { return menu.laneOnCurrentPage(index); }

        private boolean select(IntConsumer send) {
            int lane = lane();
            if (lane < 0 || lane != displayedLane) return false;
            send.accept(UniversalFactoryContainer.LANE_BUTTON + lane);
            return true;
        }

        void refresh() {
            int lane = lane();
            visible = active = lane >= 0;
            if (lane == displayedLane) return;
            displayedLane = lane;
            if (visible) setMessage(Component.literal(Integer.toString(lane + 1)));
            else setTooltip((Tooltip) null);
        }

        @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            int lane = lane();
            if (lane < 0) return;
            super.renderForeground(graphics, mouseX, mouseY);
            var tile = menu.getTileEntity();
            int color = tile.getLaneStatus(lane) == WorkStatus.OUTPUT_BLOCKED ? 0xFFFFEB65 : 0xFF4FBD8C;
            int progress = (int) ((width - 4) * tile.getLaneProgress(lane));
            if (progress > 0) graphics.fill(relativeX + 2, relativeY + height - 2,
                    relativeX + 2 + progress, relativeY + height - 1, color);
            if (menu.selectedLane() == lane) graphics.renderOutline(relativeX, relativeY, width, height, 0xFFDDDCE6);
        }

        @Override public void updateTooltip(int mouseX, int mouseY) {
            int lane = lane();
            if (lane < 0) {
                setTooltip((Tooltip) null);
                return;
            }
            int percent = (int) (menu.getTileEntity().getLaneProgress(lane) * 100);
            setTooltip(Tooltip.create(Component.translatable(KEY + "factory.selected_lane", lane + 1)
                    .append(" · " + percent + "%")));
        }
    }
}
