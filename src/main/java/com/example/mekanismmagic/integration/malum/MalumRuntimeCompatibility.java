package com.example.mekanismmagic.integration.malum;

import net.neoforged.fml.ModList;
import com.example.mekanismmagic.integration.IntegrationAbiVerifier;

/** Compile baselines are documentation; installed dependency symbols are the runtime contract. */
public final class MalumRuntimeCompatibility {
    public static final String MALUM_VERSION = "1.8.2";
    public static final String LODESTONE_VERSION = "1.8.2";

    private MalumRuntimeCompatibility() { }

    public static void requireSupportedRuntime() {
        String malum = version("malum");
        String lodestone = version("lodestone");
        String curios = version("curios");
        if (!supportedVersions(malum, lodestone, curios)) {
            throw new IllegalStateException("Mekanism Magic's Malum machine integration requires installed Malum, "
                    + "Lodestone and Curios with valid version metadata; found malum=" + malum
                    + ", lodestone=" + lodestone + ", curios=" + curios);
        }
        IntegrationAbiVerifier.requireCompatible("malum");
    }

    public static boolean supportedVersions(String malum, String lodestone, String curios) {
        return malum != null && !malum.isBlank() && lodestone != null && !lodestone.isBlank()
                && curios != null && !curios.isBlank();
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(container -> container.getModInfo().getVersion().toString()).orElse(null);
    }
}
