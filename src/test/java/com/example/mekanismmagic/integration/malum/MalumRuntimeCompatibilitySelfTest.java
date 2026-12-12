package com.example.mekanismmagic.integration.malum;

/** Pure dependency-presence policy; no game/mod bootstrap and no third-party initialization. */
public final class MalumRuntimeCompatibilitySelfTest {
    private MalumRuntimeCompatibilitySelfTest() { }

    public static void main(String[] args) {
        check(MalumRuntimeCompatibility.supportedVersions("1.8.2", "1.8.2", "9.5.1"), "Compile baseline rejected");
        int accepted = 0;
        // Labels alone neither prove nor disprove binary compatibility. The runtime verifier checks symbols.
        for (String malum : new String[]{"1.8.3", "1.8.2-dev", "2.0.0", "custom-build"}) {
            for (String lodestone : new String[]{"1.8.3", "2.0.0", "custom-build"}) {
                for (String curios : new String[]{"9.5.2", "10.0.0", "8.0.0", "custom-build"}) {
                    check(MalumRuntimeCompatibility.supportedVersions(malum, lodestone, curios),
                            "A dependency label was mistaken for a missing ABI: " + malum + "/" + lodestone + "/" + curios);
                    accepted++;
                }
            }
        }
        for (String missing : new String[]{null, "", " ", "\t"}) {
            check(!MalumRuntimeCompatibility.supportedVersions(missing, "1.8.2", "9.5.1"), "Missing Malum accepted");
            check(!MalumRuntimeCompatibility.supportedVersions("1.8.2", missing, "9.5.1"), "Missing Lodestone accepted");
            check(!MalumRuntimeCompatibility.supportedVersions("1.8.2", "1.8.2", missing), "Missing Curios accepted");
        }
        System.out.println("Malum dependency metadata policy passed: baseline, 12 missing dependencies and "
                + accepted + " independent version labels; actual ABI checks are separate");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
