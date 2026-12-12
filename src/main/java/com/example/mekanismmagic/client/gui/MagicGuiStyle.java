package com.example.mekanismmagic.client.gui;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.config.MagicClientConfig;
import com.example.mekanismmagic.config.MagicClientConfig.GuiStyle;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Built-in style selection and content-based, enabled-resource-pack AE linkage. */
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
@SuppressWarnings("removal")
public final class MagicGuiStyle implements ResourceManagerReloadListener {
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui/style.json");
    private static final ResourceLocation BUILTIN = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui_style/ae/style.json");
    private static final ResourceLocation AE_DARK_BUTTON = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui_theme/button.png");
    private static final ResourceLocation AE_LIGHT_BUTTON = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "gui_theme_light/button.png");
    // Fingerprints of the user-supplied 1.8 pack. Names alone and generic
    // "terminal" JSON are insufficient: the rejected native-gray pack uses it too.
    private static final String AE_STYLE_SHA = "8263afb51a102e843da274b4ea682da39fb85f1585fd8a524913cb78434f6ba7";
    private static final String AE_DARK_SHA = "0d18d4b258915bd608e92530a81bf2c08dcb3def77cca8de036f272ae52a98c5";
    private static final String AE_LIGHT_SHA = "aea91177238d017fb3883c5861e865f10664aac29d3e84100bfc6d7eb0aba0fb";
    private static final Palettes DEFAULT_AE = new Palettes(
            new MagicGuiTheme.Palette(0xFFDCDEE8, 0xFFB6B6C6, 0xFFDCDEE8, 0xFFD7DBE6,
                    0xFF74C6B4, 0xFFC0A0EE, 0xFF50596E, 0xFF30333E, 0xFF30333E, 0xFF30333E,
                    0xFF202331, 0xFF858FA5, 0xFF40485E),
            new MagicGuiTheme.Palette(0xFF403E50, 0xFF535366, 0xFF403E50, 0xFFD7DBE6,
                    0xFF286D5C, 0xFF705095, 0xFF9A9FB4, 0xFFCBCCD4, 0xFFCBCCD4, 0xFFCBCCD4,
                    0xFF413F54, 0xFFF2F2F2, 0xFF878FA5));
    private static volatile State state = new State(DEFAULT_AE, false);

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new MagicGuiStyle());
    }

    public static GuiStyle effectiveStyle() {
        return selectedStyle(MagicClientConfig.guiStyle(), MagicClientConfig.autoAeStyle(), state.aePackLoaded());
    }

    static GuiStyle selectedStyle(GuiStyle requested, boolean automatic, boolean aePackLoaded) {
        return automatic && aePackLoaded ? GuiStyle.AE : requested == null ? GuiStyle.MEKANISM : requested;
    }

    public static boolean isMekanism() { return effectiveStyle() == GuiStyle.MEKANISM; }

    /** Existing render callers use this for the compact AE terminal case. */
    public static boolean isTerminal() { return effectiveStyle() == GuiStyle.AE; }

    public static boolean isAePackLoaded() { return state.aePackLoaded(); }

    public static boolean isAutoAeStyleActive() { return MagicClientConfig.autoAeStyle() && state.aePackLoaded(); }

    static MagicGuiTheme.Palette palette(boolean light, MagicGuiTheme.Palette fallback) {
        if (!isTerminal()) return fallback;
        Palettes current = state.ae();
        return light ? current.light() : current.dark();
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Palettes loaded = DEFAULT_AE;
        var resource = manager.getResource(BUILTIN);
        if (resource.isPresent()) {
            try (var reader = resource.get().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.get("schema_version").getAsInt() != 1
                        || !"terminal".equals(json.get("style").getAsString())) {
                    throw new IllegalArgumentException("Unsupported GUI style schema");
                }
                loaded = new Palettes(parsePalette(json.getAsJsonObject("dark")),
                        parsePalette(json.getAsJsonObject("light")));
            } catch (Exception failure) {
                LOGGER.warn("Ignoring invalid built-in AE GUI palette {}", BUILTIN, failure);
            }
        }
        // A reload never overwrites the saved manual choice. Removing the pack
        // restores it, and a built-in palette alone cannot trigger auto linkage.
        state = new State(loaded, detectAePack(manager));
        MagicGuiTextures.clearCaches();
    }

    private static boolean detectAePack(ResourceManager manager) {
        // Scan the enabled stack, not just its winning top resource. Another
        // pack above AE must not make us claim that the AE pack was unloaded.
        for (var style : manager.getResourceStack(LOCATION)) {
            try {
                String pack = style.sourcePackId();
                if (pack.equals("vanilla") || pack.equals("mod_resources")
                        || pack.startsWith("mod/") || pack.startsWith("mod:")) continue;
                if (matches(style, AE_STYLE_SHA)
                        && hasMatchingResource(manager, AE_DARK_BUTTON, pack, AE_DARK_SHA)
                        && hasMatchingResource(manager, AE_LIGHT_BUTTON, pack, AE_LIGHT_SHA)) return true;
            } catch (IOException failure) {
                LOGGER.warn("Could not inspect enabled AE GUI resource pack", failure);
            }
        }
        return false;
    }

    private static boolean hasMatchingResource(ResourceManager manager, ResourceLocation path, String pack, String sha) throws IOException {
        for (var resource : manager.getResourceStack(path)) {
            if (pack.equals(resource.sourcePackId()) && matches(resource, sha)) return true;
        }
        return false;
    }

    private static boolean matches(net.minecraft.server.packs.resources.Resource resource, String expected) throws IOException {
        try (var input = resource.open()) {
            // The authentic JSON and button PNGs are tiny; do not allocate an
            // unbounded buffer for unrelated enabled packs while identifying them.
            byte[] bytes = input.readNBytes(65_537);
            return bytes.length <= 65_536 && HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(expected);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Java runtime has no SHA-256", impossible);
        }
    }

    private static MagicGuiTheme.Palette parsePalette(JsonObject json) {
        return new MagicGuiTheme.Palette(color(json, "textPrimary"), color(json, "textMuted"),
                color(json, "textPanel"), color(json, "textScreen"), color(json, "accentSource"),
                color(json, "accentRitual"), color(json, "frame"), color(json, "header"),
                color(json, "workSurface"), color(json, "inventorySurface"), color(json, "panelShadow"),
                color(json, "frameDetail"), color(json, "frameDetailSoft"));
    }

    private static int color(JsonObject json, String key) {
        String value = json.get(key).getAsString();
        if (!value.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid color: " + key);
        return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
    }

    private record Palettes(MagicGuiTheme.Palette dark, MagicGuiTheme.Palette light) { }
    private record State(Palettes ae, boolean aePackLoaded) { }
}
