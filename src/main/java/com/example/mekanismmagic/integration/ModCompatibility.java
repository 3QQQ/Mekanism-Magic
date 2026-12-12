package com.example.mekanismmagic.integration;

import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.Properties;

/**
 * Single source of truth for optional integration gates.
 *
 * Common Magic and its pipes are available with Mekanism. Native resource
 * adapters and recipes are enabled only when their source mod is present.
 */
public final class ModCompatibility {
    public static final String ASTRAL_SORCERY = "astralsorcery";
    public static final String GOETY = "goety";
    public static final String MALUM = "malum";

    public static boolean astralSorceryIntegrationEnabled() {
        return verifiedIntegrationEnabled(ASTRAL_SORCERY);
    }

    public static boolean goetyIntegrationEnabled() {
        return verifiedIntegrationEnabled(GOETY);
    }

    public static boolean malumIntegrationEnabled() {
        return verifiedIntegrationEnabled(MALUM);
    }

    /** Check actual symbols before linking optional classes; version labels are diagnostic only. */
    public static boolean verifiedIntegrationEnabled(String modId) {
        String required = verifiedBaselineVersion(modId);
        String actual = installedVersion(modId).orElse(null);
        requireVerifiedContentVersion(modId, required, actual);
        if (actual == null) return false;
        requireCompatibleAbi(modId);
        return true;
    }

    public static String verifiedBaselineVersion(String modId) {
        return switch (modId) {
            case ASTRAL_SORCERY -> "2.0.2";
            case GOETY -> "3.2.1";
            case MALUM -> "1.8.2";
            default -> throw new IllegalArgumentException("Unknown verified integration: " + modId);
        };
    }

    public static void requireVerifiedContentVersion(String modId, String required, String actual) {
        if (actual != null && actual.isBlank()) {
            throw new IllegalStateException("Invalid version metadata for " + modId
                    + "; compile/test baseline is " + required + ". Actual API compatibility is checked separately.");
        }
    }

    public static final String OCCULTISM = "occultism";
    public static final String ARS_NOUVEAU = "ars_nouveau";
    public static final String ARS_ENERGISTIQUE = "arseng";
    public static final String NATURES_AURA = "naturesaura";
    public static final String FORBIDDEN_ARCANUS = "forbidden_arcanus";
    public static final String VALHELSIA_CORE = "valhelsia_core";
    public static final String FORBIDDEN_ARCANUS_BRIDGE_VERSION = "2.6.1";
    public static final String VALHELSIA_CORE_BRIDGE_VERSION = "1.1.5";
    public static final String MEKANISM_EXTRAS = "mekanism_extras";
    public static final String MEKMM = "mekmm";
    public static final String MEK_ENERGISTICS = "mekenergistics";
    public static final String MEK_ENERGISTICS_AUTOMATION_VERSION = "3.0.6";
    public static final String ARS_MACHINE_CONTENT_PROPERTY =
            "mekanism_magic.ars_machine_content";
    private static final boolean PACKAGED_ARS_MACHINE_CONTENT =
            packagedArsMachineContent();

    private ModCompatibility() {
    }

    public static boolean occultismLoaded() {
        return loaded(OCCULTISM);
    }

    public static boolean arsNouveauLoaded() {
        return loaded(ARS_NOUVEAU);
    }

    public static boolean naturesAuraLoaded() {
        return loaded(NATURES_AURA);
    }

    public static boolean forbiddenArcanusLoaded() {
        return loaded(FORBIDDEN_ARCANUS);
    }

    /** Must run before loading any F&A implementation class or registering a hook. */
    public static boolean forbiddenArcanusIntegrationEnabled() {
        String forbidden = installedVersion(FORBIDDEN_ARCANUS).orElse(null);
        String core = installedVersion(VALHELSIA_CORE).orElse(null);
        requireForbiddenContentVersions(forbidden, core);
        if (forbidden == null) return false;
        requireCompatibleAbi(FORBIDDEN_ARCANUS);
        return true;
    }

    /** Metadata-presence check only; this is not a substitute for runtime symbol verification. */
    public static boolean forbiddenArcanusVersionsSupported(String forbidden, String core) {
        return forbidden != null && !forbidden.isBlank() && core != null && !core.isBlank();
    }

    /** Once block IDs exist, silently omitting them on an ABI mismatch can erase saved inventories. */
    public static void requireForbiddenContentVersions(String forbidden, String core) {
        if (forbidden == null || forbiddenArcanusVersionsSupported(forbidden, core)) return;
        throw new IllegalStateException("Forbidden & Arcanus machine content requires installed Forbidden & Arcanus"
                + " and Valhelsia Core with valid version metadata; found " + forbidden + " + "
                + (core == null ? "absent" : core)
                + ". Startup was stopped rather than dropping saved Clibano machine registrations.");
    }

    private static void requireCompatibleAbi(String modId) {
        try {
            IntegrationAbiVerifier.requireCompatible(modId);
        } catch (IllegalStateException incompatible) {
            throw new IllegalStateException("Mekanism Magic could not link " + modId + " "
                    + installedVersion(modId).orElse("absent") + ": " + incompatible.getMessage(), incompatible);
        }
    }

    public static Optional<String> installedVersion(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getVersion().toString());
    }

    /** One shared transport family for any installed resource integration. */
    public static boolean magicPipesEnabled() {
        return true;
    }

    /**
     * Ars Nouveau machine content is packaged by default so its registry IDs
     * remain stable across restarts. An explicit system-property override is
     * retained for isolated compatibility diagnostics only.
     */
    public static boolean arsNouveauMachineContentEnabled() {
        String override = System.getProperty(ARS_MACHINE_CONTENT_PROPERTY);
        boolean enabled = override == null
                ? PACKAGED_ARS_MACHINE_CONTENT
                : Boolean.parseBoolean(override);
        return enabled
                && arsNouveauLoaded();
    }

    public static boolean mekanismExtrasLoaded() {
        return loaded(MEKANISM_EXTRAS);
    }

    public static boolean mekmmLoaded() {
        return loaded(MEKMM);
    }

    /**
     * Returns the installed Mek Energistics version when the optional mod is
     * present. The bridge is compiled against 3.0.6, but older releases are
     * allowed to load and simply keep the ME automation feature disabled.
     */
    public static Optional<String> mekenergisticsVersion() {
        return ModList.get().getModContainerById(MEK_ENERGISTICS)
                .map(container -> container.getModInfo().getVersion().toString());
    }

    public static boolean mekenergisticsAutomationSupported() {
        return mekenergisticsVersion()
                .map(version -> versionAtLeast(version,
                        MEK_ENERGISTICS_AUTOMATION_VERSION))
                .orElse(false);
    }

    public static boolean loaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    private static boolean versionAtLeast(String actual, String required) {
        String[] actualParts = actual.split("[^0-9]+");
        String[] requiredParts = required.split("[^0-9]+");
        int length = Math.max(actualParts.length, requiredParts.length);
        for (int index = 0; index < length; index++) {
            int actualPart = numericPart(actualParts, index);
            int requiredPart = numericPart(requiredParts, index);
            if (actualPart != requiredPart) {
                return actualPart > requiredPart;
            }
        }
        return true;
    }

    private static int numericPart(String[] parts, int index) {
        if (index >= parts.length || parts[index].isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static boolean packagedArsMachineContent() {
        Properties properties = new Properties();
        try (InputStream stream = ModCompatibility.class.getClassLoader()
                .getResourceAsStream(
                        "META-INF/mekanism_magic_features.properties")) {
            if (stream == null) {
                return true;
            }
            properties.load(stream);
            return Boolean.parseBoolean(properties.getProperty(
                    "ars_nouveau_machine_content", "true"));
        } catch (IOException ignored) {
            return true;
        }
    }
}
