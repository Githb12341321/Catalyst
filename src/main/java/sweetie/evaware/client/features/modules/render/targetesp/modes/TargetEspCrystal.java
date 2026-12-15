package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 3D floating faceted crystals orbiting around and above the target.
 */
public class TargetEspCrystal extends TargetEspMode {
    private float angle = 0f;
    private float prevAngle = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevAngle = angle;
        angle += 6.5f;
    }

    @Override
    public void onRender3D(Render3DEvent.Render3DEventData event) {
        if (currentTarget == null || !canDraw()) return;
        int alpha = getAlpha();
        if (alpha <= 4) return;

        MatrixStack matrices = event.matrixStack();
        Camera camera = mc.gameRenderer.getCamera();
        double camX = camera.getCameraPos().x;
        double camY = camera.getCameraPos().y;
        double camZ = camera.getCameraPos().z;

        double tx = getTargetX() - camX;
        double ty = getTargetY() - camY;
        double tz = getTargetZ() - camZ;

        float scale = getInterpolatedSize();
        float rot = MathUtil.interpolate(prevAngle, angle);
        float radius = (currentTarget.getWidth() * 0.9f + 0.18f) * scale;
        double topBob = Math.sin(Math.toRadians(rot * 2.0)) * 0.08;

        RenderUtil.WORLD.startRender(matrices);

        // Pass 1: all QUADS
        VertexConsumer quads = RenderUtil.WORLD.buffer(EvaLayers.QUADS);
        drawAllCrystals(matrices, quads, null, tx, ty, tz, scale, rot, radius, topBob, alpha);

        // Pass 2: all LINES
        VertexConsumer lines = RenderUtil.WORLD.buffer(EvaLayers.LINES);
        drawAllCrystals(matrices, null, lines, tx, ty, tz, scale, rot, radius, topBob, alpha);

        RenderUtil.WORLD.endRender(matrices);
    }

    private void drawAllCrystals(MatrixStack matrices, VertexConsumer quads, VertexConsumer lines,
                                 double tx, double ty, double tz, float scale, float rot,
                                 float radius, double topBob, int alpha) {
        drawOctahedron(matrices, quads, lines, tx, ty + currentTarget.getHeight() + 0.34 + topBob, tz,
                0.13f * scale, 0.24f * scale, rot * 2.2f, resolveColor(0, alpha), alpha);

        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(rot + i * 90.0);
            double cx = tx + Math.cos(rad) * radius;
            double cz = tz + Math.sin(rad) * radius;
            double cy = ty + currentTarget.getHeight() * 0.55 + Math.sin(Math.toRadians(rot * 2.0 + i * 90.0)) * 0.16;

            drawOctahedron(matrices, quads, lines, cx, cy, cz,
                    0.09f * scale, 0.18f * scale, -rot * 2.5f + i * 45f, resolveColor(i * 45, alpha), alpha);
        }
    }

    private void drawOctahedron(MatrixStack matrices, VertexConsumer quads, VertexConsumer lines,
                                double x, double y, double z, float r, float h, float spinDeg, Color color, int alpha) {
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spinDeg));

        Color fillTop = ColorUtil.setAlpha(color, (int) (alpha * 0.32f));
        Color fillBot = ColorUtil.setAlpha(color, (int) (alpha * 0.18f));
        Color edge = ColorUtil.setAlpha(color, (int) (alpha * 0.92f));

        float[][] corners = {
                { r, 0f, 0f },
                { 0f, 0f, r },
                { -r, 0f, 0f },
                { 0f, 0f, -r }
        };

        for (int i = 0; i < 4; i++) {
            float[] a = corners[i];
            float[] b = corners[(i + 1) & 3];

            if (quads != null) {
                drawQuad3D(matrices, quads, 0f, h, 0f, fillTop, a[0], 0f, a[2], fillBot, b[0], 0f, b[2], fillBot, 0f, h, 0f, fillTop);
                drawQuad3D(matrices, quads, 0f, -h, 0f, fillBot, b[0], 0f, b[2], fillBot, a[0], 0f, a[2], fillBot, 0f, -h, 0f, fillBot);
            }
            if (lines != null) {
                drawLine3D(matrices, lines, 0f, h, 0f, a[0], 0f, a[2], edge, edge, 1.4f);
                drawLine3D(matrices, lines, 0f, -h, 0f, a[0], 0f, a[2], edge, edge, 1.4f);
                drawLine3D(matrices, lines, a[0], 0f, a[2], b[0], 0f, b[2], edge, edge, 1.4f);
            }
        }

        matrices.pop();
    }
}
