package sweetie.evaware.client.ui.widget;

import lombok.Getter;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.InterfaceModule;
import sweetie.evaware.client.services.RenderService;
import sweetie.evaware.client.ui.widget.overlay.WatermarkWidget;

import java.awt.*;
import java.util.Locale;

/**
 * Compact context menu opened on right-click over any HUD widget in ChatScreen to adjust its individual scale.
 */
public class WidgetScaleMenu implements QuickImports {
    private static final float MIN_SCALE = 0.5f;
    private static final float MAX_SCALE = 2.0f;
    private static final float STEP = 0.05f;

    private static final String[] QUICK_LABELS = { "-", "0.75x", "1.0x", "1.25x", "+" };
    private static final float[] QUICK_VALUES = { -STEP, 0.75f, 1.0f, 1.25f, STEP };

    @Getter private Widget activeWidget;
    private float anchorX;
    private float anchorY;
    private float menuX;
    private float menuY;
    private float menuW;
    private float menuH;

    private float resetX, resetY, resetW, resetH;
    private float trackX, trackY, trackW, trackH;
    private final float[][] quickRects = new float[QUICK_LABELS.length][4];
    private final float[][] statRects = new float[WatermarkWidget.StatElement.values().length][4];

    private boolean draggingSlider;
    private final AnimationUtil openAnim = new AnimationUtil();

    public boolean isOpen() {
        return activeWidget != null;
    }

    public boolean isDraggingSlider() {
        return draggingSlider && isOpen();
    }

    public void open(Widget widget, double mouseX, double mouseY) {
        this.activeWidget = widget;
        this.anchorX = (float) mouseX + 6f;
        this.anchorY = (float) mouseY + 6f;
        this.draggingSlider = false;
        this.openAnim.setValue(0.0);
        recomputeBounds();
    }

    public void close() {
        this.activeWidget = null;
        this.draggingSlider = false;
    }

    private float s(float val) {
        return RenderService.getInstance().scaled(val);
    }

    private void recomputeBounds() {
        menuW = s(126f);
        menuH = activeWidget instanceof WatermarkWidget ? s(116f) : s(68f);

        float screenW = mc.getWindow() != null ? mc.getWindow().getScaledWidth() : 854f;
        float screenH = mc.getWindow() != null ? mc.getWindow().getScaledHeight() : 480f;
        float margin = 4f;

        menuX = MathHelper.clamp(anchorX, margin, Math.max(margin, screenW - menuW - margin));
        menuY = MathHelper.clamp(anchorY, margin, Math.max(margin, screenH - menuH - margin));
    }

    public void render(MatrixStack ms) {
        if (activeWidget == null) return;
        if (!(mc.currentScreen instanceof ChatScreen) || !InterfaceModule.getInstance().isEnabled() || !activeWidget.isEnabled()) {
            close();
            return;
        }

        openAnim.update();
        openAnim.run(1.0, 140, Easing.EXPO_OUT);
        float anim = MathHelper.clamp((float) openAnim.getValue(), 0.05f, 1f);
        int alpha = MathHelper.clamp((int) (anim * 255f), 0, 255);

        recomputeBounds();

        double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
        double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();

        if (draggingSlider) {
            applySliderAt(mouseX);
        }

        float pad = s(7f);
        float round = s(6f);
        float stroke = Math.max(0.75f, s(0.72f));

        RenderUtil.RECT.draw(ms, menuX - s(1.1f), menuY + s(1.5f), menuW + s(2.2f), menuH + s(2.2f),
                round + s(1.7f), new Color(0, 0, 0, (int) (alpha * 0.24f)));
        Color border = ColorUtil.setAlpha(ColorUtil.lerp(new Color(58, 63, 84), UIColors.primary(), 0.26f),
                (int) (alpha * 0.62f));
        Color surfaceTop = ColorUtil.setAlpha(ColorUtil.lerp(new Color(21, 23, 33), UIColors.primary(), 0.10f),
                Math.min(246, (int) (alpha * 0.94f)));
        Color surfaceBottom = ColorUtil.setAlpha(new Color(9, 10, 15), Math.min(248, (int) (alpha * 0.96f)));
        RenderUtil.RECT.draw(ms, menuX, menuY, menuW, menuH, round, border);
        RenderUtil.GRADIENT_RECT.draw(ms, menuX + stroke, menuY + stroke, menuW - stroke * 2f, menuH - stroke * 2f,
                Math.max(0f, round - stroke * 0.7f), surfaceTop, surfaceTop, surfaceBottom, surfaceBottom);

        // Header: gradient tick, title, reset chip.
        float titleSize = s(7.2f);
        float headerY = menuY + pad;
        float barW = s(2.2f);
        float barH = s(8f);
        RenderUtil.GRADIENT_RECT.draw(ms, menuX + pad, headerY + (titleSize - barH) * 0.5f + s(1.2f),
                barW, barH, barW * 0.5f, UIColors.primary(alpha), UIColors.secondary(alpha),
                UIColors.primary(alpha), UIColors.secondary(alpha));
        Fonts.SF_BOLD.drawText(ms, activeWidget.getName(), menuX + pad + barW + s(4f), headerY, titleSize, UIColors.textColor(alpha));

        // Reset button
        float resetTextSize = s(6.0f);
        resetW = Fonts.SF_MEDIUM.getWidth("Reset", resetTextSize) + s(7f);
        resetH = s(11f);
        resetX = menuX + menuW - pad - resetW;
        resetY = headerY - s(1.4f);
        boolean resetHov = MouseUtil.isHovered(mouseX, mouseY, resetX, resetY, resetW, resetH);
        drawFlatButton(ms, resetX, resetY, resetW, resetH, s(2f), "Reset", resetTextSize, false, resetHov, alpha);

        // Divider
        float divY = menuY + pad + s(13.5f);
        Color divA = ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.34f));
        Color divB = ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.06f));
        RenderUtil.GRADIENT_RECT.draw(ms, menuX + pad, divY, menuW - pad * 2f, Math.max(0.75f, s(0.72f)),
                0f, divA, divB, divA, divB);

        // Scale label + value
        float currentScale = getScaleValue();
        float labelSize = s(6.4f);
        float labelY = divY + s(5f);
        Fonts.SF_MEDIUM.drawText(ms, "Scale", menuX + pad, labelY, labelSize, UIColors.inactiveTextColor(alpha));
        String valText = String.format(Locale.US, "%.2fx", currentScale);
        float valW = Fonts.SF_BOLD.getWidth(valText, labelSize);
        Fonts.SF_BOLD.drawText(ms, valText, menuX + menuW - pad - valW, labelY, labelSize, UIColors.textColor(alpha));

        // Slider track
        trackX = menuX + pad;
        trackW = menuW - pad * 2f;
        trackH = s(4.2f);
        trackY = labelY + labelSize + s(5.5f);
        float trackR = s(1.5f);

        RenderUtil.RECT.draw(ms, trackX, trackY, trackW, trackH, trackR, ColorUtil.setAlpha(new Color(22, 24, 33), alpha));

        float norm = MathHelper.clamp((currentScale - getMin()) / Math.max(0.01f, getMax() - getMin()), 0f, 1f);
        float fillW = Math.max(trackH, trackW * norm);
        RenderUtil.GRADIENT_RECT.draw(ms, trackX, trackY, fillW, trackH, trackR,
                UIColors.primary(alpha), UIColors.secondary(alpha), UIColors.primary(alpha), UIColors.secondary(alpha));

        float knob = s(6.2f);
        float knobX = MathHelper.clamp(trackX + trackW * norm - knob * 0.5f, trackX - knob * 0.5f,
                trackX + trackW - knob * 0.5f);
        float knobY = trackY + (trackH - knob) * 0.5f;
        RenderUtil.RECT.draw(ms, knobX - s(0.5f), knobY - s(0.5f), knob + s(1f), knob + s(1f), (knob + s(1f)) * 0.5f,
                ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.28f)));
        RenderUtil.RECT.draw(ms, knobX, knobY, knob, knob, knob * 0.5f, ColorUtil.setAlpha(Color.WHITE, alpha));

        // Quick preset / step buttons row
        float btnGap = s(2.5f);
        float btnW = (trackW - btnGap * (QUICK_LABELS.length - 1)) / QUICK_LABELS.length;
        float btnH = s(12.5f);
        float btnY = trackY + trackH + s(5.5f);
        float btnTextSize = s(5.9f);

        for (int i = 0; i < QUICK_LABELS.length; i++) {
            float bx = trackX + i * (btnW + btnGap);
            quickRects[i][0] = bx;
            quickRects[i][1] = btnY;
            quickRects[i][2] = btnW;
            quickRects[i][3] = btnH;

            boolean isPreset = i > 0 && i < QUICK_LABELS.length - 1;
            boolean active = isPreset && Math.abs(currentScale - QUICK_VALUES[i]) < 0.01f;
            boolean hovered = MouseUtil.isHovered(mouseX, mouseY, bx, btnY, btnW, btnH);
            drawFlatButton(ms, bx, btnY, btnW, btnH, s(2f), QUICK_LABELS[i], btnTextSize, active, hovered, alpha);
        }

        // Watermark stats toggles (Name, FPS, BPS, XYZ, Ping)
        if (activeWidget instanceof WatermarkWidget wm) {
            float elemDivY = btnY + btnH + s(5.5f);
            RenderUtil.RECT.draw(ms, menuX + s(1f), elemDivY, menuW - s(2f), Math.max(0.75f, s(0.75f)), 0f, border);

            float elemLabelY = elemDivY + s(4.5f);
            Fonts.SF_MEDIUM.drawText(ms, "Elements", trackX, elemLabelY, labelSize, UIColors.inactiveTextColor(alpha));

            WatermarkWidget.StatElement[] elems = WatermarkWidget.StatElement.values();
            float row1Y = elemLabelY + labelSize + s(4f);
            float row2Y = row1Y + btnH + btnGap;
            float w3 = (trackW - btnGap * 2f) / 3f;
            float w2 = (trackW - btnGap) / 2f;

            for (int i = 0; i < elems.length; i++) {
                float ex;
                float ey;
                float ew;
                if (i < 3) {
                    ex = trackX + i * (w3 + btnGap);
                    ey = row1Y;
                    ew = w3;
                } else {
                    ex = trackX + (i - 3) * (w2 + btnGap);
                    ey = row2Y;
                    ew = w2;
                }
                statRects[i][0] = ex;
                statRects[i][1] = ey;
                statRects[i][2] = ew;
                statRects[i][3] = btnH;

                boolean active = wm.isElementEnabled(elems[i]);
                boolean hovered = MouseUtil.isHovered(mouseX, mouseY, ex, ey, ew, btnH);
                drawFlatButton(ms, ex, ey, ew, btnH, s(2f), elems[i].label, btnTextSize, active, hovered, alpha);
            }
        }
    }

    private void drawFlatButton(MatrixStack ms, float x, float y, float w, float h, float r, String label, float fontSize, boolean active, boolean hovered, int alpha) {
        Color accent = UIColors.primary(alpha);
        Color borderColor = active
                ? ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.72f))
                : (hovered ? ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.42f))
                        : ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.07f)));
        Color topColor = active
                ? ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * (hovered ? 0.30f : 0.22f)))
                : ColorUtil.setAlpha(hovered ? new Color(32, 35, 48) : new Color(17, 19, 27), Math.min(248, (int) (alpha * 0.96f)));
        Color bottomColor = active
                ? ColorUtil.setAlpha(UIColors.secondary(), (int) (alpha * (hovered ? 0.26f : 0.18f)))
                : topColor;

        RenderUtil.RECT.draw(ms, x, y, w, h, r, borderColor);
        float inset = s(0.7f);
        RenderUtil.GRADIENT_RECT.draw(ms, x + inset, y + inset, w - inset * 2f, h - inset * 2f,
                Math.max(0f, r - inset * 0.6f), topColor, topColor, bottomColor, bottomColor);
        Color textColor = active ? ColorUtil.setAlpha(Color.WHITE, alpha)
                : (hovered ? ColorUtil.setAlpha(Color.WHITE, alpha) : UIColors.inactiveTextColor(alpha));
        Fonts.SF_SEMIBOLD.drawCenteredText(ms, label, x + w * 0.5f, y + (h - fontSize) * 0.5f, fontSize, textColor);
    }

    public boolean handleClick(double mouseX, double mouseY, int button) {
        if (activeWidget == null) return false;

        boolean inside = MouseUtil.isHovered(mouseX, mouseY, menuX, menuY, menuW, menuH);
        if (!inside) {
            if (button == 0) {
                close();
            }
            return false;
        }

        if (button != 0) {
            return true;
        }

        if (MouseUtil.isHovered(mouseX, mouseY, resetX, resetY, resetW, resetH)) {
            setScaleValue(1.0f);
            return true;
        }

        float hitPadY = s(4f);
        if (MouseUtil.isHovered(mouseX, mouseY, trackX - s(2f), trackY - hitPadY, trackW + s(4f), trackH + hitPadY * 2f)) {
            draggingSlider = true;
            applySliderAt(mouseX);
            return true;
        }

        for (int i = 0; i < QUICK_LABELS.length; i++) {
            if (MouseUtil.isHovered(mouseX, mouseY, quickRects[i][0], quickRects[i][1], quickRects[i][2], quickRects[i][3])) {
                if (i == 0 || i == QUICK_LABELS.length - 1) {
                    setScaleValue(getScaleValue() + QUICK_VALUES[i]);
                } else {
                    setScaleValue(QUICK_VALUES[i]);
                }
                return true;
            }
        }

        if (activeWidget instanceof WatermarkWidget wm) {
            WatermarkWidget.StatElement[] elems = WatermarkWidget.StatElement.values();
            for (int i = 0; i < elems.length; i++) {
                if (MouseUtil.isHovered(mouseX, mouseY, statRects[i][0], statRects[i][1], statRects[i][2], statRects[i][3])) {
                    wm.toggleElement(elems[i]);
                    return true;
                }
            }
        }

        return true;
    }

    public boolean handleRelease(int button) {
        if (button == 0 && draggingSlider) {
            draggingSlider = false;
            return true;
        }
        return false;
    }

    public boolean handleScroll(double mouseX, double mouseY, double vertical) {
        if (activeWidget == null) return false;
        if (MouseUtil.isHovered(mouseX, mouseY, menuX, menuY, menuW, menuH)) {
            setScaleValue(getScaleValue() + (vertical > 0 ? getStep() : -getStep()));
            return true;
        }
        return false;
    }

    private void applySliderAt(double mouseX) {
        float rel = MathHelper.clamp((float) ((mouseX - trackX) / Math.max(1f, trackW)), 0f, 1f);
        float raw = getMin() + rel * (getMax() - getMin());
        setScaleValue(raw);
    }

    private float getMin() {
        SliderSetting setting = activeWidget != null ? activeWidget.getScaleSetting() : null;
        return setting != null ? setting.getMin() : MIN_SCALE;
    }

    private float getMax() {
        SliderSetting setting = activeWidget != null ? activeWidget.getScaleSetting() : null;
        return setting != null ? setting.getMax() : MAX_SCALE;
    }

    private float getStep() {
        SliderSetting setting = activeWidget != null ? activeWidget.getScaleSetting() : null;
        return setting != null ? setting.getStep() : STEP;
    }

    private float getScaleValue() {
        return activeWidget != null ? activeWidget.getWidgetScale() : 1.0f;
    }

    private void setScaleValue(float raw) {
        if (activeWidget == null) return;
        float step = getStep();
        float snapped = Math.round(raw / step) * step;
        float clamped = MathHelper.clamp(snapped, getMin(), getMax());
        float rounded = Math.round(clamped * 100f) / 100f;
        activeWidget.setWidgetScale(rounded);
    }
}
