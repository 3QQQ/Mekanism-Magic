package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import com.example.mekanismmagic.integration.universal.UniversalMagicRecipeControls;
import com.example.mekanismmagic.integration.universal.UniversalMediaSlot;
import com.example.mekanismmagic.integration.universal.UniversalRecipeSelection;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.common.MekanismLang;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.function.LongSupplier;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Native inner screen, compact gauges and controls inside the work area. */
final class UniversalPanelControls {
    private static final String KEY = "gui.mekanism_magic.universal.";
    private UniversalPanelControls() {}

    private static final ResourceLocation RECIPE_ICON =
            ResourceLocation.fromNamespaceAndPath("mekanism", "gui/button/crafting.png");

    static Component recipeHint(UniversalRecipeSelection selection, String rejection) {
        if (!rejection.isEmpty()) return Component.translatable(KEY + "rejected_order", rejection);
        return Component.translatable(KEY + (selection.locked() ? "locked_candidates" : "candidate_recipes"));
    }

    static MekanismButton recipeIcon(IGuiWrapper gui, Box box, Supplier<Component> tooltip, Runnable action) {
        return recipeIcon(gui, box, tooltip, () -> false, action);
    }

    static MekanismButton recipeIcon(IGuiWrapper gui, Box box, Supplier<Component> tooltip,
                                     BooleanSupplier locked, Runnable action) {
        return icon(gui, box, () -> RECIPE_ICON, tooltip, locked, action);
    }

    static MekanismButton icon(IGuiWrapper gui, Box box, Supplier<ResourceLocation> texture,
                               Supplier<Component> tooltip, Runnable action) {
        return icon(gui, box, texture, tooltip, () -> false, action);
    }

    private static MekanismButton icon(IGuiWrapper gui, Box box, Supplier<ResourceLocation> texture,
                                       Supplier<Component> tooltip, BooleanSupplier marked, Runnable action) {
        return new MekanismButton(gui, box.x(), box.y(), box.width(), box.height(), Component.empty(),
                (button, x, y) -> { action.run(); return true; }, null) {
            @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
                super.renderForeground(graphics, mouseX, mouseY);
                int size = Math.min(width, height) - 4;
                graphics.blit(texture.get(), relativeX + (width - size) / 2, relativeY + (height - size) / 2,
                        size, size, 0, 0, 18, 18, 18, 18);
                if (marked.getAsBoolean()) graphics.fill(relativeX + width - 4, relativeY + height - 4,
                        relativeX + width - 2, relativeY + height - 2, 0xFFFFD676);
            }

            @Override public void updateTooltip(int mouseX, int mouseY) {
                setTooltip(Tooltip.create(tooltip.get()));
            }
        };
    }

    static final class EnergyGauge extends GuiEnergyTab {
        private final MachineEnergyContainer<?> energy;

        EnergyGauge(IGuiWrapper gui, Box box, MachineEnergyContainer<?> energy, LongSupplier lastUsed) {
            super(gui, () -> List.of(MekanismLang.USING.translate(EnergyDisplay.of(lastUsed.getAsLong())),
                    EnergyDisplay.of(energy.getEnergy(), energy.getMaxEnergy()).getTextComponent()));
            this.energy = energy;
            move(box.x() - getRelativeX(), box.y() - getRelativeY());
            width = box.width();
            height = box.height();
        }

        @Override public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // The reserve is a passive work-deck instrument; its original FE tab still supplies the hover details.
        }

        @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            WorkshopGuiSkin.reserve(graphics, font(), relativeX, relativeY, width, height,
                    energy.getEnergy() / (double) Math.max(1, energy.getMaxEnergy()),
                    EnergyDisplay.of(energy.getEnergy()).getTextComponent(), true);
        }
    }

    static final class BalanceMeter extends GuiElement {
        private final Component name;
        private final Supplier<Component> value;
        private final DoubleSupplier fraction;
        private final IntSupplier accent;
        private final Supplier<List<Component>> details;

        BalanceMeter(IGuiWrapper gui, Box box, Component name, Supplier<Component> value, DoubleSupplier fraction,
                     IntSupplier accent, Supplier<List<Component>> details) {
            super(gui, box.x(), box.y(), box.width(), box.height());
            this.name = name;
            this.value = value;
            this.fraction = fraction;
            this.accent = accent;
            this.details = details;
        }

        @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            var font = font();
            var amount = value.get();
            int textY = relativeY + (height - font.lineHeight + 1) / 2;
            int valueX = relativeX + width - font.width(amount);
            int textColor = MagicGuiTheme.textPrimary();
            graphics.drawString(font, name, relativeX, textY, textColor, false);
            graphics.drawString(font, amount, valueX, textY, textColor, false);
            int start = relativeX + font.width(name) + 5;
            int end = valueX - 5;
            if (end <= start) return;
            int center = relativeY + height / 2;
            graphics.fill(start, center - 1, end, center + 1, (textColor & 0x00FFFFFF) | 0x55000000);
            double ratio = Math.clamp(fraction.getAsDouble(), 0D, 1D);
            if (ratio > 0D) {
                int filled = Math.max(1, (int) Math.round((end - start) * ratio));
                graphics.fill(start, center - 1, start + filled, center + 1, accent.getAsInt());
            }
        }

        @Override public void updateTooltip(int x, int y) {
            setTooltip(TooltipUtils.create(details.get()));
        }
    }

    static MekanismButton cancel(IGuiWrapper gui, Box pos, int lane, IntConsumer send, BooleanSupplier paid) {
        return new MekanismButton(gui, pos.x(), pos.y(), pos.width(), pos.height(), Component.literal("×"),
                (button, x, y) -> {
                    if (!paid.getAsBoolean()) return false;
                    send.accept(UniversalMagicRecipeControls.CANCEL_BUTTON - lane);
                    return true;
                }, null) {
            @Override public void tick() {
                super.tick();
                visible = paid.getAsBoolean();
            }
        };
    }

    static class Gauge extends GuiElement {
        private final IntSupplier amount;
        private final int capacity, color, border;
        private final Supplier<Component> caption;

        Gauge(IGuiWrapper gui, Box bounds, IntSupplier amount, int capacity, int color, int border, Supplier<Component> caption) {
            super(gui, bounds.x(), bounds.y(), bounds.width(), bounds.height());
            this.amount = amount;
            this.capacity = capacity;
            this.color = color;
            this.border = border;
            this.caption = caption;
        }

        @Override public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            int x = relativeX, y = relativeY;
            if (width > height) {
                int stored = amount.getAsInt();
                var value = Component.literal(com.example.mekanismmagic.client.gui.GuiMachineReadout.compact(stored));
                WorkshopGuiSkin.reserve(graphics, font(), x, y, width, height, stored / (double) capacity, value, false);
                return;
            }
            graphics.fill(x, y, x + width, y + height, border);
            graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xff233a39);
            graphics.hLine(x + 1, x + width - 2, y, 0xffbb9c72);
            graphics.hLine(x + 1, x + width - 2, y + height - 1, 0xffa48c68);
            int fill = (int) ((height - 2) * Math.clamp(amount.getAsInt() / (double) capacity, 0D, 1D));
            if (fill > 0) graphics.fill(x + 2, y + height - fill - 1, x + width - 2, y + height - 1, color);
            for (int line = y + 6; line < y + height - 1; line += 5) graphics.fill(x + 1, line, x + 3, line + 1, 0xFFB4BBC3);
        }
        @Override public void updateTooltip(int x, int y) { setTooltip(Tooltip.create(caption.get())); }
    }

    static Gauge fluid(IGuiWrapper gui, Box pos, int tank,
            com.example.mekanismmagic.integration.universal.UniversalFluidInventory inventory, IntConsumer send) {
        return new Gauge(gui, pos, () -> inventory.stack(tank).getAmount(), 16_000, 0xFF58A3DE,
                tank == 2 ? 0xFF3753A2 : 0xFFAA5555,
                () -> Component.translatable(KEY + "fluid_amount", inventory.stack(tank).getHoverName(), inventory.stack(tank).getAmount())) {
            @Override public boolean mouseClicked(double x, double y, int button) {
                if (!isMouseOver(x, y) || button != 0 || net.minecraft.client.Minecraft.getInstance().player == null
                        || !(net.minecraft.client.Minecraft.getInstance().player.containerMenu.getCarried().getItem()
                                instanceof mekanism.common.item.ItemGaugeDropper)) return false;
                send.accept(UniversalMagicRecipeControls.DROPPER_BUTTON + tank);
                return true;
            }
        };
    }

    static void drawReservations(GuiGraphics graphics, java.util.List<? extends net.minecraft.world.inventory.Slot> slots) {
        for (var slot : slots) if (slot.x >= 0 && slot instanceof InventoryContainerSlot view
                && view.getInventorySlot() instanceof UniversalMediaSlot media && media.reservedAmount() > 0) {
            lock(graphics, slot.x + 10, slot.y, 0xFFFFE46C);
        }
    }

    static void preserveVisibleBounds(java.util.List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children,
            java.util.List<? extends net.minecraft.world.inventory.Slot> slots) {
        for (var widget : children) if (widget instanceof mekanism.client.gui.element.slot.GuiSlot gui) {
            if (gui.getRelativeX() < 0 || gui.getRelativeY() < 0) { gui.visible = false; continue; }
            for (var slot : slots) if (slot.x == gui.getRelativeX() + 1 && slot.y == gui.getRelativeY() + 1
                    && slot instanceof InventoryContainerSlot inventory && inventory.getInventorySlot() instanceof UniversalMediaSlot media) {
                gui.hover(ignored -> media.reservedAmount() == 0 ? java.util.List.of()
                        : java.util.List.of(Component.translatable(KEY + "medium_reserved", media.reservedAmount(), media.getCount())));
                break;
            }
        }
    }

    static void lock(GuiGraphics graphics, int x, int y, int color) {
        graphics.fill(x, y + 3, x + 7, y + 8, 0xFF24252B);
        graphics.fill(x + 1, y + 4, x + 6, y + 7, color);
        graphics.fill(x + 2, y + 1, x + 5, y + 2, color);
        graphics.fill(x + 1, y + 2, x + 2, y + 4, color);
        graphics.fill(x + 5, y + 2, x + 6, y + 4, color);
    }
}
