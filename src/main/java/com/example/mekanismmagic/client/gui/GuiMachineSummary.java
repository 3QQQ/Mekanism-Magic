package com.example.mekanismmagic.client.gui;

import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.tooltip.TooltipUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** A full-width status, without a misleading progress track or a second heading column. */
public final class GuiMachineSummary extends GuiElement {
    private final IntSupplier accent;
    private final Supplier<Component> value;
    private final Supplier<List<Component>> details;
    private List<Component> previousTooltip = List.of();

    private GuiMachineSummary(IGuiWrapper gui, int x, int y, int width, int height,
                              IntSupplier accent, Supplier<Component> value,
                              Supplier<List<Component>> details) {
        super(gui, x, y, width, height);
        this.accent = accent;
        this.value = value;
        this.details = details;
        active = false;
    }

    public static GuiMachineSummary fullText(IGuiWrapper gui, int x, int y, int width, int height,
                                             IntSupplier accent, Supplier<Component> value,
                                             Supplier<List<Component>> details) {
        return new GuiMachineSummary(gui, x, y, width, height, accent, value, details);
    }

    @Override public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int center = relativeY + height / 2;
        graphics.fill(relativeX + 1, center - 2, relativeX + 3, center + 2, accent.getAsInt());
    }

    @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        int available = Math.max(0, width - 9);
        String raw = value.get().getString();
        String text = raw;
        if (font().width(raw) > available) {
            String suffix = font().width("…") <= available ? "…" : "";
            text = font().plainSubstrByWidth(raw, Math.max(0, available - font().width(suffix))) + suffix;
        }
        graphics.drawString(font(), text, relativeX + 7,
                relativeY + (height - font().lineHeight) / 2, MagicGuiTheme.textPrimary(), false);
    }

    @Override public void updateTooltip(int mouseX, int mouseY) {
        List<Component> current = new ArrayList<>();
        current.add(value.get());
        for (Component detail : details.get()) {
            if (current.stream().noneMatch(existing -> existing.getString().equals(detail.getString()))) {
                current.add(detail);
            }
        }
        if (!current.equals(previousTooltip)) {
            previousTooltip = List.copyOf(current);
            setTooltip(TooltipUtils.create(previousTooltip));
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) { return false; }

    @Override public boolean isMouseOver(double x, double y) {
        return visible && x >= getX() && y >= getY() && x < getX() + width && y < getY() + height;
    }
}
