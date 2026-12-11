package sweetie.evaware.client.ui.widget;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector4f;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.draggable.Draggable;
import sweetie.evaware.api.system.draggable.DraggableManager;
import sweetie.evaware.api.system.interfaces.IRenderer;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Font;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.InterfaceModule;
import sweetie.evaware.client.features.modules.render.MediaPlayerModule;
import sweetie.evaware.client.services.RenderService;

import java.awt.*;

@Getter
@Setter
public abstract class Widget implements QuickImports, IRenderer {
    protected Widget(float x, float y) {
        this.draggable = create(x, y, getName());
    }

    private final Easing easing = Easing.SINE_OUT;
    private final long duration = 120;

    public abstract String getName();
    private final Draggable draggable;
    private boolean enabled;
    private SliderSetting scaleSetting;

    private Draggable create(float x, float y, String name) {
        return DraggableManager.getInstance().create(InterfaceModule.getInstance(), name, x, y);
    }

    public float getWidgetScale() {
        if (scaleSetting != null) {
            return scaleSetting.getValue();
        }
        return draggable != null ? draggable.getScale() : 1.0f;
    }

    public void setWidgetScale(float scale) {
        float clamped = Math.max(0.5f, Math.min(2.0f, Math.round(scale * 20f) / 20f));
        if (draggable != null) {
            draggable.setScale(clamped);
        }
        if (scaleSetting != null && Math.abs(scaleSetting.getValue() - clamped) > 1e-4f) {
            scaleSetting.setValue(clamped);
        }
    }

    public void render(Render2DEvent.Render2DEventData event) {
        render(event.matrixStack());
    }

    public boolean handleClick(double mouseX, double mouseY, int button) {
        return false;
    }

    /**
     * Draws a strict matte-dark card with a crisp 1px border and optional hairline accent rule.
     */
    protected void drawGlassCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha, boolean topAccent) {
        if (alpha <= 2 || width <= 1f || height <= 1f) return;

        float strictRadius = Math.min(radius, height * 0.5f);
        Color surface = ColorUtil.setAlpha(new Color(12, 13, 18), Math.min(242, (int) (alpha * 0.90f)));
        Color border = ColorUtil.setAlpha(new Color(38, 41, 54), (int) (alpha * 0.92f));
        float stroke = Math.max(0.75f, scaled(0.7f));

        RenderUtil.RECT.draw(matrixStack, x, y, width, height, strictRadius, border);
        if (width > stroke * 2f && height > stroke * 2f) {
            RenderUtil.RECT.draw(
                    matrixStack,
                    x + stroke,
                    y + stroke,
                    width - stroke * 2f,
                    height - stroke * 2f,
                    Math.max(0f, strictRadius - stroke * 0.7f),
                    surface
            );
        }

        if (topAccent) {
            Color accent = ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.85f));
            float ruleH = Math.max(1.0f, scaled(1.0f));
            float ruleW = Math.min(width - scaled(8f), Math.max(scaled(14f), width * 0.24f));
            RenderUtil.RECT.draw(matrixStack, x + scaled(4f), y, ruleW, ruleH, 0f, accent);
        }
    }

    protected void drawGlassCard(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, int alpha) {
        if (alpha <= 2 || width <= 1f || height <= 1f) return;
        Color surface = ColorUtil.setAlpha(new Color(12, 13, 18), Math.min(242, (int) (alpha * 0.90f)));
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, radius, surface);
    }

    /**
     * Aurora-glass HUD shell used by every widget except Target info and Watermark.
     * Soft drop shadow, tinted vertical gradient, hairline border and a gradient cap.
     */
    protected void drawHudCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha) {
        drawHudCard(matrixStack, x, y, width, height, radius, alpha, true);
    }

    protected void drawHudCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha, boolean showCap) {
        if (alpha <= 2 || width <= 1.5f || height <= 1.5f) return;

        float r = Math.min(radius, height * 0.5f);
        float stroke = Math.max(0.7f, scaled(0.72f));

        // Soft drop shadow keeps the card floating over the world.
        RenderUtil.RECT.draw(matrixStack, x - scaled(1.1f), y + scaled(1.6f), width + scaled(2.2f), height + scaled(2.2f),
                r + scaled(1.8f), new Color(0, 0, 0, (int) (alpha * 0.24f)));

        Color border = ColorUtil.setAlpha(ColorUtil.lerp(new Color(58, 63, 84), UIColors.primary(), 0.24f),
                (int) (alpha * 0.62f));
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, r, border);

        if (width > stroke * 2f && height > stroke * 2f) {
            Color top = ColorUtil.setAlpha(ColorUtil.lerp(new Color(21, 23, 33), UIColors.primary(), 0.10f),
                    Math.min(246, (int) (alpha * 0.94f)));
            Color bottom = ColorUtil.setAlpha(new Color(9, 10, 15), Math.min(248, (int) (alpha * 0.96f)));
            RenderUtil.GRADIENT_RECT.draw(matrixStack, x + stroke, y + stroke, width - stroke * 2f, height - stroke * 2f,
                    Math.max(0f, r - stroke * 0.7f), top, top, bottom, bottom);
        }

        // Gradient cap: the signature of the new HUD language.
        if (showCap) {
            float capH = Math.max(0.9f, scaled(1.05f));
            float capInset = Math.min(r * 0.85f, width * 0.18f);
            if (width > capInset * 2f + 2f) {
                RenderUtil.GRADIENT_RECT.draw(matrixStack, x + capInset, y, width - capInset * 2f, capH,
                        capH * 0.5f, UIColors.primary(alpha), UIColors.secondary(alpha),
                        UIColors.primary(alpha), UIColors.secondary(alpha));
            }
        }
    }

    protected void drawHudDivider(MatrixStack matrixStack, float x, float y, float width, int alpha) {
        if (width <= 1f || alpha <= 2) return;
        float h = Math.max(0.7f, scaled(0.72f));
        Color a = ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.38f));
        Color b = ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.07f));
        RenderUtil.GRADIENT_RECT.draw(matrixStack, x, y, width, h, 0f, a, b, a, b);
    }

    protected void drawHudChip(MatrixStack matrixStack, float x, float y, float width, float height, float radius,
                               String text, float fontSize, Color textColor, Color fill, Color border) {
        if (width <= 1f || height <= 1f) return;
        if (border != null && border.getAlpha() > 2) {
            RenderUtil.RECT.draw(matrixStack, x, y, width, height, radius, border);
            float inset = Math.max(0.6f, scaled(0.65f));
            RenderUtil.RECT.draw(matrixStack, x + inset, y + inset, width - inset * 2f, height - inset * 2f,
                    Math.max(0f, radius - inset * 0.7f), fill);
        } else {
            RenderUtil.RECT.draw(matrixStack, x, y, width, height, radius, fill);
        }
        getSemiBoldFont().drawCenteredText(matrixStack, text, x + width * 0.5f, y + (height - fontSize) * 0.5f,
                fontSize, textColor);
    }

    protected float hudFont(float value) {
        return scaled(value);
    }

    public float scaled(float value) {
        return value * getScale();
    }

    public float getScale() { return RenderService.getInstance().getScale() * getWidgetScale(); }
    public float getGap() { return scaled(3f); }
    public Font getMediumFont() { return Fonts.SF_MEDIUM; }
    public Font getSemiBoldFont() { return Fonts.SF_BOLD; }
}
