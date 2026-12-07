package sweetie.evaware.client.ui.widget;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector4f;
import sweetie.evaware.api.event.events.render.Render2DEvent;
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

    private Draggable create(float x, float y, String name) {
        return DraggableManager.getInstance().create(InterfaceModule.getInstance(), name, x, y);
    }

    public void render(Render2DEvent.Render2DEventData event) {
        render(event.matrixStack());
    }

    public boolean handleClick(double mouseX, double mouseY, int button) {
        return false;
    }

    /**
     * Draws a unified dark-frosted glass card with a subtle theme accent strip and crisp border highlight.
     */
    protected void drawGlassCard(MatrixStack matrixStack, float x, float y, float width, float height, float radius, int alpha, boolean topAccent) {
        if (alpha <= 2 || width <= 1f || height <= 1f) return;
        float beat = MediaPlayerModule.getInstance().isEnabled() && MediaPlayerModule.getInstance().beatPulse.getValue()
                ? MediaService.getInstance().getBeatPulse() : 0f;

        Color glass = UIColors.widgetBlur(alpha);
        RenderUtil.BLUR_RECT.draw(matrixStack, x, y, width, height, radius, glass);

        // Subtle rim glow tinted by current theme gradient
        Color rimA = ColorUtil.setAlpha(UIColors.primary(), (int) ((34 + beat * 48) * (alpha / 255f)));
        Color rimB = ColorUtil.setAlpha(UIColors.secondary(), (int) ((26 + beat * 40) * (alpha / 255f)));
        float borderH = Math.max(1f, scaled(1.1f));
        if (topAccent) {
            float barW = Math.min(width * 0.42f, scaled(32f));
            float barX = x + (width - barW) / 2f;
            RenderUtil.GRADIENT_RECT.draw(matrixStack, barX, y, barW, borderH, borderH * 0.5f, rimA, rimB, rimA, rimB);
        } else {
            RenderUtil.GRADIENT_RECT.draw(matrixStack, x, y + scaled(2.5f), borderH * 1.4f, Math.max(1f, height - scaled(5f)), borderH * 0.7f, rimA, rimA, rimB, rimB);
        }
    }

    protected void drawGlassCard(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, int alpha) {
        if (alpha <= 2 || width <= 1f || height <= 1f) return;
        RenderUtil.BLUR_RECT.draw(matrixStack, x, y, width, height, radius, UIColors.widgetBlur(alpha));
    }

    public float scaled(float value) {
        return RenderService.getInstance().scaled(value);
    }

    public float getScale() { return RenderService.getInstance().getScale(); }
    public float getGap() { return scaled(3f); }
    public Font getMediumFont() { return Fonts.SF_MEDIUM; }
    public Font getSemiBoldFont() { return Fonts.SF_BOLD; }
}
