package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

public class TargetEspTexture extends TargetEspMode {
    private final String texturePath;
    private float espValue = 1f;
    private float prevEspValue = 0f;
    private float espSpeed = 1f;
    private boolean flip = false;

    public TargetEspTexture() {
        this("target/rounded_target_esp");
    }

    public TargetEspTexture(String texturePath) {
        this.texturePath = texturePath;
    }

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;

        prevEspValue = espValue;
        if (showAnimation.getValue() > 0.8) {
            espValue += espSpeed;
            if (espSpeed > 25) flip = true;
            if (espSpeed < -25) flip = false;
        }

        espSpeed = (float) ((flip ? espSpeed - 0.5f : espSpeed + 0.5f) * showAnimation.getValue());
    }

    @Override
    public void onRender3D(Render3DEvent.Render3DEventData event) {
        if (currentTarget == null || !canDraw()) return;

        var camera = mc.gameRenderer.getCamera();
        double x = getTargetX() - camera.getCameraPos().x;
        double y = getTargetY() - camera.getCameraPos().y;
        double z = getTargetZ() - camera.getCameraPos().z;

        double size = getInterpolatedSize();
        int alpha = getAlpha();
        if (alpha <= 4) return;

        var matrices = new MatrixStack();
        RenderUtil.WORLD.startRender(matrices);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0f));
        matrices.translate(x, y + currentTarget.getHeight() / 2.0, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathUtil.interpolate(prevEspValue, espValue)));
        matrices.translate(-size / 2, -size / 2, -0.01);
        var matrix = matrices.peek().getPositionMatrix();

        Color c1 = resolveColor(0, alpha);
        Color c2 = resolveColor(90, alpha);

        var buffer = RenderUtil.WORLD.textured(FileUtil.getImage(texturePath));
        buffer.vertex(matrix, 0f, (float) size, 0f).texture(0f, 1f).color(c1.getRGB());
        buffer.vertex(matrix, (float) size, (float) size, 0f).texture(1f, 1f).color(c2.getRGB());
        buffer.vertex(matrix, (float) size, 0f, 0f).texture(1f, 0f).color(c1.getRGB());
        buffer.vertex(matrix, 0f, 0f, 0f).texture(0f, 0f).color(c2.getRGB());

        RenderUtil.WORLD.endRender(matrices);
    }
}
