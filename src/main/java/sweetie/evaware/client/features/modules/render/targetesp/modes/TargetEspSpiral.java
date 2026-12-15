package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * Dual 3D counter-winding helix ribbons with glowing lead nodes.
 */
public class TargetEspSpiral extends TargetEspMode {
    private static final Identifier GLOW = FileUtil.getImage("particles/glow");
    private static final int STEPS = 36;

    private float spin = 0f;
    private float prevSpin = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevSpin = spin;
        spin += 9f;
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
        float radius = (currentTarget.getWidth() * 0.85f + 0.12f) * scale;
        float height = currentTarget.getHeight();
        float rot = MathUtil.interpolate(prevSpin, spin);

        RenderUtil.WORLD.startRender(matrices);

        // Pass 1: all helix LINES together
        VertexConsumer lines = RenderUtil.WORLD.buffer(EvaLayers.LINES);
        for (int helix = 0; helix < 2; helix++) {
            float phaseOffset = helix * 180f;
            float lastX = 0f, lastY = 0f, lastZ = 0f;
            Color lastCol = null;

            for (int i = 0; i <= STEPS; i++) {
                float t = i / (float) STEPS;
                double rad = Math.toRadians(rot + phaseOffset + t * 540.0);
                float px = (float) (tx + Math.cos(rad) * radius);
                float pz = (float) (tz + Math.sin(rad) * radius);
                float py = (float) (ty + (helix == 0 ? t : (1f - t)) * height);

                int segAlpha = (int) (alpha * Math.sin(t * Math.PI));
                Color col = resolveColor(i * 6 + helix * 90, Math.max(8, segAlpha));

                if (i > 0) {
                    drawLine3D(matrices, lines, lastX, lastY, lastZ, px, py, pz, lastCol, col, 2.0f);
                }
                lastX = px;
                lastY = py;
                lastZ = pz;
                lastCol = col;
            }
        }

        // Pass 2: all TEXTURED lead nodes together
        for (int helix = 0; helix < 2; helix++) {
            float phaseOffset = helix * 180f;
            double headRad = Math.toRadians(rot + phaseOffset + 270.0);
            double hx = tx + Math.cos(headRad) * radius;
            double hz = tz + Math.sin(headRad) * radius;
            double hy = ty + height * 0.5;
            drawBillboardQuad(matrices, camera, GLOW, hx, hy, hz, 0.24f * scale, 0f, resolveColor(helix * 90, alpha));
        }

        RenderUtil.WORLD.endRender(matrices);
    }
}
