package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;

/**
 * Minimal target card: portrait, name, HP value and a themed health ring.
 *
 * The gauge is one continuous arc that shortens clockwise from twelve o'clock.
 * Colours follow the active theme; the low-health tint and halo use the theme's
 * negative colour.
 */
public class TargetInfoWidget extends Widget {
    private final AnimationUtil showAnimation = new AnimationUtil();
    private float healthAnimation = 0f;
    private float trailAnimation = 0f;
    private LivingEntity target;

    public TargetInfoWidget() {
        super(138f, 44f);
        setEnabled(true);
    }

    @Override
    public String getName() {
        return "Target info";
    }

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        MatrixStack matrixStack = event.matrixStack();

        showAnimation.update();
        LivingEntity current = resolveTarget();
        if (current != null) target = current;
        showAnimation.run(current != null ? 1.0 : 0.0, getDuration(), getEasing());

        float anim = (float) showAnimation.getValue();
        if (anim <= 0.02f || target == null || mc.player == null) return;

        float maxHp = Math.max(1f, target.getMaxHealth());
        float hp = MathHelper.clamp(target.getHealth(), 0f, maxHp);
        float hpRatio = hp / maxHp;

        healthAnimation = MathHelper.clamp(MathUtil.interpolate(healthAnimation, hpRatio, 0.28f), 0f, 1f);
        trailAnimation = MathHelper.clamp(MathUtil.interpolate(trailAnimation, Math.max(hpRatio, trailAnimation - 0.008f), 0.12f), 0f, 1f);

        int alpha = MathHelper.clamp((int) (anim * 255f), 0, 255);
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float width = scaled(138f);
        float height = scaled(44f);
        float pad = scaled(5.5f);
        float round = scaled(6.5f);
        float portrait = scaled(32f);

        Color accent = accentColor(alpha);

        // Low-HP warning halo.
        if (healthAnimation < 0.3f && target.isAlive()) {
            float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 170.0));
            RenderUtil.RECT.draw(matrixStack, x - scaled(2f), y - scaled(2f),
                    width + scaled(4f), height + scaled(4f), round + scaled(2f),
                    ColorUtil.setAlpha(UIColors.negativeColor(), (int) (alpha * 0.10f * pulse)));
        }

        // Floating shadow.
        RenderUtil.RECT.draw(matrixStack, x - scaled(1.1f), y + scaled(1.5f),
                width + scaled(2.2f), height + scaled(2.2f), round + scaled(1.6f),
                new Color(0, 0, 0, (int) (alpha * 0.30f)));

        Color border = ColorUtil.setAlpha(ColorUtil.lerp(UIColors.blur(), accent, 0.42f),
                (int) (alpha * 0.70f));
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, round, border);

        Color top = UIColors.tintedSurface(accent, 0.14f, (int) (alpha * 0.94f));
        Color bottom = UIColors.tintedSurface(accent, 0.02f, (int) (alpha * 0.96f));
        RenderUtil.GRADIENT_RECT.draw(matrixStack, x + scaled(0.7f), y + scaled(0.7f),
                width - scaled(1.4f), height - scaled(1.4f), Math.max(0f, round - scaled(0.5f)),
                top, top, bottom, bottom);

        // Portrait.
        float portraitY = y + (height - portrait) * 0.5f;
        RenderUtil.RECT.draw(matrixStack, x + pad - scaled(1.5f), portraitY - scaled(1.5f),
                portrait + scaled(3f), portrait + scaled(3f), scaled(6.4f),
                ColorUtil.setAlpha(accent, (int) (alpha * 0.14f)));
        RenderUtil.RECT.draw(matrixStack, x + pad - scaled(0.7f), portraitY - scaled(0.7f),
                portrait + scaled(1.4f), portrait + scaled(1.4f), scaled(4.8f),
                ColorUtil.setAlpha(accent, alpha));
        RenderUtil.RECT.draw(matrixStack, x + pad, portraitY, portrait, portrait, scaled(4.2f),
                new Color(10, 12, 18, alpha));

        float headSize = portrait - scaled(4.4f);
        float headX = x + pad + scaled(2.2f);
        float headY = portraitY + scaled(2.2f);
        if (target instanceof PlayerEntity player) {
            RenderUtil.TEXTURE_RECT.drawHead(matrixStack, player, headX, headY, headSize, headSize,
                    scaled(1f), scaled(2f), ColorUtil.setAlpha(Color.WHITE, alpha));
        } else {
            RenderUtil.RECT.draw(matrixStack, headX, headY, headSize, headSize, scaled(1.6f),
                    ColorUtil.setAlpha(new Color(20, 22, 30), alpha));
            float qSize = headSize * 0.62f;
            getSemiBoldFont().drawCenteredText(matrixStack, "?", headX + headSize / 2f,
                    headY + headSize / 2f - qSize / 2f, qSize, UIColors.textColor(alpha));
        }

        float contentX = x + pad + portrait + scaled(6f);
        float ringRadius = scaled(11f);
        float ringThickness = scaled(2.4f);
        float ringCX = x + width - pad - ringRadius - scaled(0.5f);
        float ringCY = y + height * 0.5f;
        float contentRight = ringCX - ringRadius - scaled(5f);

        drawGauge(matrixStack, ringCX, ringCY, ringRadius, ringThickness, alpha);

        String pctText = Math.round(healthAnimation * 100f) + "%";
        float pctSize = scaled(4.6f);
        getSemiBoldFont().drawCenteredText(matrixStack, pctText, ringCX,
                ringCY - pctSize * 0.5f, pctSize, UIColors.textColor((int) (alpha * 0.88f)));

        // Name.
        float nameSize = scaled(7f);
        float nameY = y + scaled(6.5f);
        float nameMaxW = Math.max(scaled(16f), contentRight - contentX);
        ScissorUtil.start(matrixStack, contentX, y, nameMaxW, scaled(13f));
        getSemiBoldFont().drawText(matrixStack, target.getName().getString(), contentX, nameY,
                nameSize, UIColors.textColor(alpha));
        ScissorUtil.stop(matrixStack);

        // HP readout.
        String hpText = formatHp(healthAnimation * maxHp);
        float hpSize = scaled(7.4f);
        float hpY = y + scaled(20f);
        getSemiBoldFont().drawText(matrixStack, hpText, contentX, hpY, hpSize,
                ColorUtil.setAlpha(accent, alpha));
        float hpTextW = getSemiBoldFont().getWidth(hpText, hpSize);
        getMediumFont().drawText(matrixStack, "HP", contentX + hpTextW + scaled(2.2f),
                hpY + scaled(3.2f), scaled(4.4f), UIColors.inactiveTextColor(alpha));

        float abs = target.getAbsorptionAmount();
        if (abs > 0.05f) {
            String absText = "+" + formatHp(abs);
            getSemiBoldFont().drawText(matrixStack, absText, contentX + hpTextW + scaled(10f),
                    hpY + scaled(2.6f), scaled(4.8f), UIColors.middleColor(alpha));
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    /**
     * One continuous ring: dark track, fading trail for the lost sliver, then the
     * live arc on top. No two layers paint the same degrees.
     */
    private void drawGauge(MatrixStack matrixStack, float cx, float cy, float radius, float thickness, int alpha) {
        drawArc(matrixStack, cx, cy, radius, thickness, 0f, 360f,
                new Color(20, 22, 30, (int) (alpha * 0.92f)), alpha, false);

        float healthSweep = healthAnimation * 360f;
        float trailSweep = trailAnimation * 360f;

        if (trailSweep > healthSweep + 0.2f) {
            drawArc(matrixStack, cx, cy, radius, thickness, healthSweep, trailSweep - healthSweep,
                    new Color(232, 237, 250, (int) (alpha * 0.32f)), alpha, false);
        }

        if (healthSweep > 0.2f) {
            drawArc(matrixStack, cx, cy, radius, thickness, 0f, healthSweep,
                    Color.WHITE, alpha, true);
        }
    }

    /**
     * Dense round caps: the step is derived from the cap size, so consecutive dots
     * always overlap and the arc reads as one stroke.
     */
    private void drawArc(MatrixStack matrixStack, float cx, float cy, float radius, float thickness,
                         float startDeg, float sweepDeg, Color color, int alpha, boolean themed) {
        if (sweepDeg <= 0.01f) return;

        float half = thickness * 0.5f;
        float stepDeg = MathHelper.clamp((float) Math.toDegrees(thickness * 0.45f / radius), 0.35f, 6f);
        int count = Math.max(2, (int) Math.ceil(sweepDeg / stepDeg));

        for (int i = 0; i <= count; i++) {
            double angle = Math.toRadians(-90.0 + startDeg + sweepDeg * (i / (float) count));
            float px = cx + (float) Math.cos(angle) * radius - half;
            float py = cy + (float) Math.sin(angle) * radius - half;

            Color drawColor = color;
            if (themed) {
                float frac = (startDeg + sweepDeg * (i / (float) count)) / 360f;
                drawColor = ColorUtil.lerp(UIColors.primary(), UIColors.secondary(), frac);
                drawColor = ColorUtil.setAlpha(drawColor, alpha);
                drawColor = ColorUtil.lerp(drawColor, UIColors.negativeColor(alpha), lowHealthTint());
            }

            RenderUtil.RECT.draw(matrixStack, px, py, thickness, thickness, half, drawColor);
        }
    }

    private float lowHealthTint() {
        if (healthAnimation >= 0.3f) return 0f;
        return MathHelper.clamp(1f - healthAnimation / 0.3f, 0f, 1f) * 0.75f;
    }

    private Color accentColor(int alpha) {
        Color base = ColorUtil.lerp(UIColors.primary(), UIColors.secondary(), 0.5f);
        base = ColorUtil.lerp(base, UIColors.negativeColor(), lowHealthTint());
        return ColorUtil.setAlpha(base, alpha);
    }

    @Override
    public void render(MatrixStack matrixStack) {
    }

    private String formatHp(float value) {
        if (value >= 100f) return String.format("%.0f", value);
        return String.format("%.1f", value);
    }

    private LivingEntity resolveTarget() {
        AuraModule aura = AuraModule.getInstance();
        if (aura.isEnabled() && aura.target != null) {
            return aura.target;
        }
        if (mc.currentScreen instanceof ChatScreen) {
            return mc.player;
        }
        return null;
    }
}
