package sweetie.evaware.client.features.modules.render.targetesp.modes;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspMode;

import java.awt.*;

/**
 * 2D projected bounding corners + vertical health gauge around the target.
 */
public class TargetEspCorners2D extends TargetEspMode {
    @Override
    public void onUpdate() {
    }

    @Override
    public void onRender2D(Render2DEvent.Render2DEventData event) {
        if (currentTarget == null || !canDraw()) return;
        int alpha = getAlpha();
        if (alpha <= 4) return;

        float scale = getInterpolatedSize();
        Box worldBox = getInterpolatedBox(1.06f, 1.03f);
        float[] bounds = projectBoxBounds(worldBox);
        if (bounds == null) return;

        float x1 = bounds[0];
        float y1 = bounds[1];
        float x2 = bounds[2];
        float y2 = bounds[3];
        float w = x2 - x1;
        float h = y2 - y1;
        if (w < 4f || h < 4f) return;

        float cornerLen = MathHelper.clamp(Math.min(w, h) * 0.28f * Math.max(0.5f, scale), 5f, 24f);
        float thickness = MathHelper.clamp(1.3f * Math.max(0.75f, scale), 1.0f, 2.4f);

        Color tl = resolveColor(0, alpha);
        Color tr = resolveColor(60, alpha);
        Color bl = resolveColor(120, alpha);
        Color br = resolveColor(180, alpha);
        Color outline = new Color(10, 11, 15, (int) (alpha * 0.85f));

        MatrixStack ms = event.matrixStack();

        // Top-left
        drawCorner(ms, x1, y1, cornerLen, thickness, true, true, tl, outline);
        // Top-right
        drawCorner(ms, x2, y1, cornerLen, thickness, false, true, tr, outline);
        // Bottom-left
        drawCorner(ms, x1, y2, cornerLen, thickness, true, false, bl, outline);
        // Bottom-right
        drawCorner(ms, x2, y2, cornerLen, thickness, false, false, br, outline);

        // Compact HP bar on the left edge
        float maxHp = Math.max(1f, currentTarget.getMaxHealth());
        float hpRatio = MathHelper.clamp((currentTarget.getHealth() + currentTarget.getAbsorptionAmount()) / maxHp, 0f, 1f);
        float barW = 2.0f;
        float barX = x1 - 4.5f;
        RenderUtil.RECT.draw(ms, barX - 0.6f, y1 - 0.6f, barW + 1.2f, h + 1.2f, 0f, outline);
        float fillH = h * hpRatio;
        Color hpCol = ColorUtil.interpolate(new Color(235, 70, 90, alpha), tl, hpRatio);
        RenderUtil.RECT.draw(ms, barX, y2 - fillH, barW, fillH, 0f, hpCol);
    }

    private void drawCorner(MatrixStack ms, float cx, float cy, float len, float t,
                            boolean left, boolean top, Color color, Color outline) {
        float pad = 0.7f;
        float hx = left ? cx : cx - len;
        float hy = top ? cy : cy - t;
        float vx = left ? cx : cx - t;
        float vy = top ? cy : cy - len;

        RenderUtil.RECT.draw(ms, hx - pad, hy - pad, len + pad * 2f, t + pad * 2f, 0f, outline);
        RenderUtil.RECT.draw(ms, vx - pad, vy - pad, t + pad * 2f, len + pad * 2f, 0f, outline);

        RenderUtil.RECT.draw(ms, hx, hy, len, t, 0f, color);
        RenderUtil.RECT.draw(ms, vx, vy, t, len, 0f, color);
    }
}
