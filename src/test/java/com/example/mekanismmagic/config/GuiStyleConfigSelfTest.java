package com.example.mekanismmagic.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforgespi.language.IModInfo;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/** In-memory client preference checks: no game, disk configuration, or server menu is involved. */
public final class GuiStyleConfigSelfTest {
    private GuiStyleConfigSelfTest() { }

    public static void main(String[] args) throws Exception {
        try {
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MEKANISM
                            && MagicClientConfig.autoAeStyle(),
                    "Unloaded client settings lost native-Mek/automatic-pack defaults");
            // An older client's existing light/dark choice must survive adding
            // the independent style field; nothing rewrites its preference.
            CommentedConfig legacy = CommentedConfig.inMemory();
            legacy.set("guiTheme", "LIGHT");
            legacy.set("animationsEnabled", false);
            legacy.set("forceWorkingAnimations", true);
            AtomicInteger saved = loadInMemory(legacy);
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MEKANISM
                            && MagicClientConfig.isLight() && MagicClientConfig.autoAeStyle(),
                    "Legacy settings migration changed the saved theme or new style defaults");
            assertAnimationPreferences();

            MagicClientConfig.setGuiStyle(MagicClientConfig.GuiStyle.MAGIC);
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MAGIC,
                    "Manual magic selection did not reach the client configuration");
            MagicClientConfig.cycleStyle();
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.AE, "Style cycle skipped AE");
            MagicClientConfig.cycleStyle();
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MEKANISM,
                    "Style cycle failed to wrap to the single native-Mek style");
            MagicClientConfig.cycleStyle();
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MAGIC,
                    "Style cycle failed to return to general magic");
            require(MagicClientConfig.isLight(), "Selecting a style overwrote the saved light/dark preference");

            MagicClientConfig.toggleAutoAeStyle();
            require(!MagicClientConfig.autoAeStyle()
                            && MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MAGIC,
                    "Disabling resource-pack following overwrote the manual style");
            MagicClientConfig.toggleTheme();
            require(!MagicClientConfig.isLight() && !MagicClientConfig.autoAeStyle()
                            && MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MAGIC,
                    "Theme selection changed either the style or pack-following preference");
            MagicClientConfig.toggleAutoAeStyle();
            require(MagicClientConfig.autoAeStyle(), "Resource-pack following did not re-enable");
            assertAnimationPreferences();
            require(saved.get() == 7, "Actual client preference actions stopped saving and firing their config reload events");

            CommentedConfig invalid = CommentedConfig.inMemory();
            invalid.set("guiStyle", "NOT_A_STYLE");
            invalid.set("autoAeStyle", "NOT_A_BOOLEAN");
            invalid.set("guiTheme", "LIGHT");
            loadInMemory(invalid);
            require(MagicClientConfig.guiStyle() == MagicClientConfig.GuiStyle.MEKANISM
                            && MagicClientConfig.autoAeStyle() && MagicClientConfig.isLight(),
                    "Malformed new preferences did not safely recover without erasing the legacy theme");
        } finally {
            MagicClientConfig.SPEC.acceptConfig(null);
        }
        System.out.println("GuiStyleConfigSelfTest: defaults, legacy theme retention, three-style cycle, pack following, independent animations and malformed preferences passed");
    }

    private static void assertAnimationPreferences() {
        require(!MagicClientConfig.animationsEnabled() && MagicClientConfig.forceWorkingAnimations(),
                "Appearance controls changed unrelated animation preferences");
    }

    /**
     * The real sealed FML LoadedConfig needs its owning ModConfig even when it
     * has no disk path: save() locks that owner and fires Reloading on its bus.
     * Use a real owner/lock/event bus, not a null owner or a save-method bypass.
     */
    public static AtomicInteger loadInMemory(CommentedConfig config) throws Exception {
        MagicClientConfig.SPEC.correct(config);
        var reloadEvents = new AtomicInteger();
        IEventBus bus = BusBuilder.builder().build();
        bus.addListener((ModConfigEvent.Reloading event) -> reloadEvents.incrementAndGet());
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[]{IModInfo.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getModId" -> "mekanism_magic_config_test";
                    case "toString" -> "In-memory client configuration test";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        ModContainer container = new ModContainer(info) {
            @Override public IEventBus getEventBus() { return bus; }
        };
        var ownerConstructor = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class, IConfigSpec.class,
                ModContainer.class, String.class, ReentrantLock.class);
        ownerConstructor.setAccessible(true);
        ModConfig owner = ownerConstructor.newInstance(ModConfig.Type.CLIENT, MagicClientConfig.SPEC, container,
                "mekanism-magic-test-only-client.toml", new ReentrantLock());
        Class<?> implementation = Class.forName("net.neoforged.fml.config.LoadedConfig");
        var constructor = implementation.getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        MagicClientConfig.SPEC.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, owner));
        return reloadEvents;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
