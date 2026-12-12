package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.tooltip.TooltipUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.IntSupplier;

/**
 * Passive reserve gauge; exact amounts are available on hover.
 */
final class GuiMagicReserve extends GuiElement {
    private final IntSupplier stored;
    private final IntSupplier capacity;
    private int lastStored = -1;
    private int lastCapacity = -1;

    GuiMagicReserve(IGuiWrapper gui, int y, IntSupplier stored, IntSupplier capacity) {
        super(gui, 12, y, 142, 8);
        this.stored = stored;
        this.capacity = capacity;
        active = false;
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        int amount = stored.getAsInt();
        int limit = Math.max(1, capacity.getAsInt());
        int fill = Math.clamp((long) width * amount / limit, amount > 0 ? 1 : 0, width);
        graphics.fill(relativeX, relativeY + 3, relativeX + width, relativeY + 6, MagicGuiTheme.readoutTrack());
        graphics.fill(relativeX, relativeY + 3, relativeX + fill, relativeY + 6, MagicGuiTheme.accentRitual());
    }

    @Override
    public void updateTooltip(int x, int y) {
        int amount = stored.getAsInt(), limit = capacity.getAsInt();
        if (amount != lastStored || limit != lastCapacity) {
            setTooltip(TooltipUtils.create(Component.translatable("gui.mekanism_magic.universal.magic_detail", amount, limit)));
            lastStored = amount;
            lastCapacity = limit;
        }
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return visible && x >= getX() && y >= getY() && x < getX() + width && y < getY() + height;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return false;
    }
}
