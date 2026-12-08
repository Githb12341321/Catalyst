package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector2f;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.ProjectionUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;
import java.util.Locale;

/**
 * 2D strict tactical reticle + compact HP/distance readout over the target.
 */
public class TargetEspLock2D extends TargetEspMode {
    private float angle = 0f;
    private float prevAngle = 0f;

    @Override
    public void onUpdate() {
        if (currentTarget == null || !canDraw()) return;
        prevAngle = angle;
        angle += 2.2f;
    }

    @Override
    public void onRender2D(Render2DEvent.Render2DEventData event) {
        if (currentTarget == null || !canDraw()) return;
        int alpha = getAlpha();
        if (alpha <= 4) return;

        double centerY = getTargetY() + currentTarget.getHeight() * 0.54;
        Vector2f center = ProjectionUtil.project(getTargetX(), centerY, getTargetZ());
        if (center.x == Float.MAX_VALUE || center.y == Float.MAX_VALUE) return;

        float scale = Math.max(0.6f, getInterpolatedSize());
        float hurt = getHurtFactor();
        float radius = (11f + hurt * 3.5f) * scale;
        float tickLen = 4.5f * scale;
        float thick = 1.2f;

        Color accent = resolveColor(0, alpha);
        Color white = new Color(240, 242, 248, alpha);
        Color dark = new Color(12, 13, 18, (int) (alpha * 0.88f));
        Color border = new Color(40, 44, 58, alpha);

        MatrixStack ms = event.matrixStack();

        // Rotating 4-tick diamond reticle
        float rot = 45f + MathUtil.interpolate(prevAngle, angle);
        ms.push();
        ms.translate(center.x, center.y, 0f);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rot));

        RenderUtil.RECT.draw(ms, -radius - tickLen * 0.5f, -thick * 0.5f, tickLen, thick, 0f, accent);
        RenderUtil.RECT.draw(ms, radius - tickLen * 0.5f, -thick * 0.5f, tickLen, thick, 0f, accent);
        RenderUtil.RECT.draw(ms, -thick * 0.5f, -radius - tickLen * 0.5f, thick, tickLen, 0f, accent);
        RenderUtil.RECT.draw(ms, -thick * 0.5f, radius - tickLen * 0.5f, thick, tickLen, 0f, accent);

        float dot = 2.2f * scale;
        RenderUtil.RECT.draw(ms, -dot * 0.5f, -dot * 0.5f, dot, dot, 0f, white);
        ms.pop();

        // Compact readout tag right below reticle
        float hp = currentTarget.getHealth() + currentTarget.getAbsorptionAmount();
        float dist = mc.player.distanceTo(currentTarget);
        String tag = String.format(Locale.US, "%.1f HP  /  %.1fm", hp, dist);

        float fontSize = 5.8f * MathHelper.clamp(scale, 0.8f, 1.35f);
        float textW = Fonts.SF_MEDIUM.getWidth(tag, fontSize);
        float padX = 4.5f;
        float padY = 2.4f;
        float boxW = textW + padX * 2f;
        float boxH = fontSize + padY * 2f;
        float bx = center.x - boxW * 0.5f;
        float by = center.y + radius + 7f;

        RenderUtil.RECT.draw(ms, bx, by, boxW, boxH, 2.2f, border);
        RenderUtil.RECT.draw(ms, bx + 0.7f, by + 0.7f, boxW - 1.4f, boxH - 1.4f, 1.6f, dark);
        RenderUtil.RECT.draw(ms, bx + 0.7f, by + 0.7f, 1.3f, boxH - 1.4f, 0f, accent);

        Color textCol = ColorUtil.interpolate(UIColors.textColor(alpha), accent, hurt * 0.45f);
        Fonts.SF_MEDIUM.drawText(ms, tag, bx + padX + 0.5f, by + padY, fontSize, textCol);
    }
}
