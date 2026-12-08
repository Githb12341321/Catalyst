package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.SettingComponent;

import java.awt.*;
import java.time.Duration;

public class BooleanComponent extends SettingComponent {
    private final BooleanSetting setting;
    private final AnimationUtil toggleAnimation = new AnimationUtil();

    public BooleanComponent(BooleanSetting setting) {
        this(setting, false);
    }

    public BooleanComponent(BooleanSetting setting, boolean inMenu) {
        super(setting);
        this.setting = setting;
        toggleAnimation.setValue(setting.getValue() ? 1.0 : 0.0);
        setHeight(computeHeight(scaled(80f)));
    }

    @Override
    public float computeHeight(float availableWidth) {
        return ClickGUIModule.getInstance().isCsStyle() ? scaled(15.0f) : scaled(12.5f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean csStyle = ClickGUIModule.getInstance().isCsStyle();
        float h = computeHeight(getWidth());
        setHeight(h);

        toggleAnimation.update();
        toggleAnimation.run(setting.getValue() ? 1.0 : 0.0, 180, Easing.EXPO_OUT);

        MatrixStack ms = RenderUtil.matrices();
        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        float t = (float) toggleAnimation.getValue();
        float fontSize = csStyle ? scaled(6.2f) : scaled(6.0f);
        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), h);
        Color labelCol = ColorUtil.lerp(
                hovered ? UIColors.textColor(fullAlpha) : new Color(204, 208, 222, fullAlpha),
                UIColors.textColor(fullAlpha),
                t
        );

        if (csStyle) {
            float swW = scaled(18.0f);
            float swH = scaled(9.5f);
            float swX = getX() + getWidth() - swW;
            float swY = getY() + (h - swH) * 0.5f;

            Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), getY() + (h - fontSize) * 0.5f,
                    Math.max(10f, swX - getX() - scaled(6f)), fontSize, labelCol, scaled(14f),
                    Duration.ofMillis(2600), Duration.ofMillis(450));

            Color trackOff = new Color(28, 30, 42, fullAlpha);
            Color tr1 = ColorUtil.lerp(trackOff, UIColors.primary(fullAlpha), t);
            Color tr2 = ColorUtil.lerp(trackOff, UIColors.secondary(fullAlpha), t);
            RenderUtil.RECT.draw(ms, swX - 0.5f, swY - 0.5f, swW + 1f, swH + 1f, swH * 0.5f,
                    new Color(255, 255, 255, (int) (fullAlpha * (0.10f + 0.14f * t))));
            RenderUtil.GRADIENT_RECT.draw(ms, swX, swY, swW, swH, swH * 0.5f, tr1, tr2, tr1, tr2);

            float knobD = swH - scaled(2.4f);
            float knobX = swX + scaled(1.2f) + (swW - knobD - scaled(2.4f)) * t;
            float knobY = swY + (swH - knobD) * 0.5f;
            Color onKnob = UIColors.contrastText(ColorUtil.lerp(tr1, tr2, 0.5), fullAlpha);
            Color knobCol = ColorUtil.lerp(new Color(165, 170, 186, fullAlpha), onKnob, t);
            RenderUtil.RECT.draw(ms, knobX, knobY, knobD, knobD, knobD * 0.5f, knobCol);
            return;
        }

        float boxSize = scaled(8.0f);
        float boxX = getX() + getWidth() - boxSize;
        float boxY = getY() + (h - boxSize) * 0.5f;

        Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), getY() + (h - fontSize) * 0.5f,
                Math.max(10f, getWidth() - boxSize - scaled(4f)), fontSize, labelCol, scaled(14f),
                Duration.ofMillis(2600), Duration.ofMillis(450));

        Color offFill = new Color(24, 26, 34, (int) (fullAlpha * 0.92f));
        Color onFill = ColorUtil.setAlpha(ColorUtil.lerp(new Color(88, 92, 108), UIColors.primary(), 0.38f),
                (int) (fullAlpha * 0.96f));
        Color offBorder = new Color(255, 255, 255, (int) (fullAlpha * (hovered ? 0.30f : 0.16f)));
        Color onBorder = ColorUtil.setAlpha(ColorUtil.lerp(new Color(210, 214, 230), UIColors.primary(), 0.45f),
                fullAlpha);

        ClickGuiStyleUtil.drawBorderedBox(ms, boxX, boxY, boxSize, boxSize, scaled(2.1f), 0.7f,
                ColorUtil.lerp(offFill, onFill, t), ColorUtil.lerp(offBorder, onBorder, t));

        if (t > 0.05f) {
            ClickGuiStyleUtil.drawCheckmark(ms, boxX + boxSize * 0.5f, boxY + boxSize * 0.5f, boxSize * 0.62f,
                    new Color(255, 255, 255, (int) (fullAlpha * t)));
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            setting.toggle();
        }
    }

    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
