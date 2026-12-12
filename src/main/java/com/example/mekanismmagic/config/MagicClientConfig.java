package com.example.mekanismmagic.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-only presentation settings that never affect world data. */
public final class MagicClientConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.EnumValue<GuiStyle> GUI_STYLE;
    private static final ModConfigSpec.BooleanValue AUTO_AE_STYLE;
    private static final ModConfigSpec.EnumValue<GuiTheme> GUI_THEME;
    private static final ModConfigSpec.BooleanValue ANIMATIONS_ENABLED;
    private static final ModConfigSpec.BooleanValue FORCE_WORKING_ANIMATIONS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        GUI_STYLE = builder
                .comment("Machine GUI style: native Mekanism, general magic, or AE terminal.",
                        "This affects only Mekanism Magic machine interfaces.")
                .translation("config.mekanism_magic.gui_style")
                .defineEnum("guiStyle", GuiStyle.MEKANISM);
        AUTO_AE_STYLE = builder
                .comment("Use the AE style while the supported AE Terminal resource pack is loaded.",
                        "The saved manual style is retained and restored when the pack is removed.")
                .translation("config.mekanism_magic.auto_ae_style")
                .define("autoAeStyle", true);
        GUI_THEME = builder
                .comment("Color scheme for the general magic and AE styles. Native Mekanism has one appearance.")
                .translation("config.mekanism_magic.gui_theme")
                .defineEnum("guiTheme", GuiTheme.DARK);
        ANIMATIONS_ENABLED = builder
                .comment("Render animated machine mechanisms, Drygmy displays, "
                        + "and Source inside magic pipes. Disabling this does "
                        + "not affect machine operation or Source transfer.")
                .translation("config.mekanism_magic.animations_enabled")
                .define("animationsEnabled", true);
        FORCE_WORKING_ANIMATIONS = builder
                .comment("Client-side visual test option. When enabled, show "
                        + "working animations on idle machines and empty Source "
                        + "pipes without changing recipes, energy, or networks.")
                .translation("config.mekanism_magic.force_working_animations")
                .define("forceWorkingAnimations", false);
        SPEC = builder.build();
    }

    private MagicClientConfig() {
    }

    public static GuiStyle guiStyle() {
        return SPEC.isLoaded() ? GUI_STYLE.get() : GuiStyle.MEKANISM;
    }

    public static void setGuiStyle(GuiStyle style) {
        java.util.Objects.requireNonNull(style, "style");
        if (!SPEC.isLoaded()) {
            return;
        }
        GUI_STYLE.set(style);
        GUI_STYLE.save();
    }

    public static void cycleStyle() {
        GuiStyle[] styles = GuiStyle.values();
        setGuiStyle(styles[(guiStyle().ordinal() + 1) % styles.length]);
    }

    public static boolean autoAeStyle() {
        return !SPEC.isLoaded() || AUTO_AE_STYLE.get();
    }

    public static void toggleAutoAeStyle() {
        if (!SPEC.isLoaded()) {
            return;
        }
        AUTO_AE_STYLE.set(!autoAeStyle());
        AUTO_AE_STYLE.save();
    }

    public static GuiTheme guiTheme() {
        return SPEC.isLoaded() ? GUI_THEME.get() : GuiTheme.DARK;
    }

    public static boolean isLight() {
        return guiTheme() == GuiTheme.LIGHT;
    }

    public static boolean animationsEnabled() {
        return !SPEC.isLoaded() || ANIMATIONS_ENABLED.get();
    }

    public static boolean forceWorkingAnimations() {
        return SPEC.isLoaded() && FORCE_WORKING_ANIMATIONS.get();
    }

    public static void toggleTheme() {
        if (!SPEC.isLoaded()) {
            return;
        }
        GUI_THEME.set(isLight() ? GuiTheme.DARK : GuiTheme.LIGHT);
        GUI_THEME.save();
    }

    public enum GuiStyle {
        MEKANISM,
        MAGIC,
        AE
    }

    public enum GuiTheme {
        DARK,
        LIGHT
    }
}
