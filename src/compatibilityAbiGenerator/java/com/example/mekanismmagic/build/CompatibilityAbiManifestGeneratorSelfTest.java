package com.example.mekanismmagic.build;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.List;
import java.util.Map;

/** Runs in the build-only source set; synthetic bytecode is inspected, never loaded. */
public final class CompatibilityAbiManifestGeneratorSelfTest {
    private static final String FORBIDDEN = "com/stal111/forbidden_arcanus/Api";
    private static final String MALUM = "com/sammy/malum/Api";
    private static final String GOETY = "com/Polarice3/Goety/Api";
    private static final String ASTRAL = "hellfirepvp/astralsorcery/Api";
    private static final String CURIOS = "top/theillusivec4/curios/api/SyntheticApi";

    private CompatibilityAbiManifestGeneratorSelfTest() { }

    public static void main(String[] args) {
        byte[] crossMod = crossModReferences();
        byte[] support = supportReferences("malum");
        var first = new CompatibilityAbiManifestGenerator(); first.scan(crossMod); first.scan(support); first.scan(externalMalum());
        var second = new CompatibilityAbiManifestGenerator(); second.scan(externalMalum()); second.scan(support); second.scan(crossMod);
        JsonObject manifest = first.manifest(Map.of("forbidden_arcanus", "2.6.1", "valhelsia_core", "1.1.5"));
        check(manifest.toString().equals(second.manifest(Map.of("valhelsia_core", "1.1.5", "forbidden_arcanus", "2.6.1")).toString()),
                "Manifest depends on class traversal or baseline-map ordering");
        check(manifest.get("schemaVersion").getAsInt() == 1, "Unknown ABI schema");
        JsonObject groups = manifest.getAsJsonObject("integrations");
        check(groups.size() == 4, "An optional provider was omitted");
        for (String id : List.of("forbidden_arcanus", "malum", "goety", "astralsorcery")) {
            JsonObject group = groups.getAsJsonObject(id);
            check(group.getAsJsonArray("classes").size() > 0, "Cross-mod class references missing: " + id);
        }
        JsonObject forbidden = groups.getAsJsonObject("forbidden_arcanus");
        check(forbidden.getAsJsonObject("compiledAgainst").get("valhelsia_core").getAsString().equals("1.1.5"), "Baseline metadata lost");
        check(member(forbidden.getAsJsonArray("fields"), FORBIDDEN, "mutable").get("writeExpected").getAsBoolean(), "PUTSTATIC/H_PUTSTATIC write contract lost");
        check(member(forbidden.getAsJsonArray("fields"), FORBIDDEN, "mutable").get("staticExpected").getAsBoolean(), "Static field contract lost");
        check(!member(forbidden.getAsJsonArray("methods"), FORBIDDEN, "process").get("staticExpected").getAsBoolean(), "Instance invocation treated as static");
        check(member(forbidden.getAsJsonArray("methods"), FORBIDDEN, "factory").get("staticExpected").getAsBoolean(), "Bootstrap method handle omitted");
        check(member(groups.getAsJsonObject("goety").getAsJsonArray("methods"), GOETY, "constant").get("staticExpected").getAsBoolean(), "ConstantDynamic bootstrap omitted");
        check(forbidden.getAsJsonArray("classes").asList().stream().map(value -> value.getAsJsonObject()).noneMatch(value ->
                value.get("name").getAsString().endsWith("NotAnActualReference")), "Plain strings were interpreted as dependency linkage");
        JsonObject malum = groups.getAsJsonObject("malum");
        check(malum.getAsJsonArray("classes").asList().stream().map(value -> value.getAsJsonObject()).anyMatch(value ->
                value.get("name").getAsString().equals(MALUM) && value.has("extensibleExpected") && value.get("extensibleExpected").getAsBoolean()),
                "Superclass extensibility contract lost");
        check(named(malum.getAsJsonArray("classes"), MALUM + "$Inner").get("caller").getAsString().contains("malum/"), "Nested generic type lost its outer owner");
        check(named(malum.getAsJsonArray("classes"), CURIOS) != null, "Malum's own support dependency omitted");
        check(malum.getAsJsonArray("classes").asList().stream().map(value -> value.getAsJsonObject()).anyMatch(value ->
                value.get("name").getAsString().equals(MALUM) && value.has("accessRequired") && value.get("accessRequired").getAsBoolean()),
                "Explicit superclass access requirement lost");
        check(!named(malum.getAsJsonArray("classes"), CURIOS).has("accessRequired"), "Descriptor-only types acquired an overstrict explicit-access requirement");
        check(member(malum.getAsJsonArray("methods"), MALUM + "Interface", "consume").get("interfaceOwnerExpected").getAsBoolean(), "INVOKEINTERFACE contract lost");
        check(member(malum.getAsJsonArray("methods"), "com/example/mekanismmagic/integration/malum/SupportProbe", "inherited").get("caller").getAsString().contains("common/"),
                "Inherited external method referenced through an addon subclass was omitted");
        check(member(malum.getAsJsonArray("fields"), "com/example/mekanismmagic/integration/malum/SupportProbe", "inheritedField") != null,
                "Inherited external field referenced through an addon subclass was omitted");

        var unrelated = new CompatibilityAbiManifestGenerator(); unrelated.scan(supportReferences("occultism"));
        check(unrelated.manifest(Map.of()).getAsJsonObject("integrations").getAsJsonObject("malum").getAsJsonArray("classes").isEmpty(),
                "Unrelated Occultism/Curios symbols were made mandatory for Malum");
        var dependency = new CompatibilityAbiManifestGenerator(); dependency.scan(externalClass());
        check(dependency.manifest(Map.of()).getAsJsonObject("integrations").getAsJsonObject("forbidden_arcanus").getAsJsonArray("classes").isEmpty(),
                "The generator scanned and redistributed a third-party class's references");
        var missingParent = new CompatibilityAbiManifestGenerator(); missingParent.scan(missingInheritedDependency());
        boolean missingRejected = false;
        try { missingParent.manifest(Map.of()); }
        catch (IllegalStateException expected) {
            missingRejected = expected.getMessage().contains("Missing compile dependency class bytes")
                    && expected.getMessage().contains(MALUM + "MissingCompileParent");
        }
        check(missingRejected, "Missing compile dependency silently removed inherited API requirements");
        System.out.println("CompatibilityAbiManifestGeneratorSelfTest: four provider groups, cross-mod references, descriptors/generics, field writes, interfaces, indy/handles/constant dynamics, optional support isolation and deterministic output passed");
    }

    private static byte[] crossModReferences() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "com/example/mekanismmagic/integration/common/CrossModProbe", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "typed", "L" + ASTRAL + ";", null, null).visitEnd();
        var method = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "([L" + MALUM + ";)V", null, new String[]{FORBIDDEN + "Exception"});
        method.visitCode();
        method.visitLdcInsn("com/stal111/forbidden_arcanus/NotAnActualReference");
        method.visitInsn(Opcodes.POP);
        method.visitFieldInsn(Opcodes.GETSTATIC, FORBIDDEN, "mutable", "I");
        method.visitFieldInsn(Opcodes.PUTSTATIC, FORBIDDEN, "mutable", "I");
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "com/example/mekanismmagic/integration/malum/SupportProbe", "inherited", "()V", false);
        method.visitFieldInsn(Opcodes.GETFIELD, "com/example/mekanismmagic/integration/malum/SupportProbe", "inheritedField", "I"); method.visitInsn(Opcodes.POP);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, FORBIDDEN, "process", "()V", false);
        method.visitLdcInsn(new Handle(Opcodes.H_PUTSTATIC, FORBIDDEN, "mutable", "I", false)); method.visitInsn(Opcodes.POP);
        Handle bootstrap = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false);
        method.visitInvokeDynamicInsn("run", "()Ljava/lang/Runnable;", bootstrap,
                Type.getMethodType("()V"), new Handle(Opcodes.H_INVOKESTATIC, FORBIDDEN, "factory", "()V", false), Type.getMethodType("()V"));
        method.visitInsn(Opcodes.POP);
        method.visitLdcInsn(new ConstantDynamic("value", "L" + ASTRAL + ";",
                new Handle(Opcodes.H_INVOKESTATIC, GOETY, "constant", "()Ljava/lang/Object;", false), Type.getType("L" + GOETY + ";")));
        method.visitInsn(Opcodes.POP); method.visitInsn(Opcodes.RETURN); method.visitMaxs(4, 2); method.visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }

    private static byte[] supportReferences(String integration) {
        ClassWriter writer = new ClassWriter(0);
        boolean malum = integration.equals("malum");
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "com/example/mekanismmagic/integration/" + integration + "/SupportProbe", null,
                malum ? MALUM : "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "support", "L" + CURIOS + ";", null, null).visitEnd();
        if (malum) {
            writer.visitField(Opcodes.ACC_PRIVATE, "generic", "L" + MALUM + "$Inner;",
                    "L" + MALUM + "<L" + ASTRAL + ";>.Inner;", null).visitEnd();
            var method = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
            method.visitCode(); method.visitMethodInsn(Opcodes.INVOKEINTERFACE, MALUM + "Interface", "consume", "()V", true);
            method.visitInsn(Opcodes.RETURN); method.visitMaxs(1, 1); method.visitEnd();
        }
        writer.visitEnd(); return writer.toByteArray();
    }

    private static byte[] externalClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "thirdparty/NotOurClass", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "unused", "L" + FORBIDDEN + ";", null, null).visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }

    private static byte[] externalMalum() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MALUM, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "inheritedField", "I", null, null).visitEnd();
        var method = writer.visitMethod(Opcodes.ACC_PUBLIC, "inherited", "()V", null, null);
        method.visitCode(); method.visitInsn(Opcodes.RETURN); method.visitMaxs(0, 1); method.visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }

    private static byte[] missingInheritedDependency() {
        ClassWriter writer = new ClassWriter(0);
        String owner = "com/example/mekanismmagic/integration/malum/MissingParentProbe";
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, owner, null, MALUM + "MissingCompileParent", null);
        var method = writer.visitMethod(Opcodes.ACC_PUBLIC, "probe", "()V", null, null);
        method.visitCode(); method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "inheritedMissing", "()V", false);
        method.visitInsn(Opcodes.RETURN); method.visitMaxs(1, 1); method.visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }

    private static JsonObject named(JsonArray values, String name) {
        return values.asList().stream().map(value -> value.getAsJsonObject()).filter(value -> value.get("name").getAsString().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing class requirement: " + name));
    }
    private static JsonObject member(JsonArray values, String owner, String name) {
        return values.asList().stream().map(value -> value.getAsJsonObject()).filter(value -> value.get("owner").getAsString().equals(owner)
                && value.get("name").getAsString().equals(name)).findFirst().orElseThrow(() -> new AssertionError("Missing member: " + owner + "." + name));
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
