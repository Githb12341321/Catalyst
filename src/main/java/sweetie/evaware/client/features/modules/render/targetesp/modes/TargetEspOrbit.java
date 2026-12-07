package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.MediaPlayerModule;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * Dual tilted orbital halo + beat-reactive neon plasma nodes around target.
 */
public class TargetEspOrbit extends TargetEspMode {
    private static final Identifier GLOW = FileUtil.getImage("particles/glow");
    private static final Identifier RING = FileUtil.getImage("target/rounded_target_esp");

    private float angle = 0f;
    private float prevAngle = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevAngle = angle;
        angle += 10.5f;
    }

    @Override
    public void onRender3D(Render3DEvent.Render3DEventData event) {
        if (currentTarget == null || !canDraw()) return;

        MatrixStack matrices = event.matrixStack();
        Camera camera = mc.gameRenderer.getCamera();
        double camX = camera.getCameraPos().x;
        double camY = camera.getCameraPos().y;
        double camZ = camera.getCameraPos().z;

        double tx = getTargetX() - camX;
        double ty = getTargetY() - camY + currentTarget.getHeight() * 0.52;
        double tz = getTargetZ() - camZ;

        float animAlpha = (float) showAnimation.getValue();
        int alpha = Math.max(0, Math.min(255, (int) (animAlpha * 255f)));
        if (alpha <= 4) return;

        float beat = MediaPlayerModule.getInstance().isEnabled() && MediaPlayerModule.getInstance().beatPulse.getValue()
                ? MediaService.getInstance().getBeatPulse() : 0f;
        float hurt = currentTarget.hurtTime > 0 ? Math.min(1f, currentTarget.hurtTime / 10f) : 0f;

        float baseScale = (float) MathUtil.interpolate(prevSizeAnimation, sizeAnimation.getValue());
        float radius = (currentTarget.getWidth() * 0.95f + 0.12f) * baseScale * (1f + beat * 0.14f);
        float rot = MathUtil.interpolate(prevAngle, angle);

        RenderUtil.WORLD.startRender(matrices);

        // Two tilted counter-rotating neon halo rings around target center
        drawHaloRing(matrices, tx, ty, tz, radius * 1.45f, rot, 68f, 22f, alpha, hurt, 0);
        drawHaloRing(matrices, tx, ty, tz, radius * 1.32f, -rot * 1.25f, -68f, -24f, (int) (alpha * 0.85f), hurt, 90);

        // 4 orbiting energy beads on twin orbits
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(rot * 1.6f + i * 90.0);
            double px = tx + Math.cos(rad) * radius;
            double pz = tz + Math.sin(rad) * radius;
            double py = ty + Math.sin(rad * 1.0 + i * 1.2) * (currentTarget.getHeight() * 0.30 * baseScale);
            float beadSize = (0.16f + beat * 0.05f) * baseScale;

            Color c = ColorUtil.interpolate(UIColors.gradient(i * 60, alpha), new Color(255, 65, 95, alpha), hurt * 0.85f);
            drawBillboardGlow(matrices, camera, px, py, pz, beadSize, c);
        }

        RenderUtil.WORLD.endRender(matrices);
    }

    private void drawHaloRing(MatrixStack matrices, double x, double y, double z, float size,
                              float spinDeg, float tiltX, float tiltZ, int alpha, float hurt, int colorOffset) {
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(tiltX));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(tiltZ));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spinDeg));
        matrices.translate(-size / 2f, -size / 2f, 0f);

        Matrix4f m = matrices.peek().getPositionMatrix();
        Color hurtCol = new Color(255, 65, 95, alpha);
        int c1 = ColorUtil.interpolate(UIColors.primary(alpha), hurtCol, hurt * 0.8f).getRGB();
        int c2 = ColorUtil.interpolate(UIColors.gradient(colorOffset + 60, alpha), hurtCol, hurt * 0.8f).getRGB();

        VertexConsumer buf = RenderUtil.WORLD.textured(RING);
        buf.vertex(m, 0f, size, 0f).texture(0f, 1f).color(c1);
        buf.vertex(m, size, size, 0f).texture(1f, 1f).color(c2);
        buf.vertex(m, size, 0f, 0f).texture(1f, 0f).color(c1);
        buf.vertex(m, 0f, 0f, 0f).texture(0f, 0f).color(c2);
        matrices.pop();
    }

    private void drawBillboardGlow(MatrixStack matrices, Camera camera, double x, double y, double z, float size, Color color) {
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        matrices.translate(-size / 2f, -size / 2f, 0f);

        Matrix4f m = matrices.peek().getPositionMatrix();
        int rgb = color.getRGB();
        VertexConsumer buf = RenderUtil.WORLD.textured(GLOW);
        buf.vertex(m, 0f, size, 0f).texture(0f, 1f).color(rgb);
        buf.vertex(m, size, size, 0f).texture(1f, 1f).color(rgb);
        buf.vertex(m, size, 0f, 0f).texture(1f, 0f).color(rgb);
        buf.vertex(m, 0f, 0f, 0f).texture(0f, 0f).color(rgb);
        matrices.pop();
    }
}
