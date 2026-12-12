package com.example.mekanismmagic.integration.ae2.mohist;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

final class MohistCoreRenderer implements BlockEntityRenderer<MohistCoreBlockEntity> {
    private static final ResourceLocation TAICHI = asset("taiji");
    private static final ResourceLocation BAGUA = asset("bagua");
    private static final ResourceLocation RING_A = asset("ring_a");
    private static final ResourceLocation RING_B = asset("ring_b");
    private static final ResourceLocation RING_C = asset("ring_c");

    private final MohistFrameRenderer frame;

    MohistCoreRenderer(BlockEntityRendererProvider.Context ignored) {
        frame = new MohistFrameRenderer(net.minecraft.client.Minecraft.getInstance().getResourceManager());
    }

    @Override public boolean shouldRenderOffScreen(MohistCoreBlockEntity core) { return true; }

    @Override public int getViewDistance() { return 96; }

    @Override public AABB getRenderBoundingBox(MohistCoreBlockEntity core) {
        var center = core.getBlockPos().relative(core.front().getOpposite(), 8).above(6);
        return new AABB(center).inflate(11, 9, 11);
    }

    @Override public void render(MohistCoreBlockEntity core, float partialTick, PoseStack poses,
                                 MultiBufferSource buffer, int light, int overlay) {
        if (core.getLevel() == null || !core.getBlockState().getValue(MohistCoreBlock.FORMED)) return;
        boolean online = core.getBlockState().getValue(MohistCoreBlock.ACTIVE);
        float time = core.getLevel().getGameTime() % 72_000L + partialTick;
        poses.pushPose();
        poses.translate(.5, 0, .5);
        poses.mulPose(Axis.YP.rotationDegrees(180 - core.front().toYRot()));
        frame.render(poses.last(), buffer, light, online);

        poses.translate(0, 3.38, 8);
        disc(poses, buffer, RING_A, 2.18F, time * .86F, 19, time * 1.18F, 0xdfffffff);
        disc(poses, buffer, RING_B, 2.12F, -time * 1.04F, -47, 45 - time * 1.28F, 0xdfffffff);
        disc(poses, buffer, RING_C, 2.03F, time * 1.32F, 57, 117 + time * .96F, 0xbfffffff);
        poses.popPose();

        var depth = core.front().getOpposite();
        poses.pushPose();
        poses.translate(.5 + depth.getStepX() * 8, 3.38, .5 + depth.getStepZ() * 8);
        poses.mulPose(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        disc(poses, buffer, BAGUA, 1.37F, -time * .27F, 0, 0, 0xffffffff);
        poses.translate(0, 0, -.005);
        disc(poses, buffer, TAICHI, .77F, time * .47F, 0, 0, 0xffffffff);
        poses.popPose();
    }

    private static void disc(PoseStack poses, MultiBufferSource buffers, ResourceLocation texture,
                             float radius, float spin, float tiltX, float tiltY, int color) {
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(tiltY));
        poses.mulPose(Axis.XP.rotationDegrees(tiltX));
        poses.mulPose(Axis.ZP.rotationDegrees(spin));
        var pose = poses.last();
        var target = buffers.getBuffer(RenderType.entityTranslucentEmissive(texture));
        vertex(target, pose, -radius, radius, 0, 0, color);
        vertex(target, pose, -radius, -radius, 0, 1, color);
        vertex(target, pose, radius, -radius, 1, 1, color);
        vertex(target, pose, radius, radius, 1, 0, color);
        poses.popPose();
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer target, PoseStack.Pose pose,
                               float x, float y, float u, float v, int color) {
        target.addVertex(pose, x, y, 0).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }

    private static ResourceLocation asset(String name) {
        return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "textures/block/mohist/formed/fx_" + name + ".png");
    }
}
