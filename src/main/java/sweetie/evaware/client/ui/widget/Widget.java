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

    public float scaled(float value) {
        return value * getScale();
    }

    public float getScale() { return RenderService.getInstance().getScale() * getWidgetScale(); }
    public float getGap() { return scaled(3f); }
    public Font getMediumFont() { return Fonts.SF_MEDIUM; }
    public Font getSemiBoldFont() { return Fonts.SF_BOLD; }
}
