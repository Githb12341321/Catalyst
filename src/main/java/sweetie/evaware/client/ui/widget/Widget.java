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
    private float defaultAnchorX = Float.NaN;
    private float defaultAnchorY = Float.NaN;
    private boolean layoutInitialized;

    protected void setDefaultAnchor(float x, float y) {
        defaultAnchorX = x;
        defaultAnchorY = y;
    }

    public final void prepareLayout() {
        if (layoutInitialized || mc.getWindow() == null) return;
        layoutInitialized = true;
        // Configured positions take precedence over the initial layout.
        float[] previousDefault = switch (getName()) {
            case "Keybinds" -> new float[]{8f, 155f};
            case "Potions" -> new float[]{8f, 225f};
            case "Staffs" -> new float[]{100f, 100f};
            case "Target info" -> new float[]{138f, 44f};
            case "Armor" -> new float[]{350f, 340f};
            default -> new float[]{draggable.initialXVal, draggable.initialYVal};
        };
        boolean atDefault = draggable.getX() == draggable.initialXVal && draggable.getY() == draggable.initialYVal;
        boolean atPreviousDefault = draggable.getX() == previousDefault[0] && draggable.getY() == previousDefault[1];
        if (!Float.isNaN(defaultAnchorX) && (atDefault || atPreviousDefault)) {
            draggable.setX(mc.getWindow().getScaledWidth() * defaultAnchorX);
            draggable.setY(mc.getWindow().getScaledHeight() * defaultAnchorY);
        }
    }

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

    /** Quiet translucent surface shared by the HUD headers and compact cards. */
    protected void drawHudCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha) {
        drawHudCard(matrixStack, x, y, width, height, radius, alpha, true);
    }

    protected void drawHudCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha, boolean showCap) {
        if (alpha <= 2 || width <= 1.5f || height <= 1.5f) return;
        float r = Math.min(radius, height * 0.5f);
        RenderUtil.RECT.draw(matrixStack, x - scaled(0.6f), y + scaled(0.8f),
                width + scaled(1.2f), height + scaled(1.2f), r + scaled(0.8f),
                new Color(0, 0, 0, (int) (alpha * 0.15f)));
        RenderUtil.GRADIENT_RECT.draw(matrixStack, x, y, width, height, r,
                new Color(19, 22, 34, (int) (alpha * 0.86f)),
                new Color(19, 22, 34, (int) (alpha * 0.86f)),
                new Color(12, 15, 25, (int) (alpha * 0.80f)),
                new Color(12, 15, 25, (int) (alpha * 0.80f)));
    }

    protected Color hudAccent(int alpha) { return new Color(112, 145, 245, Math.max(0, Math.min(255, alpha))); }
    protected Color hudText(int alpha) { return new Color(239, 241, 250, Math.max(0, Math.min(255, alpha))); }

    protected void drawHudHeader(MatrixStack matrices, String title, String icon, float x, float y, float width, int alpha) {
        float height = scaled(12f);
        drawHudCard(matrices, x, y, width, height, scaled(3.8f), alpha, false);
        drawHudIcon(matrices, icon, x + scaled(4f), y + scaled(3.2f), scaled(5.5f), alpha);
        getSemiBoldFont().drawText(matrices, title, x + scaled(13f), y + scaled(3.1f), scaled(5.6f), hudText(alpha));
    }

    protected void drawHudIcon(MatrixStack matrices, String icon, float x, float y, float size, int alpha) {
        Color color = hudAccent(alpha);
        float unit = size / 8f;
        if (icon.equals("potions")) {
            RenderUtil.RECT.draw(matrices, x + unit * 2f, y, unit * 4f, unit, unit * .4f, color);
            RenderUtil.RECT.draw(matrices, x + unit * 3f, y + unit, unit * 2f, unit * 3f, 0f, color);
            RenderUtil.RECT.draw(matrices, x + unit, y + unit * 3f, unit * 6f, unit * 5f, unit * 1.5f, color);
            RenderUtil.RECT.draw(matrices, x + unit * 2f, y + unit * 4f, unit * 4f, unit * 2f, unit, new Color(26, 34, 60, alpha));
        } else if (icon.equals("target")) {
            RenderUtil.RECT.draw(matrices, x, y, size, size, size / 2f, color);
            RenderUtil.RECT.draw(matrices, x + unit, y + unit, size - unit * 2f, size - unit * 2f, size / 2f, new Color(19, 22, 34, alpha));
            RenderUtil.RECT.draw(matrices, x + unit * 3f, y + unit * 3f, unit * 2f, unit * 2f, unit, color);
        } else if (icon.equals("staffs")) {
            RenderUtil.RECT.draw(matrices, x + unit, y, unit * 6f, unit * 6f, unit, color);
            RenderUtil.RECT.draw(matrices, x + unit * 2f, y + unit * 4f, unit * 4f, unit * 4f, unit * 2f, color);
            RenderUtil.RECT.draw(matrices, x + unit * 3f, y + unit * 2f, unit * 2f, unit * 3f, unit, new Color(26, 34, 60, alpha));
        } else {
            RenderUtil.RECT.draw(matrices, x + unit, y, unit * 6f, size, unit * 2f, color);
            RenderUtil.RECT.draw(matrices, x + unit * 3f, y + unit * 2f, unit * 2f, unit * 3f, unit, new Color(26, 34, 60, alpha));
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
