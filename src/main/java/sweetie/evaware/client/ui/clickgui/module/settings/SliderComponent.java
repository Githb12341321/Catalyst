package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.SettingComponent;

import java.awt.*;
import java.time.Duration;

public class SliderComponent extends SettingComponent {
    private final SliderSetting setting;
    private boolean dragging;
    private float currentWidth;
    private float previewValue;

    private final AnimationUtil dragAnimation = new AnimationUtil();

    public SliderComponent(SliderSetting setting) {
        super(setting);
        this.setting = setting;
        this.previewValue = setting.getValue();
        setHeight(computeHeight(scaled(80f)));
    }

    @Override
    public float computeHeight(float availableWidth) {
        return ClickGUIModule.getInstance().isCsStyle() ? scaled(19.0f) : scaled(17.5f);
    }

    private String formatValue(float val) {
        if (setting.getStep() >= 1.0f && Math.abs(val - Math.rint(val)) < 1e-4) {
            return Long.toString(Math.round(val));
        }
        return String.valueOf(val);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean csStyle = ClickGUIModule.getInstance().isCsStyle();
        float h = computeHeight(getWidth());
        setHeight(h);

        dragAnimation.update();
        dragAnimation.run(dragging ? 1.0 : 0.0, 220, Easing.EXPO_OUT);

        if (dragging) {
            float rel = MathHelper.clamp((float) (mouseX - getX()) / Math.max(1f, getWidth()), 0f, 1f);
            float raw = setting.getMin() + rel * (setting.getMax() - setting.getMin());
            float stepped = Math.round(raw / setting.getStep()) * setting.getStep();
            previewValue = MathUtil.round(MathHelper.clamp(stepped, setting.getMin(), setting.getMax()), setting.getStep());
            setting.setValue(previewValue);
        }

        MatrixStack ms = RenderUtil.matrices();
        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        float displayVal = dragging ? previewValue : setting.getValue();
        String valueText = formatValue(displayVal);
        float labelFont = csStyle ? scaled(6.2f) : scaled(5.9f);
        float valFont = csStyle ? scaled(5.8f) : scaled(5.4f);

        if (csStyle) {
            float valW = Fonts.SF_MEDIUM.getWidth(valueText, valFont);
            Fonts.SF_MEDIUM.drawText(ms, valueText, getX() + getWidth() - valW, getY() + scaled(1.5f),
                    valFont, new Color(195, 200, 216, fullAlpha));
            Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), getY() + scaled(1.2f),
                    Math.max(10f, getWidth() - valW - scaled(6f)), labelFont,
                    UIColors.textColor(fullAlpha), scaled(14f),
                    Duration.ofMillis(2600), Duration.ofMillis(450));
        } else {
            float pillW = Math.max(scaled(12f), Fonts.SF_MEDIUM.getWidth(valueText, valFont) + scaled(5.0f));
            float pillH = scaled(9.2f);
            float pillX = getX() + getWidth() - pillW;
            float pillY = getY() + scaled(0.4f);

            ClickGuiStyleUtil.drawBorderedBox(ms, pillX, pillY, pillW, pillH, scaled(2.4f), 0.6f,
                    new Color(30, 32, 40, (int) (fullAlpha * 0.92f)),
                    new Color(255, 255, 255, (int) (fullAlpha * 0.14f)));
            Fonts.SF_MEDIUM.drawCenteredText(ms, valueText, pillX + pillW / 2f, pillY + (pillH - valFont) / 2f,
                    valFont, new Color(240, 242, 250, fullAlpha));

            Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), pillY + (pillH - labelFont) / 2f,
                    Math.max(10f, pillX - getX() - scaled(4f)), labelFont,
                    new Color(214, 218, 230, fullAlpha), scaled(14f),
                    Duration.ofMillis(2600), Duration.ofMillis(450));
        }

        float trackW = getWidth();
        float trackH = csStyle ? scaled(2.4f) : scaled(2.0f);
        float trackX = getX();
        float trackY = csStyle ? getY() + scaled(13.2f) : getY() + scaled(12.6f);

        float denom = Math.max(1e-6f, setting.getMax() - setting.getMin());
        float progress = MathHelper.clamp((displayVal - setting.getMin()) / denom, 0f, 1f) * trackW;
        if (currentWidth == 0f && progress > 0f && !dragging) {
            currentWidth = progress;
        } else {
            currentWidth = MathUtil.interpolate(currentWidth, progress, 0.25f);
        }

        RenderUtil.RECT.draw(ms, trackX, trackY, trackW, trackH, trackH * 0.5f,
                new Color(40, 42, 54, (int) (fullAlpha * 0.92f)));

        Color fillStart = csStyle
                ? UIColors.primary(fullAlpha)
                : ColorUtil.setAlpha(ColorUtil.lerp(new Color(224, 228, 240), UIColors.primary(), 0.35f), fullAlpha);
        Color fillEnd = csStyle
                ? UIColors.secondary(fullAlpha)
                : ColorUtil.setAlpha(ColorUtil.lerp(new Color(245, 247, 255), UIColors.secondary(), 0.25f), fullAlpha);
        if (currentWidth > 0.5f) {
            RenderUtil.GRADIENT_RECT.draw(ms, trackX, trackY, currentWidth, trackH, trackH * 0.5f,
                    fillStart, fillEnd, fillStart, fillEnd);
        }

        float knobD = (csStyle ? scaled(5.2f) : scaled(4.6f)) + scaled(0.6f) * (float) dragAnimation.getValue();
        float knobX = MathHelper.clamp(trackX + currentWidth - knobD * 0.5f, trackX, trackX + trackW - knobD);
        float knobY = trackY + (trackH - knobD) * 0.5f;
        RenderUtil.RECT.draw(ms, knobX, knobY, knobD, knobD, knobD * 0.5f,
                new Color(252, 253, 255, fullAlpha));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            dragging = true;
            float rel = MathHelper.clamp((float) (mouseX - getX()) / Math.max(1f, getWidth()), 0f, 1f);
            float raw = setting.getMin() + rel * (setting.getMax() - setting.getMin());
            float stepped = Math.round(raw / setting.getStep()) * setting.getStep();
            previewValue = MathUtil.round(MathHelper.clamp(stepped, setting.getMin(), setting.getMax()), setting.getStep());
            setting.setValue(previewValue);
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            setting.setValue(previewValue);
        }
        dragging = false;
    }

    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
}
