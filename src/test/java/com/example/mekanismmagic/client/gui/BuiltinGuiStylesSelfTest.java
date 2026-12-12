package com.example.mekanismmagic.client.gui;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.example.mekanismmagic.config.MagicClientConfig;
import com.example.mekanismmagic.config.MagicClientConfig.GuiStyle;
import net.minecraft.resources.ResourceLocation;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipFile;
import static com.example.mekanismmagic.client.gui.GuiResourcePackSelfTest.require;

/** Native-Mek fidelity and independent style routes, without a Minecraft/GL context. */
public final class BuiltinGuiStylesSelfTest {
    private BuiltinGuiStylesSelfTest() { }
    public static void main(String[] args) throws Exception {
        try {
            for (GuiStyle chosen : GuiStyle.values()) for (boolean auto : new boolean[]{false, true}) for (boolean loaded : new boolean[]{false, true})
                require(MagicGuiStyle.selectedStyle(chosen, auto, loaded) == (auto && loaded ? GuiStyle.AE : chosen), "AE linkage priority changed manual style contract");
            GuiResourcePackSelfTest.reload((String) null);
            for (boolean light : new boolean[]{false, true}) {
                memoryConfig(GuiStyle.MEKANISM, false, light);
                require(MagicGuiStyle.isMekanism() && !MagicGuiStyle.isTerminal() && MagicGuiTheme.isLight(), "Native Mek retained a second dark appearance");
                require(MagicGuiTheme.textPrimary() == 0xFF404040 && MagicGuiTheme.headingText() == 0xFF202020
                                && MagicGuiTheme.textMuted() == 0xFF787878 && MagicGuiTheme.textScreen() == 0xFF3CFE9A, "Native Mek text-role colors differ from original");
                require(MagicGuiTheme.activeButtonText() == 0xFFFFFFFF && MagicGuiTheme.hoveredButtonText() == 0xFFFFFFFF
                                && MagicGuiTheme.inactiveButtonText() == 0xFFA0A0A0 && MagicGuiTheme.buttonTextShadow(), "Native white/shadow button rendering was replaced by custom flat labels");
                for (MagicGuiTheme.MachineStatus status : MagicGuiTheme.MachineStatus.values())
                    require(!List.of(0xFF71F0C4, 0xFFFFB36F, 0xFFF5D982).contains(status.color()), "Native gray retained a dark-only pale status color");
            }
            for (GuiStyle style : List.of(GuiStyle.MAGIC, GuiStyle.AE)) for (boolean light : new boolean[]{false, true}) {
                memoryConfig(style, false, light);
                require(MagicGuiTheme.isLight() == light && !MagicGuiTheme.buttonTextShadow(), "Custom style lost its tone preference or flat labels");
            }
            ResourceLocation button = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/button.png");
            for (boolean light : new boolean[]{false, true}) {
                require(MagicGuiTextures.resolveForStyle(button, GuiStyle.MEKANISM, light).equals(GuiResourcePackSelfTest.own("gui_style/mekanism/button.png")), "Mek relies on globally overridden resources or a second texture variant");
                require(MagicGuiTextures.resolveForStyle(button, GuiStyle.MAGIC, light).equals(GuiResourcePackSelfTest.own("gui_style/magic/" + (light ? "light/" : "dark/") + "button.png")), "Magic ceased to use its independent established skin");
                require(MagicGuiTextures.resolveForStyle(button, GuiStyle.AE, light).equals(GuiResourcePackSelfTest.own("gui_style/ae/" + (light ? "light/" : "dark/") + "button.png")), "AE uses global/legacy pack paths instead of its isolated builtin skin");
            }
            ResourceLocation sourceBar = GuiResourcePackSelfTest.own("textures/gui/source_bar.png");
            for (GuiStyle style : GuiStyle.values()) {
                String path = style == GuiStyle.AE ? "gui_style/ae/source_bar.png" : "gui_style/common/source_bar.png";
                require(MagicGuiTextures.resolveForStyle(sourceBar, style, true).equals(GuiResourcePackSelfTest.own(path)),
                        "A style's source bar leaks an external pack's legacy override");
            }
            require(!MagicGuiTextures.isThemeActive(new Object()) && !MagicGuiTextures.isThemeActive(null), "Unrelated screens entered addon style routing");
            Object ownScreen = Proxy.newProxyInstance(MagicThemedScreen.class.getClassLoader(), new Class<?>[]{MagicThemedScreen.class}, (proxy, method, values) -> null);
            require(MagicGuiTextures.isThemeActive(ownScreen), "A shared addon screen no longer enters style routing");
            for (ResourceLocation original : List.of(ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/widgets.png"),
                    ResourceLocation.fromNamespaceAndPath("ae2", "textures/guis/terminal.png"), ResourceLocation.fromNamespaceAndPath("mekanism", "textures/block/steel_casing.png")))
                for (GuiStyle style : GuiStyle.values()) require(MagicGuiTextures.resolveForStyle(original, style, true).equals(original), "Style escaped GUI namespace scope: " + original);
            originalPixels();
        } finally { MagicClientConfig.SPEC.acceptConfig(null); GuiResourcePackSelfTest.reload((String) null); }
        System.out.println("BuiltinGuiStylesSelfTest: native colors/shadows, single Mek appearance, independent routes and exact source pixels passed");
    }

    private static void originalPixels() throws Exception {
        Path root = Path.of("src/main/resources/assets/mekanism_magic/gui_style");
        var source = mekanism.common.Mekanism.class.getProtectionDomain().getCodeSource();
        try (ZipFile jar = new ZipFile(Path.of(source.getLocation().toURI()).toFile())) {
            int count = 0;
            for (var entry : jar.stream().filter(item -> item.getName().startsWith("assets/mekanism/gui/") && item.getName().endsWith(".png")).toList()) {
                String relative = entry.getName().substring("assets/mekanism/gui/".length());
                try (var stream = jar.getInputStream(entry)) {
                    require(Arrays.equals(stream.readAllBytes(), Files.readAllBytes(root.resolve("mekanism").resolve(relative))), "Original Mek sprite was redrawn/recolored: " + relative);
                }
                count++;
            }
            require(count == 248, "Re-audit native GUI coverage after dependency changes");
        }
        require(sha(GuiResourcePackSelfTest.imported("style.json")).equals("8263afb51a102e843da274b4ea682da39fb85f1585fd8a524913cb78434f6ba7")
                        && sha(GuiResourcePackSelfTest.imported("dark/button.png")).equals("0d18d4b258915bd608e92530a81bf2c08dcb3def77cca8de036f272ae52a98c5")
                        && sha(GuiResourcePackSelfTest.imported("light/button.png")).equals("aea91177238d017fb3883c5861e865f10664aac29d3e84100bfc6d7eb0aba0fb"), "AE source fingerprint changed");
        require(!Files.exists(Path.of("src/main/resources/assets/mekanism/gui/button.png"))
                        && !Files.exists(Path.of("src/main/resources/assets/ae2/textures/guis/terminal.png")), "Builtin style introduced a global Mek/AE override");
    }

    static void memoryConfig(GuiStyle style, boolean autoAe, boolean light) throws Exception {
        CommentedConfig config = CommentedConfig.inMemory();
        config.set("guiStyle", style.name()); config.set("autoAeStyle", autoAe); config.set("guiTheme", light ? "LIGHT" : "DARK");
        MagicClientConfig.SPEC.correct(config);
        var accept = Arrays.stream(MagicClientConfig.SPEC.getClass().getMethods()).filter(method -> method.getName().equals("acceptConfig")).findFirst().orElseThrow();
        var constructor = accept.getParameterTypes()[0].getPermittedSubclasses()[0].getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object[] values = Arrays.stream(constructor.getParameterTypes()).map(type -> CommentedConfig.class.isAssignableFrom(type) ? config : null).toArray();
        accept.invoke(MagicClientConfig.SPEC, constructor.newInstance(values));
        require(MagicClientConfig.guiStyle() == style && MagicClientConfig.autoAeStyle() == autoAe, "In-memory style config did not load");
    }
    private static String sha(byte[] bytes) throws Exception { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)); }
}
