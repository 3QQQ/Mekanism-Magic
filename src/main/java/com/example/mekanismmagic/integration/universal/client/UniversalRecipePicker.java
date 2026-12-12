package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import com.example.mekanismmagic.integration.universal.UniversalRecipeSelection;
import com.example.mekanismmagic.integration.universal.UniversalRecipeSelection.Option;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.IntConsumer;

final class UniversalRecipePicker extends UniversalPickerWindow {
    private static final String KEY = "gui.mekanism_magic.universal.";
    private static final int WIDTH = 113;
    private static final int HEIGHT = 42;
    private static final int PAGE_SIZE = 4;
    private final UniversalRecipeSelection selection;
    private final IntConsumer send;
    private final Candidate[] buttons = new Candidate[PAGE_SIZE];
    private final MekanismButton lock, previous, next;
    private List<Option> options;
    private int page;
    private boolean pickingLock;
    private boolean locked;

    static void toggle(NativeMagicMachineScreen<?, ?> screen, Box anchor, UniversalRecipeSelection selection,
                       IntConsumer send) {
        if (!closeOpenPicker(screen, UniversalRecipePicker.class)) screen.addWindow(new UniversalRecipePicker(screen, anchor, selection, send));
    }

    private UniversalRecipePicker(NativeMagicMachineScreen<?, ?> screen, Box anchor,
                                  UniversalRecipeSelection selection, IntConsumer send) {
        super(screen, anchor, WIDTH, HEIGHT);
        this.selection = selection;
        this.send = send;
        lock = addChild(new MekanismButton(gui(), relativeX + 95, relativeY + 5, 12, 12, Component.empty(),
                (button, x, y) -> { changeLock(); return true; }, null) {
            @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
                super.renderForeground(graphics, mouseX, mouseY);
                UniversalPanelControls.lock(graphics, relativeX + 2, relativeY + 1,
                        selection.locked() || pickingLock ? 0xFFFFDC85 : 0xFFF0F0F0);
            }
        });
        for (int index = 0; index < PAGE_SIZE; index++) buttons[index] = addChild(new Candidate(index));
        previous = pageButton(4, "‹", -1);
        next = pageButton(99, "›", 1);
        refresh();
    }

    private MekanismButton pageButton(int x, String label, int direction) {
        return addChild(new MekanismButton(gui(), relativeX + x, relativeY + 21, 10, 15, Component.literal(label),
                (button, mx, my) -> { page += direction; refresh(); return true; }, null));
    }

    private void changeLock() {
        if (selection.locked()) {
            send.accept(UniversalRecipeSelection.button(0, 0, true));
            close();
        } else {
            pickingLock = !pickingLock;
            refresh();
        }
    }

    private void refresh() {
        options = selection.options();
        locked = selection.locked();
        if (locked) pickingLock = false;
        page = Math.clamp(page, 0, Math.max(0, (options.size() - 1) / PAGE_SIZE));
        previous.visible = next.visible = options.size() > PAGE_SIZE;
        previous.active = page > 0;
        next.active = (page + 1) * PAGE_SIZE < options.size();
        lock.active = selection.locked() || !options.isEmpty();
        lock.setTooltip(Tooltip.create(text(selection.locked() ? "unlock" : "lock_pick")));
        for (int index = 0; index < PAGE_SIZE; index++) {
            int position = page * PAGE_SIZE + index;
            buttons[index].setOption(position < options.size() ? options.get(position) : null);
        }
    }

    @Override public void tick() {
        super.tick();
        if (options != selection.options() || locked != selection.locked()) refresh();
    }

    @Override public void renderForeground(GuiGraphics graphics, int mx, int my) {
        super.renderForeground(graphics, mx, my);
        drawTitleText(graphics, text(pickingLock ? "lock" : "candidate_recipes"), 6);
        if (options.isEmpty()) {
            var preview = selection.lockedPreview();
            if (preview.isEmpty()) drawTitleText(graphics, text("waiting_inputs"), 24);
            else graphics.renderItem(preview, relativeX + WIDTH / 2 - 8, relativeY + 21);
        }
    }

    @Override protected int getTitlePadEnd() { return 18; }

    private static Component text(String label) { return Component.translatable(KEY + label); }

    private final class Candidate extends MekanismButton {
        private Option option;

        Candidate(int index) {
            super(UniversalRecipePicker.this.gui(), UniversalRecipePicker.this.relativeX + 15 + index * 21,
                    UniversalRecipePicker.this.relativeY + 20, 19, 18, Component.empty(),
                    (button, mx, my) -> ((Candidate) button).choose(Screen.hasShiftDown()),
                    (button, mx, my) -> ((Candidate) button).choose(true));
        }

        void setOption(Option option) {
            this.option = option;
            visible = option != null;
            active = visible;
            if (option != null) {
                var output = option.output();
                Component title = output.isEmpty() ? text(option.recipe().getNamespace().equals("occultism")
                        ? "spirit_trade" : "machine_upgrade") : output.getHoverName();
                setTooltip(Tooltip.create(output.getCount() > 1 ? title.copy().append(" ×" + output.getCount()) : title));
            }
        }

        private boolean choose(boolean lockedClick) {
            if (option == null) return false;
            boolean lockRecipe = pickingLock || lockedClick;
            if (selection.locked() && !lockRecipe) return true;
            send.accept(UniversalRecipeSelection.button(0, option.token(), lockRecipe));
            UniversalRecipePicker.this.close();
            return true;
        }

        @Override public void renderForeground(GuiGraphics graphics, int mx, int my) {
            super.renderForeground(graphics, mx, my);
            if (option == null) return;
            var item = option.output();
            graphics.renderItem(item.isEmpty() ? Items.BOOK.getDefaultInstance() : item, relativeX + 1, relativeY + 1);
            if (!item.isEmpty()) graphics.renderItemDecorations(font(), item, relativeX + 1, relativeY + 1);
        }
    }
}
