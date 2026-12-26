package com.hollowparry.client;

import com.hollowparry.HollowParryMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Renders crisp Hollow Knight-style white cross-slash bursts, expanding rings, telegraph glints,
 * and subtle impact edge flash overlays.
 */
@EventBusSubscriber(modid = HollowParryMod.MOD_ID, value = Dist.CLIENT)
public final class ParryClashRenderer {
    private static final List<ClashVfx> ACTIVE_VFX = new CopyOnWriteArrayList<>();

    private ParryClashRenderer() {
    }

    public static void spawnClashEffect(Vec3 pos, int hitstopMs, boolean isPogo) {
        long now = Util.getMillis();
        long duration = Math.max(240L, hitstopMs + 90L);
        float baseRoll = (float) ((now % 360L) * 0.25 + 22.5);
        ACTIVE_VFX.add(new ClashVfx(pos, now, duration, false, isPogo, baseRoll));
    }

    public static void spawnTelegraphGlint(Vec3 pos) {
        long now = Util.getMillis();
        ACTIVE_VFX.add(new ClashVfx(pos, now, 180L, true, false, 45.0F));
    }

    public static void clear() {
        ACTIVE_VFX.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE_VFX.isEmpty()) {
            return;
        }

        long now = Util.getMillis();
        PoseStack poseStack = event.getPoseStack();
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Iterator<ClashVfx> it = ACTIVE_VFX.iterator();
        while (it.hasNext()) {
            ClashVfx vfx = it.next();
            long elapsed = now - vfx.startMs;
            if (elapsed < 0L || elapsed >= vfx.durationMs) {
                ACTIVE_VFX.remove(vfx);
                continue;
            }
            float progress = (float) elapsed / (float) vfx.durationMs;
            renderBillboardSlash(poseStack, camera, camPos, vfx, progress);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        float flash = ClientHitstopState.getFlashProgress();
        if (flash <= 0.005F) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int alpha = Math.min(85, Math.round(flash * 75.0F));
        if (alpha <= 0) {
            return;
        }
        int color = (alpha << 24) | 0x00F4FAFF;
        // Subtle crisp white impact border & light wash
        graphics.fill(0, 0, width, height, ((alpha / 3) << 24) | 0x00FFFFFF);
        int border = Math.max(4, Math.min(width, height) / 28);
        graphics.fill(0, 0, width, border, color);
        graphics.fill(0, height - border, width, height, color);
        graphics.fill(0, border, border, height - border, color);
        graphics.fill(width - border, border, width, height - border, color);
    }

    private static void renderBillboardSlash(
            PoseStack poseStack,
            Camera camera,
            Vec3 camPos,
            ClashVfx vfx,
            float progress
    ) {
        poseStack.pushPose();
        poseStack.translate(vfx.pos.x - camPos.x, vfx.pos.y - camPos.y, vfx.pos.z - camPos.z);
        poseStack.mulPose(camera.rotation());
        poseStack.mulPose(Axis.ZP.rotationDegrees(vfx.rollDegrees));

        Matrix4f matrix = poseStack.last().pose();
        float alpha = (1.0F - progress) * (1.0F - progress * 0.35F);

        if (vfx.isTelegraph) {
            // Crisp small white glint star when a mob enters its parry window
            float scale = 0.25F + (float) Math.sin(progress * Math.PI) * 0.42F;
            drawDiamondSpike(matrix, scale, scale * 0.14F, 1.0F, 0.98F, 0.92F, alpha * 0.85F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            drawDiamondSpike(poseStack.last().pose(), scale * 0.85F, scale * 0.12F, 1.0F, 0.98F, 0.92F, alpha * 0.85F);
        } else {
            // Iconic Hollow Knight white X-slash clash burst + bright core + expanding shock ring
            float expand = 0.35F + (float) Math.sqrt(progress) * (vfx.isPogo ? 1.45F : 1.25F);
            float thickness = Math.max(0.03F, (1.0F - progress) * 0.16F);

            // Primary diagonal blade flare
            drawDiamondSpike(matrix, expand, thickness, 1.0F, 1.0F, 1.0F, alpha);
            // Crossed perpendicular blade flare
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(78.0F));
            drawDiamondSpike(poseStack.last().pose(), expand * 0.92F, thickness * 0.9F, 0.90F, 0.97F, 1.0F, alpha * 0.95F);
            poseStack.popPose();

            // Bright central starburst core
            float coreRadius = (1.0F - progress * 0.7F) * 0.26F;
            drawRing(matrix, 0.0F, coreRadius, 12, 1.0F, 1.0F, 1.0F, alpha);

            // Crisp expanding impact halo ring
            float outerRadius = 0.20F + (float) Math.sqrt(progress) * 0.85F;
            float innerRadius = Math.max(0.0F, outerRadius - Math.max(0.025F, (1.0F - progress) * 0.09F));
            drawRing(matrix, innerRadius, outerRadius, 24, 0.88F, 0.96F, 1.0F, alpha * 0.80F);
        }

        poseStack.popPose();
    }

    private static void drawDiamondSpike(
            Matrix4f matrix,
            float halfLength,
            float halfWidth,
            float r,
            float g,
            float b,
            float a
    ) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        // 4 triangles forming a sharp elongated diamond flare
        // Top-right quadrant
        buffer.addVertex(matrix, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a);
        buffer.addVertex(matrix, halfLength, 0.0F, 0.0F).setColor(r, g, b, 0.0F);
        buffer.addVertex(matrix, 0.0F, halfWidth, 0.0F).setColor(r, g, b, a * 0.55F);

        // Bottom-right quadrant
        buffer.addVertex(matrix, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a);
        buffer.addVertex(matrix, 0.0F, -halfWidth, 0.0F).setColor(r, g, b, a * 0.55F);
        buffer.addVertex(matrix, halfLength, 0.0F, 0.0F).setColor(r, g, b, 0.0F);

        // Top-left quadrant
        buffer.addVertex(matrix, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a);
        buffer.addVertex(matrix, 0.0F, halfWidth, 0.0F).setColor(r, g, b, a * 0.55F);
        buffer.addVertex(matrix, -halfLength, 0.0F, 0.0F).setColor(r, g, b, 0.0F);

        // Bottom-left quadrant
        buffer.addVertex(matrix, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a);
        buffer.addVertex(matrix, -halfLength, 0.0F, 0.0F).setColor(r, g, b, 0.0F);
        buffer.addVertex(matrix, 0.0F, -halfWidth, 0.0F).setColor(r, g, b, a * 0.55F);

        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void drawRing(
            Matrix4f matrix,
            float innerRadius,
            float outerRadius,
            int segments,
            float r,
            float g,
            float b,
            float a
    ) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segments; i++) {
            double angle = (i / (double) segments) * Math.PI * 2.0;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            buffer.addVertex(matrix, cos * innerRadius, sin * innerRadius, 0.0F).setColor(r, g, b, a * 0.25F);
            buffer.addVertex(matrix, cos * outerRadius, sin * outerRadius, 0.0F).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private record ClashVfx(
            Vec3 pos,
            long startMs,
            long durationMs,
            boolean isTelegraph,
            boolean isPogo,
            float rollDegrees
    ) {
    }
}
