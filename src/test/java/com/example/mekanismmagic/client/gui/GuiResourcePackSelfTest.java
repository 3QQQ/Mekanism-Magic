package com.example.mekanismmagic.client.gui;

import com.example.mekanismmagic.config.MagicClientConfig;
import com.example.mekanismmagic.config.MagicClientConfig.GuiStyle;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Real reload-listener acceptance: only the supplied AE pack triggers automatic selection. */
public final class GuiResourcePackSelfTest {
    static final ResourceLocation STYLE = own("gui/style.json"), DARK = own("gui_theme/button.png"),
            LIGHT = own("gui_theme_light/button.png"), BUILTIN = own("gui_style/ae/style.json");
    private GuiResourcePackSelfTest() { }

    public static void main(String[] args) throws Exception {
        String json = new String(imported("style.json"), StandardCharsets.UTF_8);
        int lightPrimary = color(json, "light"), darkPrimary = color(json, "dark");
        try {
            BuiltinGuiStylesSelfTest.memoryConfig(GuiStyle.MAGIC, true, true);
            reload((String) null);
            require(!MagicGuiStyle.isAePackLoaded() && MagicGuiStyle.effectiveStyle() == GuiStyle.MAGIC,
                    "Bundled AE assets were mistaken for an enabled external pack");
            reload(json);
            require(MagicGuiStyle.isAePackLoaded() && MagicGuiStyle.isAutoAeStyleActive()
                            && MagicGuiStyle.effectiveStyle() == GuiStyle.AE,
                    "Authentic AE 1.8 resources did not enable automatic AE");
            require(MagicClientConfig.guiStyle() == GuiStyle.MAGIC, "Automatic selection overwrote the manual preference");
            require(MagicGuiStyle.palette(true, null).textPrimary() == lightPrimary
                            && MagicGuiStyle.palette(false, null).textPrimary() == darkPrimary, "AE palettes unavailable");
            reload(json.replace("#403E50", "#303040"));
            require(!MagicGuiStyle.isAePackLoaded() && MagicGuiStyle.effectiveStyle() == GuiStyle.MAGIC,
                    "An arbitrary terminal palette incorrectly auto-selected AE");
            reload("{\"schema_version\":1,\"style\":\"terminal\",\"dark\":{},\"light\":{}}");
            require(!MagicGuiStyle.isAePackLoaded() && !MagicGuiStyle.isAutoAeStyleActive(), "Malformed replacement left stale AE state");

            Map<ResourceLocation, List<Resource>> partial = authentic(json);
            partial.remove(LIGHT);
            reload(partial);
            require(!MagicGuiStyle.isAePackLoaded(), "A partial copy was detected as the full AE pack");
            Map<ResourceLocation, List<Resource>> split = authentic(json);
            split.put(LIGHT, List.of(resource("file/unrelated.zip", imported("light/button.png"))));
            reload(split);
            require(!MagicGuiStyle.isAePackLoaded(), "Fingerprints from different source packs were combined");
            Map<ResourceLocation, List<Resource>> tampered = authentic(json);
            byte[] changed = imported("dark/button.png").clone(); changed[changed.length - 1] ^= 1;
            tampered.put(DARK, List.of(resource("file/renamed.zip", changed)));
            reload(tampered);
            require(!MagicGuiStyle.isAePackLoaded(), "Modified button retained the exact-source fingerprint");
            Map<ResourceLocation, List<Resource>> stacked = authentic(json);
            for (ResourceLocation location : List.of(STYLE, DARK, LIGHT)) {
                List<Resource> values = new ArrayList<>(stacked.get(location));
                values.add(resource("file/unrelated-overlay.zip", new byte[]{42})); stacked.put(location, List.copyOf(values));
            }
            reload(stacked);
            require(MagicGuiStyle.isAePackLoaded() && MagicGuiStyle.isAutoAeStyleActive(), "A higher overlay hid an enabled AE pack");
            BuiltinGuiStylesSelfTest.memoryConfig(GuiStyle.MAGIC, false, true);
            reload(json);
            require(MagicGuiStyle.isAePackLoaded() && !MagicGuiStyle.isAutoAeStyleActive()
                            && MagicGuiStyle.effectiveStyle() == GuiStyle.MAGIC, "Disabled linkage ignored manual selection");
            BuiltinGuiStylesSelfTest.memoryConfig(GuiStyle.MAGIC, true, true);
            reload(json); reload((String) null);
            require(!MagicGuiStyle.isAePackLoaded() && MagicGuiStyle.effectiveStyle() == GuiStyle.MAGIC, "Removal did not restore manual style");
            BuiltinGuiStylesSelfTest.memoryConfig(GuiStyle.AE, false, true);
            reload((String) null);
            require(MagicGuiStyle.isTerminal() && !MagicGuiStyle.isAePackLoaded(), "Built-in AE still requires an external pack");
            require(MagicGuiStyle.palette(true, null).textPrimary() == lightPrimary, "Built-in AE palette unavailable");
            Map<ResourceLocation, List<Resource>> replacement = base();
            replacement.put(BUILTIN, List.of(resource("mod/mekanism_magic", json.replace("#403E50", "#303040").getBytes(StandardCharsets.UTF_8))));
            reload(replacement);
            require(MagicGuiStyle.palette(true, null).textPrimary() == 0xFF303040, "Reload retained stale built-in colors");
            replacement.put(BUILTIN, List.of(resource("mod/mekanism_magic", new byte[]{42})));
            reload(replacement);
            require(MagicGuiStyle.palette(true, null).textPrimary() == lightPrimary, "Malformed builtin JSON retained stale colors");
            reload(Map.of());
            require(MagicGuiStyle.isTerminal() && MagicGuiStyle.palette(true, null).textPrimary() == lightPrimary, "Missing builtin JSON lost safe defaults");
        } finally { MagicClientConfig.SPEC.acceptConfig(null); reload((String) null); }
        System.out.println("GuiResourcePackSelfTest: exact AE fingerprints, stack/source isolation, manual linkage, builtin palettes and removal passed");
    }

    /** Compatibility entry used by existing off-screen machine-panel acceptance. */
    public static void reload(String json) {
        try { reload(json == null ? base() : authentic(json)); }
        catch (java.io.IOException failure) { throw new IllegalStateException("Cannot construct AE resource fixture", failure); }
    }

    static Map<ResourceLocation, List<Resource>> base() throws java.io.IOException {
        Map<ResourceLocation, List<Resource>> resources = new LinkedHashMap<>();
        resources.put(BUILTIN, List.of(resource("mod/mekanism_magic", imported("style.json")))); return resources;
    }

    static Map<ResourceLocation, List<Resource>> authentic(String json) throws java.io.IOException {
        Map<ResourceLocation, List<Resource>> resources = base(); String id = "file/renamed.zip";
        resources.put(STYLE, List.of(resource(id, json.getBytes(StandardCharsets.UTF_8))));
        resources.put(DARK, List.of(resource(id, imported("dark/button.png"))));
        resources.put(LIGHT, List.of(resource(id, imported("light/button.png")))); return resources;
    }

    static void reload(Map<ResourceLocation, List<Resource>> resources) {
        ResourceManager manager = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class<?>[]{ResourceManager.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getResourceStack" -> resources.getOrDefault(args[0], List.of());
                    case "getResource" -> { List<Resource> stack = resources.getOrDefault(args[0], List.of());
                        yield stack.isEmpty() ? Optional.empty() : Optional.of(stack.getLast()); }
                    case "getNamespaces" -> Set.of("mekanism_magic");
                    case "listPacks" -> resources.values().stream().flatMap(List::stream).map(Resource::source).distinct();
                    case "toString" -> "InMemoryGuiResources";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        new MagicGuiStyle().onResourceManagerReload(manager);
    }

    static Resource resource(String source, byte[] data) {
        PackResources pack = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[]{PackResources.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "packId", "toString" -> source;
                    case "knownPackInfo" -> Optional.empty();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "close" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new Resource(pack, () -> new ByteArrayInputStream(data));
    }

    static byte[] imported(String path) throws java.io.IOException {
        return Files.readAllBytes(Path.of("src/main/resources/assets/mekanism_magic/gui_style/ae").resolve(path));
    }
    static ResourceLocation own(String path) { return ResourceLocation.fromNamespaceAndPath("mekanism_magic", path); }
    private static int color(String json, String theme) {
        String value = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject(theme).get("textPrimary").getAsString();
        return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
    }
    static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
