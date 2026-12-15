package sweetie.evaware.client.ui.clickgui;

import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.theme.ThemeEditor;

import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Shared visual widgets, panel frames, inline setting chips, and category glyphs used across Panel and CS views.
 */
public final class ClickGuiStyleUtil {
    private static final AnimationUtil STYLE_THUMB_ANIM = new AnimationUtil();

    public record ChipBound(float x, float y, float w, float h, String label) {}

    public static final class SwitcherBounds {
        public float panelX, panelY, panelW, panelH;
        public float csX, csY, csW, csH;
        public float totalW;

        public boolean handleClick(double mouseX, double mouseY, int button) {
            if (button != 0) return false;
            if (MouseUtil.isHovered(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
                ClickGUIModule.getInstance().setStyle(ClickGUIModule.STYLE_PANEL);
                ThemeEditor.getInstance().setOpen(true);
                return true;
            }
            if (MouseUtil.isHovered(mouseX, mouseY, csX, csY, csW, csH)) {
                ClickGUIModule.getInstance().setStyle(ClickGUIModule.STYLE_CS);
                ThemeEditor.getInstance().setOpen(false);
                return true;
            }
            return false;
        }
    }

    private ClickGuiStyleUtil() {}

    public static void drawPanelShell(
            MatrixStack ms,
            float x,
            float y,
            float w,
            float h,
            float round,
            int alpha,
            float borderAlphaMul
    ) {
        float stroke = Math.max(0.7f, 0.9f);

        // Soft shadow keeps panels floating instead of pasted on the world.
        RenderUtil.RECT.draw(ms, x - 1.4f, y + 1.4f, w + 2.8f, h + 2.8f, round + 1.6f,
                new Color(0, 0, 0, (int) (alpha * 0.28f)));

        Color border = ColorUtil.setAlpha(
                ColorUtil.lerp(new Color(58, 63, 84), UIColors.primary(), 0.26f),
                (int) (alpha * Math.max(0.62f, borderAlphaMul * 2.2f)));
        RenderUtil.RECT.draw(ms, x, y, w, h, round, border);

        RenderUtil.BLUR_RECT.draw(ms, x + stroke, y + stroke, Math.max(1f, w - stroke * 2f),
                Math.max(1f, h - stroke * 2f), Math.max(0f, round - stroke * 0.7f), UIColors.blur(alpha));

        Color top = ColorUtil.setAlpha(ColorUtil.lerp(new Color(21, 23, 33), UIColors.primary(), 0.10f),
                (int) (alpha * 0.92f));
        Color bottom = ColorUtil.setAlpha(new Color(9, 10, 15), (int) (alpha * 0.94f));
        RenderUtil.GRADIENT_RECT.draw(ms, x + stroke, y + stroke, Math.max(1f, w - stroke * 2f),
                Math.max(1f, h - stroke * 2f), Math.max(0f, round - stroke * 0.7f),
                top, top, bottom, bottom);

        // Signature aurora cap, same language as the HUD cards.
        float capInset = Math.min(round * 0.85f, w * 0.18f);
        if (w > capInset * 2f + 2f) {
            RenderUtil.GRADIENT_RECT.draw(ms, x + capInset, y, w - capInset * 2f, 1.05f, 0.5f,
                    UIColors.primary(alpha), UIColors.secondary(alpha),
                    UIColors.primary(alpha), UIColors.secondary(alpha));
        }
    }

    public static void drawBorderedBox(
            MatrixStack ms,
            float x,
            float y,
            float w,
            float h,
            float round,
            float borderThickness,
            Color fill,
            Color border
    ) {
        if (border.getAlpha() > 2) {
            RenderUtil.RECT.draw(ms, x, y, w, h, round, border);
            float inset = Math.max(0.5f, borderThickness);
            if (w > inset * 2f && h > inset * 2f) {
                float innerR = Math.max(0f, round - inset * 0.6f);
                if (fill.getAlpha() < 252) {
                    int backAlpha = Math.max(fill.getAlpha(), Math.min(242, border.getAlpha()));
                    RenderUtil.RECT.draw(ms, x + inset, y + inset, w - inset * 2f, h - inset * 2f,
                            innerR, new Color(12, 13, 18, backAlpha));
                }
                RenderUtil.RECT.draw(ms, x + inset, y + inset, w - inset * 2f, h - inset * 2f, innerR, fill);

                // One-pixel glass highlight along the top edge.
                if (w > inset * 2f + 3f && h > inset * 2f + 3f && fill.getAlpha() > 20) {
                    float hlH = Math.min(h * 0.42f, Math.max(1.2f, h * 0.12f));
                    float hlR = Math.min(innerR, hlH * 0.5f);
                    Color hlTop = new Color(255, 255, 255, Math.max(3, (int) (fill.getAlpha() * 0.055f)));
                    Color hlBottom = new Color(255, 255, 255, 0);
                    RenderUtil.GRADIENT_RECT.draw(ms, x + inset, y + inset, w - inset * 2f, hlH, hlR,
                            hlTop, hlTop, hlBottom, hlBottom);
                }
            }
        } else {
            RenderUtil.RECT.draw(ms, x, y, w, h, round, fill);
        }
    }

    public static float measureSwitcherWidth(float scale, float height) {
        float font = height * 0.48f;
        float pad = 5.5f * scale;
        float panelW = Fonts.SF_MEDIUM.getWidth("Panel", font) + pad * 2f;
        float csW = Fonts.SF_MEDIUM.getWidth("CS", font) + pad * 2f;
        return panelW + csW + 4.5f * scale;
    }

    public static void drawStyleSwitcher(
            MatrixStack ms,
            float x,
            float y,
            float height,
            float scale,
            int mouseX,
            int mouseY,
            int alpha,
            SwitcherBounds bounds
    ) {
        float font = height * 0.48f;
        float pad = 5.5f * scale;
        float panelW = Fonts.SF_MEDIUM.getWidth("Panel", font) + pad * 2f;
        float csW = Fonts.SF_MEDIUM.getWidth("CS", font) + pad * 2f;
        drawStyleSwitcherInternal(ms, x, y, height, scale, panelW, csW, font, mouseX, mouseY, alpha, bounds);
    }

    public static void drawStyleSwitcherFullWidth(
            MatrixStack ms,
            float x,
            float y,
            float totalWidth,
            float height,
            float scale,
            int mouseX,
            int mouseY,
            int alpha,
            SwitcherBounds bounds
    ) {
        float gap = 1.5f * scale;
        float innerPad = 1.5f * scale;
        float halfW = Math.max(16f * scale, (totalWidth - innerPad * 2f - gap) * 0.5f);
        float font = Math.min(height * 0.46f, 6.8f * scale);
        drawStyleSwitcherInternal(ms, x, y, height, scale, halfW, halfW, font, mouseX, mouseY, alpha, bounds);
    }

    private static void drawStyleSwitcherInternal(
            MatrixStack ms,
            float x,
            float y,
            float height,
            float scale,
            float panelW,
            float csW,
            float font,
            int mouseX,
            int mouseY,
            int alpha,
            SwitcherBounds bounds
    ) {
        boolean csActive = ClickGUIModule.getInstance().isCsStyle();
        float[] rects = drawSegmentedPillCore(ms, x, y, height, scale, panelW, csW, font,
                "Panel", "CS", csActive, STYLE_THUMB_ANIM, mouseX, mouseY, alpha);
        bounds.panelX = rects[0];
        bounds.panelY = rects[1];
        bounds.panelW = rects[2];
        bounds.panelH = rects[3];
        bounds.csX = rects[4];
        bounds.csY = rects[5];
        bounds.csW = rects[6];
        bounds.csH = rects[7];
        bounds.totalW = rects[8];
    }

    public static void drawSegmentedToggle(
            MatrixStack ms,
            float x,
            float y,
            float totalWidth,
            float height,
            float scale,
            String leftLabel,
            String rightLabel,
            boolean rightActive,
            AnimationUtil anim,
            int mouseX,
            int mouseY,
            int alpha,
            SwitcherBounds outBounds
    ) {
        float gap = 1.5f * scale;
        float innerPad = 1.5f * scale;
        float halfW = Math.max(14f * scale, (totalWidth - innerPad * 2f - gap) * 0.5f);
        float font = Math.min(height * 0.48f, 6.2f * scale);
        float[] rects = drawSegmentedPillCore(ms, x, y, height, scale, halfW, halfW, font,
                leftLabel, rightLabel, rightActive, anim, mouseX, mouseY, alpha);
        outBounds.panelX = rects[0];
        outBounds.panelY = rects[1];
        outBounds.panelW = rects[2];
        outBounds.panelH = rects[3];
        outBounds.csX = rects[4];
        outBounds.csY = rects[5];
        outBounds.csW = rects[6];
        outBounds.csH = rects[7];
        outBounds.totalW = rects[8];
    }

    private static float[] drawSegmentedPillCore(
            MatrixStack ms,
            float x,
            float y,
            float height,
            float scale,
            float leftW,
            float rightW,
            float font,
            String leftLabel,
            String rightLabel,
            boolean rightActive,
            AnimationUtil anim,
            int mouseX,
            int mouseY,
            int alpha
    ) {
        anim.update();
        anim.run(rightActive ? 1.0 : 0.0, 240, Easing.EXPO_OUT);
        float t = (float) anim.getValue();

        float gap = 1.5f * scale;
        float innerPad = 1.5f * scale;
        float totalW = leftW + rightW + gap + innerPad * 2f;

        float lx = x + innerPad;
        float ly = y + innerPad;
        float lh = height - innerPad * 2f;
        float rx = lx + leftW + gap;

        Color shellBg = new Color(16, 17, 23, (int) (alpha * 0.90f));
        Color shellBorder = new Color(255, 255, 255, (int) (alpha * 0.14f));
        float shellRound = Math.min(height * 0.36f, 4.5f * scale);
        drawBorderedBox(ms, x, y, totalW, height, shellRound, 0.7f, shellBg, shellBorder);

        float thumbX = lx + (rx - lx) * t;
        float thumbW = leftW + (rightW - leftW) * t;
        Color thumbFill1 = ColorUtil.lerp(new Color(68, 72, 86, alpha), UIColors.primary(alpha), 0.45f);
        Color thumbFill2 = ColorUtil.lerp(new Color(62, 66, 80, alpha), UIColors.secondary(alpha), 0.40f);
        RenderUtil.GRADIENT_RECT.draw(ms, thumbX, ly, thumbW, lh,
                Math.max(1f, shellRound - innerPad * 0.5f), thumbFill1, thumbFill2, thumbFill1, thumbFill2);

        boolean hoverLeft = MouseUtil.isHovered(mouseX, mouseY, lx, ly, leftW, lh);
        boolean hoverRight = MouseUtil.isHovered(mouseX, mouseY, rx, ly, rightW, lh);

        Color leftTextCol = ColorUtil.lerp(
                new Color(252, 253, 255, alpha),
                hoverLeft ? new Color(230, 234, 245, alpha) : new Color(155, 160, 175, alpha),
                t
        );
        Color rightTextCol = ColorUtil.lerp(
                hoverRight ? new Color(230, 234, 245, alpha) : new Color(155, 160, 175, alpha),
                new Color(252, 253, 255, alpha),
                t
        );

        float textY = ly + (lh - font) / 2f;
        Fonts.SF_SEMIBOLD.drawCenteredText(ms, leftLabel, lx + leftW / 2f, textY, font, leftTextCol);
        Fonts.SF_SEMIBOLD.drawCenteredText(ms, rightLabel, rx + rightW / 2f, textY, font, rightTextCol);

        return new float[]{lx, ly, leftW, lh, rx, ly, rightW, lh, totalW};
    }

    public static float layoutChips(
            List<String> labels,
            float startX,
            float startY,
            float availW,
            float scale,
            List<ChipBound> outBounds
    ) {
        if (outBounds != null) outBounds.clear();
        if (labels == null || labels.isEmpty()) return 0f;

        float font = 5.4f * scale;
        float padX = 3.6f * scale;
        float chipH = 9.8f * scale;
        float gapX = 2.2f * scale;
        float gapY = 2.2f * scale;

        float curX = startX;
        float curY = startY;
        float maxRight = startX + Math.max(availW, 20f * scale);

        for (String label : labels) {
            float chipW = Math.min(availW, Fonts.SF_MEDIUM.getWidth(label, font) + padX * 2f);
            if (curX > startX && curX + chipW > maxRight + 0.5f) {
                curX = startX;
                curY += chipH + gapY;
            }
            if (outBounds != null) {
                outBounds.add(new ChipBound(curX, curY, chipW, chipH, label));
            }
            curX += chipW + gapX;
        }
        return (curY - startY) + chipH;
    }

    public static void drawChips(
            MatrixStack ms,
            List<ChipBound> bounds,
            Predicate<String> isSelected,
            Map<String, AnimationUtil> anims,
            int mouseX,
            int mouseY,
            float scale,
            int alpha
    ) {
        float font = 5.4f * scale;
        float round = 2.6f * scale;

        for (ChipBound b : bounds) {
            boolean selected = isSelected.test(b.label());
            boolean hovered = MouseUtil.isHovered(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
            AnimationUtil anim = anims.computeIfAbsent(b.label(), k -> {
                AnimationUtil a = new AnimationUtil();
                a.setValue(selected ? 1.0 : 0.0);
                return a;
            });
            anim.update();
            anim.run(selected ? 1.0 : 0.0, 200, Easing.EXPO_OUT);
            float t = (float) anim.getValue();

            Color offBg = new Color(32, 34, 42, (int) (alpha * (hovered ? 0.96f : 0.85f)));
            Color onBg = ColorUtil.setAlpha(ColorUtil.lerp(new Color(98, 102, 118), UIColors.primary(), 0.38f),
                    (int) (alpha * 0.95f));
            Color fill = ColorUtil.lerp(offBg, onBg, t);

            Color offBorder = new Color(255, 255, 255, (int) (alpha * (hovered ? 0.16f : 0.07f)));
            Color onBorder = ColorUtil.setAlpha(ColorUtil.lerp(new Color(205, 210, 226), UIColors.primary(), 0.45f),
                    (int) (alpha * 0.72f));
            Color border = ColorUtil.lerp(offBorder, onBorder, t);

            drawBorderedBox(ms, b.x(), b.y(), b.w(), b.h(), round, 0.6f, fill, border);

            Color textCol = ColorUtil.lerp(
                    hovered ? new Color(216, 220, 232, alpha) : new Color(160, 164, 178, alpha),
                    new Color(252, 253, 255, alpha),
                    t
            );
            ScissorUtil.start(ms, b.x() + 1f, b.y(), Math.max(1f, b.w() - 2f), b.h());
            Fonts.SF_MEDIUM.drawCenteredText(ms, b.label(), b.x() + b.w() / 2f,
                    b.y() + (b.h() - font) / 2f, font, textCol);
            ScissorUtil.stop(ms);
        }
    }

    public static void drawCheckmark(MatrixStack ms, float cx, float cy, float size, Color color) {
        if (color.getAlpha() <= 2) return;
        float thick = Math.max(0.85f, size * 0.16f);

        ms.push();
        ms.translate(cx - size * 0.06f, cy + size * 0.14f, 0f);
        ms.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(-45f));
        RenderUtil.RECT.draw(ms, -size * 0.14f, -thick * 0.5f, size * 0.48f, thick, thick * 0.4f, color);
        RenderUtil.RECT.draw(ms, -size * 0.14f, -size * 0.24f, thick, size * 0.28f, thick * 0.4f, color);
        ms.pop();
    }

    public static void drawSearchIcon(MatrixStack ms, float cx, float cy, float size, Color color, Color innerBg) {
        if (color.getAlpha() <= 2) return;
        float ringD = size * 0.68f;
        float ringR = ringD * 0.5f;
        float ringCx = cx - size * 0.10f;
        float ringCy = cy - size * 0.10f;
        float stroke = Math.max(0.9f, size * 0.15f);

        RenderUtil.RECT.draw(ms, ringCx - ringR, ringCy - ringR, ringD, ringD, ringR, color);
        float holeD = Math.max(1f, ringD - stroke * 2f);
        RenderUtil.RECT.draw(ms, ringCx - holeD * 0.5f, ringCy - holeD * 0.5f, holeD, holeD, holeD * 0.5f, innerBg);

        ms.push();
        ms.translate(ringCx + ringR * 0.66f, ringCy + ringR * 0.66f, 0f);
        ms.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(45f));
        RenderUtil.RECT.draw(ms, 0f, -stroke * 0.5f, size * 0.42f, stroke, stroke * 0.4f, color);
        ms.pop();
    }

    public static void drawGearIcon(MatrixStack ms, float cx, float cy, float size, Color color, Color innerBg) {
        if (color.getAlpha() <= 2) return;
        float toothW = Math.max(1.2f, size * 0.24f);
        float bodyD = size * 0.72f;
        float holeD = size * 0.34f;

        for (int i = 0; i < 4; i++) {
            ms.push();
            ms.translate(cx, cy, 0f);
            ms.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(i * 45f));
            RenderUtil.RECT.draw(ms, -toothW * 0.5f, -size * 0.5f, toothW, size, toothW * 0.35f, color);
            ms.pop();
        }
        RenderUtil.RECT.draw(ms, cx - bodyD * 0.5f, cy - bodyD * 0.5f, bodyD, bodyD, bodyD * 0.5f, color);
        RenderUtil.RECT.draw(ms, cx - holeD * 0.5f, cy - holeD * 0.5f, holeD, holeD, holeD * 0.5f, innerBg);
    }

    public static void drawInspectorDropdownRow(
            MatrixStack ms,
            float rowX,
            float rowY,
            float rowW,
            float rowH,
            String label,
            String pillText,
            boolean expanded,
            int mouseX,
            int mouseY,
            float scale,
            int alpha
    ) {
        float labelFont = 6.2f * scale;
        float pillFont = 5.6f * scale;
        float maxPillW = rowW * 0.48f;
        float minPillW = 46f * scale;
        float pillW = Math.min(maxPillW, Math.max(minPillW, Fonts.SF_MEDIUM.getWidth(pillText, pillFont) + 12f * scale));
        float pillH = 12.0f * scale;
        float pillX = rowX + rowW - pillW;
        float pillY = rowY + (rowH - pillH) * 0.5f;

        boolean hover = MouseUtil.isHovered(mouseX, mouseY, rowX, rowY, rowW, rowH);
        Color labelCol = hover || expanded ? UIColors.textColor(alpha) : new Color(216, 220, 232, alpha);
        Fonts.SF_MEDIUM.drawWrap(ms, label, rowX, rowY + (rowH - labelFont) * 0.5f,
                Math.max(10f, pillX - rowX - 6f * scale), labelFont, labelCol, 14f * scale,
                java.time.Duration.ofMillis(2600), java.time.Duration.ofMillis(450));

        Color border = expanded
                ? UIColors.primary((int) (alpha * 0.85f))
                : new Color(255, 255, 255, (int) (alpha * (hover ? 0.24f : 0.14f)));
        Color fill = new Color(16, 18, 26, (int) (alpha * 0.94f));
        drawBorderedBox(ms, pillX, pillY, pillW, pillH, 3.2f * scale, 0.7f, fill, border);

        ScissorUtil.start(ms, pillX + 3f * scale, pillY, Math.max(1f, pillW - 6f * scale), pillH);
        Fonts.SF_MEDIUM.drawText(ms, pillText, pillX + 4.5f * scale, pillY + (pillH - pillFont) * 0.5f,
                pillFont, expanded ? UIColors.textColor(alpha) : new Color(210, 214, 226, alpha));
        ScissorUtil.stop(ms);
    }

    public static void drawCategoryIcon(MatrixStack ms, Category category, float cx, float cy, float size, Color color) {
        float half = size * 0.5f;
        float t = Math.max(0.9f, size * 0.16f);

        switch (category) {
            case COMBAT -> {
                // Crosshair reticle
                float ring = size * 0.72f;
                RenderUtil.RECT.draw(ms, cx - ring * 0.5f, cy - ring * 0.5f, ring, ring, ring * 0.5f,
                        ColorUtil.setAlpha(color, (int) (color.getAlpha() * 0.30f)));
                RenderUtil.RECT.draw(ms, cx - half, cy - t * 0.5f, size, t, t * 0.5f, color);
                RenderUtil.RECT.draw(ms, cx - t * 0.5f, cy - half, t, size, t * 0.5f, color);
            }
            case MOVEMENT -> {
                // Triple speed chevron bars
                RenderUtil.RECT.draw(ms, cx - half, cy - half * 0.72f, size, t, t * 0.5f, color);
                RenderUtil.RECT.draw(ms, cx - half * 0.6f, cy - t * 0.5f, size * 0.8f, t, t * 0.5f, color);
                RenderUtil.RECT.draw(ms, cx - half * 0.25f, cy + half * 0.72f - t, size * 0.62f, t, t * 0.5f, color);
            }
            case RENDER -> {
                // Eye capsule + pupil
                float eyeH = size * 0.64f;
                RenderUtil.RECT.draw(ms, cx - half, cy - eyeH * 0.5f, size, eyeH, eyeH * 0.5f,
                        ColorUtil.setAlpha(color, (int) (color.getAlpha() * 0.42f)));
                float pupil = size * 0.36f;
                RenderUtil.RECT.draw(ms, cx - pupil * 0.5f, cy - pupil * 0.5f, pupil, pupil, pupil * 0.5f, color);
            }
            case PLAYER -> {
                // Player head + shoulders silhouette
                float head = size * 0.38f;
                RenderUtil.RECT.draw(ms, cx - head * 0.5f, cy - half, head, head, head * 0.5f, color);
                float bodyW = size * 0.82f;
                float bodyH = size * 0.44f;
                RenderUtil.RECT.draw(ms, cx - bodyW * 0.5f, cy + half - bodyH, bodyW, bodyH, bodyH * 0.48f, color);
            }
            case OTHER -> {
                // 2x2 grid modules icon
                float cell = size * 0.38f;
                float gap = size * 0.16f;
                RenderUtil.RECT.draw(ms, cx - cell - gap * 0.5f, cy - cell - gap * 0.5f, cell, cell, cell * 0.3f, color);
                RenderUtil.RECT.draw(ms, cx + gap * 0.5f, cy - cell - gap * 0.5f, cell, cell, cell * 0.3f, color);
                RenderUtil.RECT.draw(ms, cx - cell - gap * 0.5f, cy + gap * 0.5f, cell, cell, cell * 0.3f, color);
                RenderUtil.RECT.draw(ms, cx + gap * 0.5f, cy + gap * 0.5f, cell, cell, cell * 0.3f, color);
            }
        }
    }
}
