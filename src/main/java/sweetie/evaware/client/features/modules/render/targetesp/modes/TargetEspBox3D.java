package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 3D animated bounding box around the target with translucent fill and crisp wireframe.
 */
public class TargetEspBox3D extends TargetEspMode {
    @Override
    public void onUpdate() {
    }

    @Override
    public void onRender3D(Render3DEvent.Render3DEventData event) {
        if (currentTarget == null || !canDraw()) return;
        int alpha = getAlpha();
        if (alpha <= 4) return;

        float scale = getInterpolatedSize();
        float hurt = getHurtFactor();
        Box box = getInterpolatedBox(scale * (1f + hurt * 0.08f), 0.5f + 0.5f * Math.min(1f, scale));

        Camera camera = mc.gameRenderer.getCamera();
        double camX = camera.getCameraPos().x;
        double camY = camera.getCameraPos().y;
        double camZ = camera.getCameraPos().z;

        float x1 = (float) (box.minX - camX);
        float y1 = (float) (box.minY - camY);
        float z1 = (float) (box.minZ - camZ);
        float x2 = (float) (box.maxX - camX);
        float y2 = (float) (box.maxY - camY);
        float z2 = (float) (box.maxZ - camZ);

        Color baseTop = resolveColor(0, alpha);
        Color baseBot = resolveColor(90, alpha);
        Color fillTop = ColorUtil.setAlpha(baseTop, (int) (alpha * (0.14f + hurt * 0.16f)));
        Color fillBot = ColorUtil.setAlpha(baseBot, (int) (alpha * (0.10f + hurt * 0.14f)));

        MatrixStack matrices = event.matrixStack();
        RenderUtil.WORLD.startRender(matrices);

        VertexConsumer quads = RenderUtil.WORLD.buffer(EvaLayers.QUADS);
        drawQuad3D(matrices, quads, x1, y1, z1, fillBot, x2, y1, z1, fillBot, x2, y2, z1, fillTop, x1, y2, z1, fillTop);
        drawQuad3D(matrices, quads, x1, y1, z2, fillBot, x2, y1, z2, fillBot, x2, y2, z2, fillTop, x1, y2, z2, fillTop);
        drawQuad3D(matrices, quads, x1, y1, z1, fillBot, x1, y1, z2, fillBot, x1, y2, z2, fillTop, x1, y2, z1, fillTop);
        drawQuad3D(matrices, quads, x2, y1, z1, fillBot, x2, y1, z2, fillBot, x2, y2, z2, fillTop, x2, y2, z1, fillTop);
        drawQuad3D(matrices, quads, x1, y1, z1, fillBot, x1, y1, z2, fillBot, x2, y1, z2, fillBot, x2, y1, z1, fillBot);
        drawQuad3D(matrices, quads, x1, y2, z1, fillTop, x1, y2, z2, fillTop, x2, y2, z2, fillTop, x2, y2, z1, fillTop);

        VertexConsumer lines = RenderUtil.WORLD.buffer(EvaLayers.LINES);
        float lw = 1.8f;
        drawLine3D(matrices, lines, x1, y1, z1, x2, y1, z1, baseBot, baseBot, lw);
        drawLine3D(matrices, lines, x2, y1, z1, x2, y1, z2, baseBot, baseBot, lw);
        drawLine3D(matrices, lines, x2, y1, z2, x1, y1, z2, baseBot, baseBot, lw);
        drawLine3D(matrices, lines, x1, y1, z2, x1, y1, z1, baseBot, baseBot, lw);

        drawLine3D(matrices, lines, x1, y2, z1, x2, y2, z1, baseTop, baseTop, lw);
        drawLine3D(matrices, lines, x2, y2, z1, x2, y2, z2, baseTop, baseTop, lw);
        drawLine3D(matrices, lines, x2, y2, z2, x1, y2, z2, baseTop, baseTop, lw);
        drawLine3D(matrices, lines, x1, y2, z2, x1, y2, z1, baseTop, baseTop, lw);

        drawLine3D(matrices, lines, x1, y1, z1, x1, y2, z1, baseBot, baseTop, lw);
        drawLine3D(matrices, lines, x2, y1, z1, x2, y2, z1, baseBot, baseTop, lw);
        drawLine3D(matrices, lines, x1, y1, z2, x1, y2, z2, baseBot, baseTop, lw);
        drawLine3D(matrices, lines, x2, y1, z2, x2, y2, z2, baseBot, baseTop, lw);

        RenderUtil.WORLD.endRender(matrices);
    }
}
