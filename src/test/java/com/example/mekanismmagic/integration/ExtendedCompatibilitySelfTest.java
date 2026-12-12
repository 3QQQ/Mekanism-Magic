package com.example.mekanismmagic.integration;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Offline metadata/resource-policy checks; actual symbol compatibility is checked separately. */
public final class ExtendedCompatibilitySelfTest {
    private ExtendedCompatibilitySelfTest() { }

    public static void main(String[] args) throws IOException {
        String[][] baselines = {
                {"astralsorcery", "2.0.2"},
                {"goety", "3.2.1"},
                {"malum", "1.8.2"}
        };
        int accepted = 0, rejected = 0;
        for (String[] baseline : baselines) {
            String mod = baseline[0], required = baseline[1];
            check(required.equals(ModCompatibility.verifiedBaselineVersion(mod)), "Wrong compile/test baseline: " + mod);
            ModCompatibility.requireVerifiedContentVersion(mod, required, null);
            ModCompatibility.requireVerifiedContentVersion(mod, required, required);
            for (String actual : new String[]{"0", "9.9.9", "v" + required,
                    required + "-dev", required + ".1", required + " ", " " + required}) {
                ModCompatibility.requireVerifiedContentVersion(mod, required, actual);
                accepted++;
            }
            for (String[] other : baselines) {
                if (other != baseline) {
                    ModCompatibility.requireVerifiedContentVersion(mod, required, other[1]);
                    accepted++;
                }
            }
            for (String actual : new String[]{"", " ", "\t"}) {
                requireInvalidMetadata(mod, required, actual);
                rejected++;
            }
        }
        // The Astral filename contains an extra build suffix; its declared mod version does not.
        // Even an upstream change to that declared label must reach symbol verification.
        ModCompatibility.requireVerifiedContentVersion("astralsorcery", "2.0.2", "2.0.2.51");
        accepted++;
        for (String unknown : new String[]{"", "unknown", "occultism", "astral_sorcery", "malum_extra"}) {
            try {
                ModCompatibility.verifiedBaselineVersion(unknown);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains(unknown), "Unknown-mod error lost the actual identity");
                continue;
            }
            throw new AssertionError("Unknown integration accepted: " + unknown);
        }
        System.out.println("Extended compatibility metadata policy passed: 3 compile baselines, 3 absences, "
                + accepted + " independent labels, " + rejected + " malformed labels and 5 unknown integrations");
        verifyRuntimeWiring();
        verifyResourceGates();
    }

    /** A permissive metadata policy must not turn into unconditional ABI acceptance or lost registrations. */
    private static void verifyRuntimeWiring() throws IOException {
        Path classes = Path.of("build/classes/java/main/com/example/mekanismmagic/integration");
        Map<String, Set<String>> compatibility = methodCalls(classes.resolve("ModCompatibility.class"));
        String root = "com/example/mekanismmagic/integration/";
        String metadataOwner = root + "ModCompatibility.";
        String actualVerifier = root + "IntegrationAbiVerifier.requireCompatible";
        check(compatibility.getOrDefault("verifiedIntegrationEnabled", Set.of()).contains(metadataOwner + "requireCompatibleAbi"),
                "Extended installed targets lost their actual ABI gate");
        check(compatibility.getOrDefault("forbiddenArcanusIntegrationEnabled", Set.of()).contains(metadataOwner + "requireCompatibleAbi"),
                "Forbidden installed target lost its actual ABI gate");
        check(compatibility.getOrDefault("requireCompatibleAbi", Set.of()).contains(actualVerifier),
                "Metadata-only acceptance replaced the real class/member ABI check");
        Map<String, Set<String>> malum = methodCalls(classes.resolve("malum/MalumRuntimeCompatibility.class"));
        check(malum.getOrDefault("requireSupportedRuntime", Set.of()).contains(actualVerifier),
                "Malum's required dependency check lost its real ABI gate");
        Map<String, Set<String>> bootstrap = methodCalls(classes.resolve("IntegrationBootstrap.class"));
        check(bootstrap.getOrDefault("registerContent", Set.of()).contains(metadataOwner + "verifiedIntegrationEnabled")
                        && bootstrap.getOrDefault("registerContent", Set.of()).contains(metadataOwner + "requireForbiddenContentVersions")
                        && bootstrap.getOrDefault("registerContent", Set.of()).contains(metadataOwner + "forbiddenArcanusIntegrationEnabled"),
                "Content registration bypasses the dependency/ABI checks");
        check(bootstrap.getOrDefault("optionalModule", Set.of()).contains("java/lang/IllegalStateException.<init>")
                        && !bootstrap.getOrDefault("optionalModule", Set.of()).contains("java/util/Optional.empty"),
                "A failed installed bridge can silently omit saved machine registrations");

        String toml = Files.readString(Path.of("src/main/resources/META-INF/neoforge.mods.toml"), StandardCharsets.UTF_8);
        for (String mod : new String[]{"malum", "goety", "astralsorcery", "forbidden_arcanus", "valhelsia_core"}) {
            int matches = 0;
            for (String block : toml.split("(?m)^\\[\\[dependencies\\.[^\\r\\n]+]]\\s*$")) {
                if (!Pattern.compile("(?m)^modId=\"" + Pattern.quote(mod) + "\"\\s*$").matcher(block).find()) continue;
                matches++;
                check(Pattern.compile("(?m)^type=\"optional\"\\s*$").matcher(block).find()
                                && Pattern.compile("(?m)^versionRange=\"\\[0,\\)\"\\s*$").matcher(block).find(),
                        "A loader-side version whitelist bypasses the actual ABI policy: " + mod);
            }
            check(matches == 1, "Missing/duplicate optional dependency declaration: " + mod);
        }
        System.out.println("Compatibility wiring passed: actual ABI calls, fail-fast saved registrations and five open optional loader ranges");
    }

    private static Map<String, Set<String>> methodCalls(Path file) throws IOException {
        Map<String, Set<String>> result = new HashMap<>();
        new ClassReader(Files.readAllBytes(file)).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                Set<String> calls = result.computeIfAbsent(name, ignored -> new HashSet<>());
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override public void visitMethodInsn(int opcode, String owner, String called, String descriptor, boolean isInterface) {
                        calls.add(owner + "." + called);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return result;
    }

    private static void verifyResourceGates() throws IOException {
        String[][] targets = {
                {"malum", "spirit_infusion_chamber", "runic_inscriber", "spirit_repair_chamber", "spirit_focusing_crucible", "soulbinding_furnace", "unchained_transmuter", "miniature_weeping_well", "spirit_rite_engine", "spirit_collector"},
                {"goety", "cursed_infusion_chamber", "grim_infusion_chamber", "soul_absorption_chamber", "soul_mending_chamber", "witch_brewing_vat", "necrotic_fabricator", "pulverization_actuator", "dark_ritual_matrix"},
                {"astralsorcery", "starlight_condenser", "starlight_infusion_chamber", "dual_fluid_reactor", "starlight_immersion_vat", "illumination_altar_assembler", "resonance_altar_assembler", "luminance_altar_assembler", "radiance_altar_assembler", "focal_transmuter", "focal_combiner", "lumen_generator", "lumen_alchemy_furnace", "lumen_crystallization_chamber", "celestial_crystal_cultivator", "dynamism_gem_cultivator", "item_attunement_station", "starmetal_chiseling_workbench", "tree_beacon_harvester"}
        };
        Path root = Path.of("src/main/resources/data/mekanism_magic");
        int verified = 0;
        for (String[] target : targets) {
            for (int machine = 1; machine < target.length; machine++) {
                String file = target[machine] + ".json";
                check(Files.notExists(root.resolve("recipe").resolve(file)), "Retired recipe restored: " + file);
                Path resource = root.resolve("loot_table/blocks").resolve(file);
                check(Files.isRegularFile(resource), "Missing gated resource: " + resource);
                JsonObject json = JsonParser.parseString(Files.readString(resource, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                var conditions = json.get("neoforge:conditions");
                check(conditions != null && conditions.isJsonArray(),
                        "Missing neoforge:conditions array: " + resource);
                var gates = conditions.getAsJsonArray();
                check(gates.size() == 1 && gates.get(0).isJsonObject(),
                        "Expected one explicit integration gate: " + resource);
                JsonObject gate = gates.get(0).getAsJsonObject();
                check(gate.has("type") && gate.get("type").isJsonPrimitive()
                                && "mekanism_magic:integration_enabled".equals(gate.get("type").getAsString()),
                        "Unknown or obsolete integration condition in " + resource + ": " + gate);
                check(gate.has("mod_id") && gate.get("mod_id").isJsonPrimitive()
                                && target[0].equals(gate.get("mod_id").getAsString()),
                        "Missing or incorrect mod_id for " + resource + "; expected " + target[0] + ": " + gate);
                verified++;
            }
        }
        check(verified == 35, "Expected thirty-five legacy machine loot tables, found " + verified);
        System.out.println("Extended resource conditions passed: 35 gated loot tables, 35 retired recipes absent");
        verifyOptionalMiningTags(targets);
    }

    private static void verifyOptionalMiningTags(String[][] targets) throws IOException {
        int verified = 0;
        for (String name : new String[]{"mineable/pickaxe", "needs_stone_tool"}) {
            Path resource = Path.of("src/main/resources/data/minecraft/tags/block").resolve(name + ".json");
            JsonObject tag = JsonParser.parseString(Files.readString(resource, StandardCharsets.UTF_8)).getAsJsonObject();
            check(tag.has("values") && tag.get("values").isJsonArray(), "Missing block tag values: " + resource);
            for (String[] target : targets) {
                for (int machine = 1; machine < target.length; machine++) {
                    String id = "mekanism_magic:" + target[machine];
                    JsonElement found = null;
                    int occurrences = 0;
                    for (JsonElement entry : tag.getAsJsonArray("values")) {
                        JsonElement identity = entry.isJsonObject() ? entry.getAsJsonObject().get("id") : entry;
                        if (identity != null && identity.isJsonPrimitive() && identity.getAsJsonPrimitive().isString()
                                && id.equals(identity.getAsString())) {
                            found = entry;
                            occurrences++;
                        }
                    }
                    check(occurrences == 1 && isOptionalBlockEntry(found, id),
                            "Optional machine must occur once with boolean required=false, not invalidate the entire tag when absent: "
                                    + resource + " / " + id);
                    // Reject both the original required-string regression and malformed object substitutes.
                    check(!isOptionalBlockEntry(new JsonPrimitive(id), id), "Required string incorrectly accepted: " + id);
                    JsonObject malformed = new JsonObject();
                    malformed.addProperty("id", id);
                    check(!isOptionalBlockEntry(malformed, id), "Missing required field incorrectly accepted: " + id);
                    malformed.addProperty("required", true);
                    check(!isOptionalBlockEntry(malformed, id), "Required object incorrectly accepted: " + id);
                    malformed.addProperty("required", "false");
                    check(!isOptionalBlockEntry(malformed, id), "String false incorrectly accepted as optional: " + id);
                    malformed.addProperty("required", false);
                    check(isOptionalBlockEntry(malformed, id), "Valid optional object rejected: " + id);
                    verified++;
                }
            }
        }
        check(verified == 70, "Expected all thirty-five optional machines in both mining tags");
        System.out.println("Extended mining tags passed: 70 optional entries; required-string/object/malformed regressions rejected");
    }

    private static boolean isOptionalBlockEntry(JsonElement entry, String expectedId) {
        if (entry == null || !entry.isJsonObject()) return false;
        JsonObject object = entry.getAsJsonObject();
        JsonElement id = object.get("id"), required = object.get("required");
        return id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isString() && expectedId.equals(id.getAsString())
                && required != null && required.isJsonPrimitive() && required.getAsJsonPrimitive().isBoolean()
                && !required.getAsBoolean();
    }

    private static void requireInvalidMetadata(String mod, String required, String actual) {
        try {
            ModCompatibility.requireVerifiedContentVersion(mod, required, actual);
        } catch (IllegalStateException expected) {
            String message = expected.getMessage();
            check(message.contains(mod) && message.toLowerCase(java.util.Locale.ROOT).contains("metadata"),
                    "Metadata error must identify the integration and malformed metadata");
            return;
        }
        throw new AssertionError("Blank installed version metadata accepted: " + mod + "=" + actual);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
