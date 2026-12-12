package com.example.mekanismmagic.integration.ae2.mohist;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Baked from the V4 preview's formed Blockbench assembly, including its original UVs and materials. */
final class MohistFrameRenderer {
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(
            MekanismMagic.MOD_ID, "models/block/mohist/formed_mesh.bin.gz");
    private static final int FORMAT = 0x4D4F4801;
    private static final int VERTEX_SIZE = 5;
    private static final int QUAD_SIZE = 4 * VERTEX_SIZE + 3;
    private final List<Surface> surfaces;

    MohistFrameRenderer(ResourceManager resources) {
        surfaces = load(resources);
    }

    private static List<Surface> load(ResourceManager resources) {
        try (var input = new DataInputStream(new GZIPInputStream(resources.open(MESH)))) {
            if (input.readInt() != FORMAT) throw new IOException("Unrecognized Mohist model format");
            int count = input.readInt();
            if (count <= 0 || count > 24) throw new IOException("Invalid Mohist material count: " + count);
            List<Surface> parts = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String file = input.readUTF();
                if (!file.matches("[a-z_]+[.]png")) throw new IOException("Invalid Mohist material: " + file);
                int faces = input.readInt();
                if (faces <= 0 || faces > 12_000) throw new IOException("Invalid Mohist face count: " + faces);
                float[] data = new float[faces * QUAD_SIZE];
                for (int index = 0; index < data.length; index += QUAD_SIZE) {
                    for (int value = 0; value < 4 * VERTEX_SIZE; value++) data[index + value] = input.readFloat();
                    writeNormal(data, index);
                }
                var texture = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "textures/block/mohist/formed/" + file);
                boolean emissive = file.startsWith("screen_") || file.startsWith("crystal_")
                        || file.equals("jade.png") || file.equals("amber.png");
                parts.add(new Surface(texture, data, emissive));
            }
            return List.copyOf(parts);
        } catch (IOException failure) {
            MekanismMagic.LOGGER.error("Could not load the formed Mohist assembly", failure);
            return List.of();
        }
    }

    void render(PoseStack.Pose pose, MultiBufferSource buffers, int light, boolean online) {
        int ambient = LightTexture.pack(Math.max(13, LightTexture.block(light)), LightTexture.sky(light));
        for (var surface : surfaces) {
            var target = buffers.getBuffer(RenderType.entitySolid(surface.texture()));
            int brightness = surface.emissive() ? LightTexture.FULL_BRIGHT : ambient;
            int color = surface.emissive() && !online ? 0xffb9c4bf : 0xffffffff;
            var data = surface.vertices();
            for (int index = 0; index < data.length; index += QUAD_SIZE) {
                int normal = index + 4 * VERTEX_SIZE;
                for (int vertex = index; vertex < normal; vertex += VERTEX_SIZE) {
                    vertex(target, pose, data, vertex, normal, color, brightness);
                }
            }
        }
    }

    private static void writeNormal(float[] data, int i) {
        float ux = data[i + 5] - data[i], uy = data[i + 6] - data[i + 1], uz = data[i + 7] - data[i + 2];
        float vx = data[i + 10] - data[i], vy = data[i + 11] - data[i + 1], vz = data[i + 12] - data[i + 2];
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length == 0) return;
        data[i + 20] = x / length;
        data[i + 21] = y / length;
        data[i + 22] = z / length;
    }

    private static void vertex(VertexConsumer target, PoseStack.Pose pose, float[] data, int i, int normal, int color, int light) {
        target.addVertex(pose, data[i], data[i + 1], data[i + 2]).setColor(color).setUv(data[i + 3], data[i + 4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, data[normal], data[normal + 1], data[normal + 2]);
    }

    private record Surface(ResourceLocation texture, float[] vertices, boolean emissive) { }
}
