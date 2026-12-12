package com.example.mekanismmagic.client.gui;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.config.MagicClientConfig.GuiStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Resolves Mekanism GUI assets to this addon's isolated themed copies. */
public final class MagicGuiTextures {
    private static final String MEKANISM_NAMESPACE = "mekanism";
    private static final String GUI_PREFIX = "gui/";
    private static final String DARK_THEME_PREFIX = "gui_style/magic/dark/";
    private static final String LIGHT_THEME_PREFIX = "gui_style/magic/light/";
    private static final Map<Key, ResourceLocation> THEME_TEXTURES = new ConcurrentHashMap<>();
    private static final ResourceLocation SOURCE_BAR = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui_style/common/source_bar.png");
    private static final ResourceLocation LEGACY_SOURCE_BAR = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "textures/gui/source_bar.png");
    private static final ResourceLocation SETTINGS_ICON = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui_style/icons/settings/mekanism.png");
    private record Key(ResourceLocation original, GuiStyle style, boolean light) { }

    private MagicGuiTextures() {
    }

    public static void clearCaches() {
        THEME_TEXTURES.clear();
    }

    public static ResourceLocation resolve(ResourceLocation original) {
        var screen = Minecraft.getInstance().screen;
        if (!isThemeActive(screen)) return original;
        var workshop = com.example.mekanismmagic.integration.universal.client.WorkshopGuiSkin.widget(screen, original);
        if (workshop != null) return workshop;
        return forOwnGui(original);
    }

    /** Explicit ownership boundary for this mod's JEI drawables (not the whole JEI screen). */
    public static ResourceLocation forOwnGui(ResourceLocation original) {
        GuiStyle style = MagicGuiStyle.effectiveStyle();
        boolean light = MagicGuiTheme.isLight();
        Key key = new Key(original, style, light);
        ResourceLocation resolved = THEME_TEXTURES.get(key);
        if (resolved != null) {
            return resolved;
        }
        resolved = resolveForStyle(original, style, light);
        if (resolved.equals(original)) return original;
        // Unknown addon glyphs keep their source resource instead of becoming missing-texture squares.
        if (Minecraft.getInstance().getResourceManager().getResource(resolved).isEmpty()) {
            resolved = original;
        }
        ResourceLocation raced = THEME_TEXTURES.putIfAbsent(key, resolved);
        return raced == null ? resolved : raced;
    }

    /** Pure candidate mapping; absent resources fall back to the original, never another style. */
    static ResourceLocation resolveForStyle(ResourceLocation original, GuiStyle style, boolean light) {
        if (original.equals(SETTINGS_ICON)) {
            String name = switch (style) {
                case MEKANISM -> "mekanism";
                case MAGIC -> light ? "magic_light" : "magic_dark";
                case AE -> light ? "ae_light" : "ae_dark";
            };
            return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "gui_style/icons/settings/" + name + ".png");
        }
        if (original.equals(SOURCE_BAR) || original.equals(LEGACY_SOURCE_BAR)) {
            return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                    style == GuiStyle.AE ? "gui_style/ae/source_bar.png" : "gui_style/common/source_bar.png");
        }
        if (!MEKANISM_NAMESPACE.equals(original.getNamespace()) || !original.getPath().startsWith(GUI_PREFIX)) return original;
        String prefix = switch (style) {
            case MEKANISM -> "gui_style/mekanism/";
            case MAGIC -> light ? LIGHT_THEME_PREFIX : DARK_THEME_PREFIX;
            case AE -> light ? "gui_style/ae/light/" : "gui_style/ae/dark/";
        };
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, prefix + original.getPath().substring(GUI_PREFIX.length()));
    }

    public static boolean isThemeActive() {
        return isThemeActive(Minecraft.getInstance().screen);
    }

    /** Pure dispatch boundary shared by every addon machine, including the information-layout samples. */
    public static boolean isThemeActive(Object screen) {
        return screen instanceof MagicThemedScreen;
    }
}
