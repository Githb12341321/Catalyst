package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 3D swirling soul star-orbs with fading comet tails around the target.
 */
public class TargetEspSoul extends TargetEspMode {
    private static final Identifier STAR = FileUtil.getImage("particles/star");
    private static final Identifier GLOW = FileUtil.getImage("particles/glow");
    private static final int TAIL_COUNT = 12;

    private float angle = 0f;
    private float prevAngle = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevAngle = angle;
        angle += 11f;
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
        double ty = getTargetY() - camY + currentTarget.getHeight() * 0.5;
        double tz = getTargetZ() - camZ;

        float scale = getInterpolatedSize();
        float radius = (currentTarget.getWidth() * 0.92f + 0.14f) * scale;
        float bobAmp = currentTarget.getHeight() * 0.34f * scale;
        float rot = MathUtil.interpolate(prevAngle, angle);

        RenderUtil.WORLD.startRender(matrices);

        // Pass 1: all GLOW tail nodes
        for (int orb = 0; orb < 3; orb++) {
            float orbOffset = orb * 120f;
            for (int t = TAIL_COUNT - 1; t >= 1; t--) {
                float progress = 1f - (t / (float) TAIL_COUNT);
                double deg = rot + orbOffset - t * 9.5;
                double rad = Math.toRadians(deg);
                double px = tx + Math.cos(rad) * radius;
                double pz = tz + Math.sin(rad) * radius;
                double py = ty + Math.sin(Math.toRadians(deg * 1.5 + orb * 90.0)) * bobAmp;

                int nodeAlpha = (int) (alpha * progress * progress);
                if (nodeAlpha <= 4) continue;

                float nodeSize = (0.10f + 0.16f * progress) * scale;
                drawBillboardQuad(matrices, camera, GLOW, px, py, pz, nodeSize, 0f, resolveColor((int) (orb * 60 + t * 5), nodeAlpha));
            }
        }

        // Pass 2: all STAR heads
        for (int orb = 0; orb < 3; orb++) {
            float orbOffset = orb * 120f;
            double rad = Math.toRadians(rot + orbOffset);
            double px = tx + Math.cos(rad) * radius;
            double pz = tz + Math.sin(rad) * radius;
            double py = ty + Math.sin(Math.toRadians((rot + orbOffset) * 1.5 + orb * 90.0)) * bobAmp;
            drawBillboardQuad(matrices, camera, STAR, px, py, pz, 0.26f * scale, rot * 2f, resolveColor(orb * 60, alpha));
        }

        RenderUtil.WORLD.endRender(matrices);
    }
}
