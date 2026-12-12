package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.client.gui.GuiMachineSettingsWindow;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMatrixStructure;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.common.inventory.container.SelectedWindowData.WindowType;
import mekanism.common.lib.collection.LRU;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** Layer plan relative to the placed controller, using the same geometry as structure validation. */
final class UniversalMatrixGuideWindow extends GuiWindow {
    private static final String GUIDE = "gui.mekanism_magic.universal.guide.";
    private static final int WIDTH = 156;
    private static final int HEIGHT = 164;
    private static final int SIZE = UniversalMatrixStructure.WIDTH;
    private static final int MIDDLE = SIZE / 2;
    private static final int CELL_SIZE = 9;
    private static final int GRID_X = 12;
    private static final int GRID_Y = 56;
    private static final int CASING_COLOR = 0xFF8499AF;
    private static final int CONTROLLER_COLOR = 0xFF39BECF;
    private static final int CORE_COLOR = 0xFFE2B762;
    private static final boolean[][][] CASINGS = casingLayers();

    private final UniversalMagicMachineBlockEntity tile;
    private final MekanismButton previous;
    private final MekanismButton next;
    private int layer = MIDDLE;

    private static boolean[][][] casingLayers() {
        boolean[][][] result = new boolean[SIZE][SIZE][SIZE];
        for (BlockPos position : UniversalMatrixStructure.requiredCasings(BlockPos.ZERO, Direction.NORTH)) {
            result[position.getY() + MIDDLE][position.getZ()][position.getX() + MIDDLE] = true;
        }
        return result;
    }

    static void open(GuiMekanism<?> screen, UniversalMagicMachineBlockEntity tile) {
        for (GuiWindow window : screen.getWindows()) {
            if (window instanceof UniversalMatrixGuideWindow) {
                var windows = (LRU<GuiWindow>) screen.getWindows();
                GuiWindow current = windows.peek();
                if (current != window) {
                    if (current != null) {
                        current.onFocusLost();
                    }
                    windows.moveUp(window);
                    window.onFocused();
                }
                screen.setFocused(window);
                return;
            }
        }
        screen.addWindow(new UniversalMatrixGuideWindow(screen, tile));
    }

    private UniversalMatrixGuideWindow(GuiMekanism<?> screen, UniversalMagicMachineBlockEntity tile) {
        super(screen, initialX(screen), clampedY(screen.getGuiTop(), 18), WIDTH, HEIGHT, WindowType.UNSPECIFIED);
        this.tile = tile;
        interactionStrategy = InteractionStrategy.ALL;
        previous = addChild(new MekanismButton(screen, relativeX + 9, relativeY + 21, 16, 16,
                Component.literal("‹"), (element, mouseX, mouseY) -> moveLayer(-1), null));
        next = addChild(new MekanismButton(screen, relativeX + WIDTH - 25, relativeY + 21, 16, 16,
                Component.literal("›"), (element, mouseX, mouseY) -> moveLayer(1), null));
        previous.setTooltip(Tooltip.create(Component.translatable(GUIDE + "previous")));
        next.setTooltip(Tooltip.create(Component.translatable(GUIDE + "next")));
    }

    private static int initialX(GuiMekanism<?> screen) {
        int viewportWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return GuiMachineSettingsWindow.clampedRelativePosition(
                screen.getXSize() + 34, screen.getGuiLeft(), WIDTH, viewportWidth);
    }

    private static int clampedY(int guiTop, int position) {
        return GuiMachineSettingsWindow.clampedRelativePosition(position, guiTop, HEIGHT,
                Minecraft.getInstance().getWindow().getGuiScaledHeight());
    }

    private boolean moveLayer(int offset) {
        layer = Math.clamp(layer + offset, 0, SIZE - 1);
        previous.active = layer > 0;
        next.active = layer + 1 < SIZE;
        return true;
    }

    @Override
    public void resize(int prevLeft, int prevTop, int left, int top) {
        super.resize(prevLeft, prevTop, left, top);
        int x = GuiMachineSettingsWindow.clampedRelativePosition(relativeX, left, WIDTH,
                Minecraft.getInstance().getWindow().getGuiScaledWidth());
        move(x - relativeX, clampedY(top, relativeY) - relativeY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button) || isMouseOver(mouseX, mouseY);
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderForeground(graphics, mouseX, mouseY);
        drawTitleText(graphics, Component.translatable(GUIDE + "title"), 6);
        MagicGuiTheme.renderReadoutFrame(graphics, relativeX + 6, relativeY + 39, WIDTH - 12, HEIGHT - 45);
        int yOffset = layer - MIDDLE;
        centered(graphics, Component.translatable(GUIDE + "layer",
                layer + 1, SIZE, tile.getBlockPos().getY() + yOffset), 25, screenTextColor());
        Component facing = Component.translatable(GUIDE + "direction." + tile.getDirection().getName());
        centered(graphics, Component.translatable(GUIDE + "front", facing), 43, MagicGuiTheme.textPrimary());
        drawLayer(graphics, yOffset);
        drawLegend(graphics, "casing", 63, CASING_COLOR);
        drawLegend(graphics, "controller", 83, CONTROLLER_COLOR);
        drawLegend(graphics, "core", 103, CORE_COLOR);
        graphics.drawString(font(), Component.translatable(GUIDE + "casing"),
                relativeX + 108, relativeY + 114, MagicGuiTheme.textMuted(), false);
        int missing = tile.getMissingCasings();
        Component remaining = missing < 0
                ? Component.translatable(GUIDE + "unloaded")
                : Component.translatable(GUIDE + "missing", missing, UniversalMatrixStructure.CASING_COUNT);
        centered(graphics, remaining, 146, MagicGuiTheme.textPrimary());
    }

    private void drawLayer(GuiGraphics graphics, int yOffset) {
        int empty = MagicGuiTheme.isLight() ? 0xFFD7E0EA : 0xFF27364A;
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int offsetX = x - MIDDLE;
                int color = empty;
                if (yOffset == 0 && offsetX == 0 && z == 0) {
                    color = CONTROLLER_COLOR;
                } else if (CASINGS[layer][z][x]) {
                    color = yOffset == 0 && offsetX == 0 && z == MIDDLE ? CORE_COLOR : CASING_COLOR;
                }
                int left = relativeX + GRID_X + x * CELL_SIZE;
                int top = relativeY + GRID_Y + z * CELL_SIZE;
                graphics.fill(left, top, left + CELL_SIZE - 1, top + CELL_SIZE - 1, color);
            }
        }
    }

    private void drawLegend(GuiGraphics graphics, String label, int y, int color) {
        int left = relativeX + 100;
        int top = relativeY + y;
        graphics.fill(left, top + 1, left + 5, top + 6, color);
        graphics.drawString(font(), Component.translatable(GUIDE + label),
                left + 8, top, MagicGuiTheme.textPrimary(), false);
    }

    private void centered(GuiGraphics graphics, Component text, int y, int color) {
        int x = relativeX + (WIDTH - font().width(text)) / 2;
        graphics.drawString(font(), text, x, relativeY + y, color, false);
    }
}
