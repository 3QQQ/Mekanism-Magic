package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.gui.MagicGuiStyle;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Local work surfaces and instrument sprites for the early workshop and its production lines. */
public final class WorkshopGuiSkin {
    private static final int BRASS = 0xffbb9768;
    private static final int PAPER = 0xfff3e5c9;
    private static final Map<ResourceLocation, Finishes> SPRITES = sprites();

    enum Process {
        CONVERSION("conversion"), ASSEMBLY("assembly"), RITUAL("ritual"), RESOURCE("resource"), COLLECTOR("collector");

        private final ResourceLocation seal;

        Process(String id) { seal = texture("marks/" + id); }
    }

    private record Finishes(ResourceLocation light, ResourceLocation dark, ResourceLocation nativeMek) { }

    private WorkshopGuiSkin() { }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "textures/gui/workshop/" + path + ".png");
    }

    private static Map<ResourceLocation, Finishes> sprites() {
        Map<ResourceLocation, Finishes> map = new HashMap<>();
        for (String path : List.of("slot/input", "slot/input_2", "slot/output", "slot/output_2", "slot/power", "slot/extra",
                "progress/tall_right", "button", "inner_screen", "button/crafting")) {
            String asset = path.equals("button/crafting") ? "recipe" : path;
            var light = texture("light/" + asset);
            var dark = texture("dark/" + asset);
            var nativeMek = path.equals("button") ? texture("native/button") : path.equals("button/crafting") ? texture("dark/recipe") : light;
            map.put(ResourceLocation.fromNamespaceAndPath("mekanism", "gui/" + path + ".png"), new Finishes(light, dark, nativeMek));
        }
        for (String name : List.of("configuration", "transporter_config", "upgrade", "public", "private", "protected", "sorting")) {
            var pale = texture("dark/glyph/" + name);
            map.put(ResourceLocation.fromNamespaceAndPath("mekanism", "gui/" + name + ".png"),
                    new Finishes(texture("light/glyph/" + name), pale, pale));
        }
        map.put(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "gui_style/icons/settings/mekanism.png"),
                new Finishes(texture("light/settings"), texture("dark/settings"), texture("dark/settings")));
        return Map.copyOf(map);
    }

    @Nullable
    public static ResourceLocation widget(Object screen, ResourceLocation original) {
        if (!(screen instanceof UniversalWorkbenchScreen<?, ?> bench) || bench.workbench() == null) return null;
        var sprite = SPRITES.get(original);
        if (sprite == null || MagicGuiStyle.isTerminal()) return null;
        if (MagicGuiStyle.isMekanism()) return sprite.nativeMek();
        return MagicGuiTheme.isLight() ? sprite.light() : sprite.dark();
    }

    static int readoutInk() {
        if (MagicGuiStyle.isTerminal()) return MagicGuiTheme.textMuted();
        return MagicGuiTheme.isLight() ? 0xff48594d : 0xffbdd2c4;
    }

    static int titleColor() { return MagicGuiStyle.isTerminal() ? MagicGuiTheme.textPrimary() : PAPER; }

    static void frame(GuiGraphics g, int x, int y, int width, int height, int inventoryY, UniversalPanelLayout layout,
                      Process process, boolean running) {
        int end = x + width;
        boolean light = MagicGuiTheme.isLight();
        boolean terminal = MagicGuiStyle.isTerminal();
        int edge = terminal ? MagicGuiTheme.accentRitual() : BRASS;
        if (!terminal) {
            // The case uses the existing padded Mekanism bounds, including the seams where its side tabs dock.
            int left = x - 3, top = y - 3, right = end + 3, bottom = y + height + 3;
            g.fill(left + 2, top, right - 2, bottom, 0xff534e40);
            g.fill(left, top + 2, right, bottom - 2, 0xff534e40);
            g.fillGradient(left + 1, top + 2, right - 1, bottom - 2, 0xff746c56, 0xff535d51);
            g.hLine(left + 3, right - 4, top + 1, 0xffb4a17b);
            g.hLine(left + 3, right - 4, bottom - 2, 0xff293b36);
            g.fill(x, y, end, y + height, light ? 0xffbcc1aa : 0xff26352f);
            g.fillGradient(x + 1, y + 1, end - 1, y + 15, 0xff2a4441, 0xff223632);
            g.fillGradient(x + 1, y + 15, end - 1, y + inventoryY - 2,
                    light ? 0xffe3e0c9 : 0xff263a37, light ? 0xffcbd1bd : 0xff1c2e2d);
            g.fillGradient(x + 1, y + inventoryY - 1, end - 1, y + height - 1,
                    light ? 0xffc6cbbd : 0xff283431, light ? 0xffbac1b4 : 0xff222f2e);
            g.hLine(x + 3, end - 4, y + 15, 0xff677360);
            g.hLine(x + 3, end - 4, y + inventoryY - 2, light ? 0xff929b86 : 0xff495b50);
            int flange = light ? 0xffb1aa8e : 0xff435348;
            for (int at : new int[]{x + 2, end - 4}) {
                g.vLine(at, y + 20, y + inventoryY - 7, flange);
                g.hLine(at - 1, at + 1, y + 22, edge);
                g.hLine(at - 1, at + 1, y + inventoryY - 9, edge);
            }
            if (layout.inputColumns > 0) {
                brackets(g, x, y, layout.input(0), layout.input(layout.inputColumns * layout.inputRows - 1),
                        light ? 0xffa1815c : 0xff927856);
                brackets(g, x, y, layout.output(0), layout.output(layout.outputColumns * layout.outputRows - 1),
                        light ? 0xff618577 : 0xff719787);
            } else if (layout == UniversalPanelLayout.RESOURCE) {
                instrumentFace(g, x, y, layout.resourceInput(), light);
                instrumentFace(g, x, y, layout.resourceOutput(), light);
                brackets(g, x, y, layout.resourceInput(), layout.resourceInput(), light ? 0xff99846a : 0xff927856);
                brackets(g, x, y, layout.resourceOutput(), layout.resourceOutput(), light ? 0xff658679 : 0xff719787);
            }
        }
        g.hLine(x + 3, x + 9, y + 1, edge);
        g.vLine(x + 1, y + 2, y + 7, edge);
        g.hLine(end - 10, end - 4, y + height - 2, edge);
        int sealX = x + layout.settings().x() - 18;
        int tint = terminal ? MagicGuiTheme.textPrimary() : running ? 0xffb2e6c9 : 0xffd2b88d;
        g.setColor(((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, 1);
        g.blit(process.seal, sealX, y + 1, 14, 14, 0, 0, 32, 32, 32, 32);
        g.setColor(1, 1, 1, 1);
    }

    private static void instrumentFace(GuiGraphics g, int x, int y, Box box, boolean light) {
        g.fillGradient(x + box.x(), y + box.y(), x + box.right(), y + box.bottom(),
                light ? 0xffece9d6 : 0xff29413c, light ? 0xffd7dcc8 : 0xff1c322f);
        g.hLine(x + box.x() + 4, x + box.right() - 5, y + box.y(), light ? 0xffb8b497 : 0xff5d7361);
    }

    private static void brackets(GuiGraphics g, int ox, int oy, Box first, Box last, int color) {
        int left = ox + first.x() - 2, top = oy + first.y() - 2;
        int right = ox + last.right() + 1, bottom = oy + last.bottom() + 1;
        g.hLine(left, left + 4, top, color);
        g.vLine(left, top, top + 3, color);
        g.hLine(right - 4, right, bottom, color);
        g.vLine(right, bottom - 3, bottom, color);
    }

    static void reserve(GuiGraphics g, Font font, int x, int y, int w, int h, double fraction, Component value,
                        boolean power) {
        boolean light = MagicGuiTheme.isLight();
        int color = power ? (light ? 0xff376b54 : 0xff88cfaa) : (light ? 0xff795b94 : 0xffc6a2df);
        int center = y + h / 2;
        if (power) {
            g.hLine(x + 2, x + 6, center - 3, color);
            g.hLine(x + 1, x + 5, center - 2, color);
            g.hLine(x, x + 5, center - 1, color);
            g.hLine(x + 2, x + 4, center, color);
            g.hLine(x + 1, x + 3, center + 1, color);
            g.fill(x + 1, center + 2, x + 2, center + 3, color);
        } else {
            g.blit(UniversalMagicResources.COMMON_ICON, x - 1, y - 1, 10, 10, 0, 0, 32, 32, 32, 32);
        }
        int start = x + 11;
        int end = x + w - 1;
        if (end - start - font.width(value) >= 23) {
            int valueX = end - font.width(value);
            g.drawString(font, value, valueX, y + (h - font.lineHeight + 1) / 2, MagicGuiTheme.textPrimary(), false);
            end = valueX - 4;
        }
        if (end <= start) return;
        g.fill(start, center - 1, end, center + 1, light ? 0xff929d8c : 0xff475c54);
        if (fraction > 0 && Double.isFinite(fraction)) {
            int filled = Math.max(1, (int) Math.round((end - start) * Math.clamp(fraction, 0, 1)));
            g.fill(start, center - 1, start + filled, center + 1, color);
        }
    }
}
