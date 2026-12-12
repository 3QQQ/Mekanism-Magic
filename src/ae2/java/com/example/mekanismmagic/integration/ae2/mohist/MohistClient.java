package com.example.mekanismmagic.integration.ae2.mohist;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

final class MohistClient {
    private static BlockPos projection;

    private MohistClient() { }

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event) -> event.register(MohistContent.MENU.get(), MohistScreen::new));
        bus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(MohistContent.CORE_TILE.get(), MohistCoreRenderer::new));
        NeoForge.EVENT_BUS.addListener(MohistClient::renderProjection);
    }

    static boolean projectionActive(BlockPos target) { return target.equals(projection); }
    static void toggleProjection(BlockPos target) { projection = target.equals(projection) ? null : target; }

    private static void renderProjection(RenderLevelStageEvent event) {
        if (projection == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.blockPosition().distSqr(projection) > 64 * 64
                || !(mc.level.getBlockEntity(projection) instanceof MohistCoreBlockEntity core)) {
            projection = null;
            return;
        }
        var camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffer = mc.renderBuffers().bufferSource();
        var lines = buffer.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (var cell : MohistStructure.cells()) {
            var pos = MohistStructure.worldPos(projection, core.front(), cell);
            var state = mc.level.getBlockState(pos);
            boolean fitted = state.getOptionalValue(MohistBearingBlock.FITTED).orElse(false);
            if (state.is(MohistStructure.blockFor(cell.part())) && !fitted) continue;
            LevelRenderer.renderLineBox(pose, lines, pos.getX() + .04, pos.getY() + .04, pos.getZ() + .04,
                    pos.getX() + .96, pos.getY() + .96, pos.getZ() + .96, .60F, .92F, .76F, .55F);
        }
        for (var socket : MohistStructure.vaultSockets().subList(1, MohistStructure.vaultSockets().size())) {
            var pos = MohistStructure.worldPos(projection, core.front(), socket);
            if (mc.level.getBlockState(pos).is(MohistContent.VAULT_BLOCK.get())) continue;
            LevelRenderer.renderLineBox(pose, lines, pos.getX() + .05, pos.getY() + .05, pos.getZ() + .05,
                    pos.getX() + .95, pos.getY() + .95, pos.getZ() + .95, .96F, .66F, .26F, .8F);
        }
        pose.popPose();
        buffer.endBatch(RenderType.lines());
    }
}
