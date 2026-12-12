package com.example.mekanismmagic.integration.ae2.mohist;

import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Pixel artwork, metalwork and typography shared by the four control-room views. */
final class MohistConsoleSkin {
    static final int PAPER = 0xfff3eddf;
    static final int MUTED = 0xffb1c2bb;
    static final int JADE = 0xff9be2c3;
    static final int GOLD = 0xffebc58a;
    static final int ALERT = 0xfff0a184;
    static final int LINE = 0xff415350;
    static final int SPINE = 32;

    static final ResourceLocation OVERVIEW = texture("overview");
    static final ResourceLocation INSTRUMENT = texture("instrument");
    private static final ResourceLocation SEAL = texture("seal");
    private static final ResourceLocation ICONS = texture("icons");

    enum Icon { OVERVIEW, PATTERNS, MAGIC, STRUCTURE, LINK, ORDERS, PLAY, PAUSE, PROJECT, BUILD, NEXT }

    private MohistConsoleSkin() { }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "textures/gui/mohist/" + name + ".png");
    }

    static void shell(GuiGraphics g, int w, int h) {
        // A stepped outside corner keeps the bezel legible even at GUI scale one.
        g.fill(3, h - 1, w - 2, h + 1, 0xb008100f);
        g.fill(2, 0, w - 2, h, 0xff544e3f);
        g.fill(0, 2, w, h - 2, 0xff544e3f);
        g.fillGradient(1, 2, w - 1, h - 2, 0xff273839, 0xff1a2829);
        g.fill(2, 1, w - 2, 2, 0xffa48b65);
        g.hLine(3, w - 4, h - 2, 0xff101a1a);
        g.vLine(w - 2, 3, h - 4, 0xff303b37);

        g.fillGradient(2, 3, SPINE, h - 3, 0xff182a29, 0xff112020);
        g.vLine(SPINE, 3, h - 4, 0xff101b1b);
        g.vLine(SPINE + 1, 3, h - 4, 0xff595c4e);
        g.fillGradient(SPINE + 2, 3, w - 2, 26, 0xff273737, 0xff223132);
        g.hLine(SPINE + 2, w - 3, 26, 0xff122020);
        g.hLine(SPINE + 6, w - 5, 27, 0xff4b5952);
        g.hLine(SPINE + 6, SPINE + 23, 27, 0xffb19668);

        art(g, SEAL, 5, 5, 23, 23, 96, 96);
        g.hLine(8, SPINE - 7, 30, 0xff526253);
        g.hLine(9, SPINE - 8, h - 11, 0xff344a45);
        g.hLine(13, SPINE - 12, h - 8, 0xff947d58);
        g.hLine(3, 9, 1, 0xffd1b084);
        g.vLine(1, 3, 8, 0xffa0865c);
        g.hLine(w - 11, w - 4, h - 2, 0xff9c835c);
        g.vLine(w - 2, h - 10, h - 4, 0xff76664e);
    }

    static void art(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int sourceW, int sourceH) {
        g.blit(texture, x, y, w, h, 0, 0, sourceW, sourceH, sourceW, sourceH);
    }

    static void icon(GuiGraphics g, Icon icon, int x, int y, int size, int color) {
        g.setColor(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1);
        g.blit(ICONS, x, y, size, size, 16 * icon.ordinal(), 0, 16, 16, 176, 16);
        g.setColor(1, 1, 1, 1);
    }

    static void well(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xff4b5b53);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xff162726, 0xff1a302e);
        g.hLine(x + 1, x + w - 2, y + 1, 0xff111e1e);
    }

    static void slot(GuiGraphics g, int x, int y, boolean pattern, boolean occupied, int group) {
        int seam = pattern ? 0xff40564f : 0xff4b5350;
        int floor = pattern ? (group == 1 ? 0xff1c3331 : 0xff192e2d) : 0xff293331;
        g.fill(x - 1, y - 1, x + 17, y + 17, seam);
        g.fill(x, y, x + 16, y + 16, floor);
        g.hLine(x, x + 15, y, 0xff142322);
        g.hLine(x + 1, x + 15, y + 15, pattern ? 0xff30473e : 0xff3b4741);
        if (pattern && occupied) g.hLine(x + 11, x + 14, y + 15, 0xffb99c6f);
    }

    static void centered(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        g.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    static void fitted(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        if (width <= 0) return;
        if (font.width(text) <= width) {
            g.drawString(font, text, x, y, color, false);
        } else {
            var ellipsis = "…";
            g.drawString(font, font.plainSubstrByWidth(text.getString(), Math.max(0, width - font.width(ellipsis))) + ellipsis,
                    x, y, color, false);
        }
    }

    static void lamp(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 3, y + 4, color);
        g.fill(x, y + 1, x + 4, y + 3, color);
    }
}
