package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 3D vertical scanning halo ring with a translucent ribbon wake.
 */
public class TargetEspRing extends TargetEspMode {
    private static final int SEGMENTS = 48;

    private float phase = 0f;
    private float prevPhase = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevPhase = phase;
        phase += 0.14f;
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

        float interpPhase = MathUtil.interpolate(prevPhase, phase);
        float height = currentTarget.getHeight();
        float sinVal = MathHelper.sin(interpPhase);
        float prevSinVal = MathHelper.sin(interpPhase - 0.55f);

        float ringY = (float) ty + height * (0.5f + 0.48f * sinVal);
        float tailY = (float) ty + height * (0.5f + 0.48f * prevSinVal);
        float radius = (currentTarget.getWidth() * 0.72f + 0.12f) * getInterpolatedSize();

        RenderUtil.WORLD.startRender(matrices);

        // Pass 1: QUADS (never interleave getBuffer(LINES) before finishing QUADS)
        VertexConsumer quads = RenderUtil.WORLD.buffer(EvaLayers.QUADS);
        for (int i = 0; i < SEGMENTS; i++) {
            double a1 = (Math.PI * 2.0 * i) / SEGMENTS;
            double a2 = (Math.PI * 2.0 * (i + 1)) / SEGMENTS;

            float x1 = (float) (tx + Math.cos(a1) * radius);
            float z1 = (float) (tz + Math.sin(a1) * radius);
            float x2 = (float) (tx + Math.cos(a2) * radius);
            float z2 = (float) (tz + Math.sin(a2) * radius);

            Color c1 = resolveColor(i * 4, alpha);
            Color c2 = resolveColor((i + 1) * 4, alpha);
            drawQuad3D(matrices, quads,
                    x1, ringY, z1, ColorUtil.setAlpha(c1, (int) (alpha * 0.42f)),
                    x2, ringY, z2, ColorUtil.setAlpha(c2, (int) (alpha * 0.42f)),
                    x2, tailY, z2, ColorUtil.setAlpha(c2, 0),
                    x1, tailY, z1, ColorUtil.setAlpha(c1, 0));
        }

        // Pass 2: LINES
        VertexConsumer lines = RenderUtil.WORLD.buffer(EvaLayers.LINES);
        for (int i = 0; i < SEGMENTS; i++) {
            double a1 = (Math.PI * 2.0 * i) / SEGMENTS;
            double a2 = (Math.PI * 2.0 * (i + 1)) / SEGMENTS;

            float x1 = (float) (tx + Math.cos(a1) * radius);
            float z1 = (float) (tz + Math.sin(a1) * radius);
            float x2 = (float) (tx + Math.cos(a2) * radius);
            float z2 = (float) (tz + Math.sin(a2) * radius);

            Color c1 = resolveColor(i * 4, alpha);
            Color c2 = resolveColor((i + 1) * 4, alpha);
            drawLine3D(matrices, lines, x1, ringY, z1, x2, ringY, z2, c1, c2, 2.2f);
        }

        RenderUtil.WORLD.endRender(matrices);
    }
}
