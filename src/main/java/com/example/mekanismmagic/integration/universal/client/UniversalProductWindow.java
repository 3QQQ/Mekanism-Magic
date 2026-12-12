package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.universal.UniversalRecipeSelection;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.common.inventory.container.SelectedWindowData.WindowType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import com.example.mekanismmagic.integration.universal.UniversalMagicRecipeControls;

/**
 * Direct selection from the server's actual matches; stale buttons retain their original recipe identity.
 */
final class UniversalProductWindow extends GuiWindow {
    private static final int WIDTH = 148;
    private static final int HEIGHT = 125;
    private static final int ROWS = 3;
    private final IntFunction<UniversalRecipeSelection> selections;
    private final IntConsumer send;
    private final int lanes;
    private final boolean locking;
    private final MekanismButton[] products = new MekanismButton[ROWS], locks = new MekanismButton[ROWS];
    private final MekanismButton previous, next, unlock, laneLeft, laneRight;
    private final MekanismButton cancel;
    private final IntPredicate cancellable;
    private int lane;
    private int page;
    private List<UniversalRecipeSelection.Option> shown = List.of();
    private final UniversalRecipeSelection.Option[] captions = new UniversalRecipeSelection.Option[ROWS];

    static void open(NativeMagicMachineScreen<?, ?> screen, IntFunction<UniversalRecipeSelection> selections,
                     int lanes, int initial, boolean locking, IntConsumer send) {
        open(screen, selections, lanes, initial, locking, send, ignored -> false);
    }

    static void open(NativeMagicMachineScreen<?, ?> screen, IntFunction<UniversalRecipeSelection> selections,
                     int lanes, int initial, boolean locking, IntConsumer send, IntPredicate cancellable) {
        for (var window : screen.getWindows()) {
            if (window instanceof UniversalProductWindow) {
                window.close();
                return;
            }
        }
        screen.addWindow(new UniversalProductWindow(screen, selections, lanes, initial, locking, send, cancellable));
    }

    private UniversalProductWindow(NativeMagicMachineScreen<?, ?> screen, IntFunction<UniversalRecipeSelection> selections,
                                   int lanes, int initial, boolean locking, IntConsumer send, IntPredicate cancellable) {
        super(screen, GuiMachineSettingsWindow.clampedRelativePosition(screen.getXSize() + 32, screen.getGuiLeft(),
                        WIDTH, Minecraft.getInstance().getWindow().getGuiScaledWidth()),
                GuiMachineSettingsWindow.clampedRelativePosition(16, screen.getGuiTop(), HEIGHT,
                        Minecraft.getInstance().getWindow().getGuiScaledHeight()), WIDTH, HEIGHT, WindowType.UNSPECIFIED);
        this.selections = selections;
        this.lanes = lanes;
        this.lane = initial;
        this.locking = locking;
        this.send = send;
        this.cancellable = cancellable;
        interactionStrategy = InteractionStrategy.ALL;
        laneLeft = button(7, 20, 18, Component.literal("‹"), () -> moveLane(-1));
        laneRight = button(WIDTH - 25, 20, 18, Component.literal("›"), () -> moveLane(1));
        for (int i = 0; i < ROWS; i++) {
            final int row = i;
            products[i] = button(26, 40 + i * 20, locking ? 80 : 115, Component.empty(), () -> pick(row, false));
            locks[i] = button(109, 40 + i * 20, 32, label("lock"), () -> pick(row, true));
        }
        previous = button(7, 104, 18, Component.literal("‹"), () -> page--);
        next = button(WIDTH - 25, 104, 18, Component.literal("›"), () -> page++);
        unlock = button(39, 104, 70, label("unlock"), () -> {
            send.accept(UniversalRecipeSelection.button(lane, 0, true));
            close();
        });
        cancel = button(29, 123, 90, label("cancel_paid_work"), () -> {
            send.accept(UniversalMagicRecipeControls.CANCEL_BUTTON - lane);
            close();
        });
        refresh();
    }

    private static Component label(String key) {
        return Component.translatable("gui.mekanism_magic.universal." + key);
    }

    private MekanismButton button(int x, int y, int w, Component caption, Runnable action) {
        return addChild(new MekanismButton(gui(), relativeX + x, relativeY + y, w, 14, caption,
                (element, mx, my) -> {
                    action.run();
                    refresh();
                    return true;
                }, null));
    }

    private void moveLane(int delta) {
        lane = Math.clamp(lane + delta, 0, lanes - 1);
        page = 0;
    }

    private void pick(int row, boolean lock) {
        int index = page * ROWS + row;
        if (index < shown.size()) send.accept(UniversalRecipeSelection.button(lane, shown.get(index).token(), lock));
        close();
    }

    private void refresh() {
        var selection = selections.apply(lane);
        shown = selection.options();
        page = Math.clamp(page, 0, Math.max(0, (shown.size() - 1) / ROWS));
        laneLeft.visible = laneRight.visible = lanes > 1;
        cancel.visible = cancellable.test(lane);
        setHeight(cancel.visible ? HEIGHT + 18 : HEIGHT);
        laneLeft.active = lane > 0;
        laneRight.active = lane + 1 < lanes;
        unlock.visible = locking && selection.locked();
        previous.visible = next.visible = shown.size() > ROWS;
        previous.active = page > 0;
        next.active = (page + 1) * ROWS < shown.size();
        for (int row = 0; row < ROWS; row++) {
            int index = page * ROWS + row;
            var product = products[row];
            product.visible = index < shown.size();
            locks[row].visible = product.visible && locking;
            if (!product.visible) continue;
            var option = shown.get(index);
            if (captions[row] != option) {
                var output = option.output();
                Component title = output.isEmpty() ? (option.recipe().getNamespace().equals("occultism")
                        ? label("spirit_trade") : label("machine_upgrade")) : output.getHoverName();
                if (output.getCount() > 1) title = title.copy().append(" ×" + output.getCount());
                product.setMessage(title);
                product.setTooltip(Tooltip.create(title));
                captions[row] = option;
            }
            product.active = !selection.locked();
        }
    }

    @Override
    public void tick() {
        super.tick();
        refresh();
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mx, int my) {
        super.renderForeground(graphics, mx, my);
        drawTitleText(graphics, label("select_product"), 6);
        for (int row = 0; row < ROWS && page * ROWS + row < shown.size(); row++) {
            graphics.renderItem(shown.get(page * ROWS + row).output(), relativeX + 7, relativeY + 39 + row * 20);
        }
        if (lanes > 1) MagicGuiTheme.drawCenteredText(graphics, font(),
                Component.translatable("gui.mekanism_magic.universal.factory.selected_lane", lane + 1),
                relativeX + WIDTH / 2, relativeY + 23, screenTextColor());
        if (shown.isEmpty() && !cancel.visible) MagicGuiTheme.drawCenteredText(graphics, font(), label("waiting_inputs"),
                relativeX + WIDTH / 2, relativeY + 58, screenTextColor());
    }
}
