package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector2f;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.ProjectionUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 2D screen-space rotating marker locked onto the target's projected center.
 */
public class TargetEspMarker2D extends TargetEspMode {
    private static final Identifier MARKER_TEX = FileUtil.getImage("target/square_target_esp");

    private float angle = 0f;
    private float prevAngle = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevAngle = angle;
        angle += 4.5f;
    }

    @Override
    public void onRender2D(Render2DEvent.Render2DEventData event) {
        if (currentTarget == null || !canDraw()) return;
        int alpha = getAlpha();
        if (alpha <= 4) return;

        double centerY = getTargetY() + currentTarget.getHeight() * 0.52;
        Vector2f center = ProjectionUtil.project(getTargetX(), centerY, getTargetZ());
        if (center.x == Float.MAX_VALUE || center.y == Float.MAX_VALUE) return;

        float[] bounds = projectBoxBounds(getInterpolatedBox(1f, 1f));
        float refSize = bounds != null ? (bounds[3] - bounds[1]) * 0.55f : 34f;
        float hurtBoost = 1f + getHurtFactor() * 0.18f;
        float drawSize = MathHelper.clamp(refSize, 18f, 68f) * getInterpolatedSize() * hurtBoost;

        float spin = MathUtil.interpolate(prevAngle, angle);
        Color col = resolveColor((int) (spin * 0.5f), alpha);

        MatrixStack ms = event.matrixStack();
        ms.push();
        ms.translate(center.x, center.y, 0f);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin));
        RenderUtil.TEXTURE_RECT.draw(ms, -drawSize * 0.5f, -drawSize * 0.5f, drawSize, drawSize, 0f, col, 0f, 0f, 1f, 1f, MARKER_TEX);
        ms.pop();
    }
}
