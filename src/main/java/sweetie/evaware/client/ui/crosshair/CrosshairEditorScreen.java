package sweetie.evaware.client.ui.crosshair;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.CrosshairModule;
import sweetie.evaware.client.services.RenderService;
import sweetie.evaware.client.ui.menu.MenuBackground;

import java.awt.*;

public class CrosshairEditorScreen extends Screen implements QuickImports {
    private enum Symmetry {
        NONE("Off"),
        MIRROR_X("X"),
        MIRROR_Y("Y"),
        QUAD("4x");

        final String label;

        Symmetry(String label) {
            this.label = label;
        }
    }

    private static final int[] PALETTE = {
            CrosshairModule.THEME_PRIMARY,
            CrosshairModule.THEME_SECONDARY,
            new Color(255, 255, 255).getRGB(),
            new Color(12, 13, 18).getRGB(),
            new Color(59, 232, 255).getRGB(),
            new Color(86, 240, 148).getRGB(),
            new Color(255, 58, 138).getRGB(),
            new Color(255, 209, 102).getRGB()
    };

    private static final String[] PRESETS = {"Cross", "Plus", "Dot", "X", "Circle"};

    private final Screen parentScreen;
    private final AnimationUtil openAnim = new AnimationUtil();

    private int activeBrush = CrosshairModule.THEME_PRIMARY;
    private Symmetry symmetry = Symmetry.QUAD;
    private boolean draggingPaint = false;
    private int dragButton = -1;

    private float gridX, gridY, cellPx;
    private float closeX, closeY, closeW, closeH;
    private float clearX, clearY, clearW, clearH;
    private final float[][] swatchRects = new float[PALETTE.length][4];
    private final float[][] symRects = new float[Symmetry.values().length][4];
    private final float[][] presetRects = new float[PRESETS.length][4];

    public CrosshairEditorScreen(Screen parentScreen) {
        super(Text.of("Crosshair Editor"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        openAnim.setValue(0.0);
        openAnim.run(1.0, 260, Easing.EXPO_OUT);
        CrosshairModule.getInstance().getCanvas();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        openAnim.update();
        float anim = MathHelper.clamp((float) openAnim.getValue(), 0.05f, 1f);
        int alpha = MathHelper.clamp((int) (anim * 255f), 0, 255);

        float sw = mc.getWindow().getScaledWidth();
        float sh = mc.getWindow().getScaledHeight();
        MatrixStack ms = RenderUtil.matrices();
        ms.loadIdentity();

        RenderUtil.RECT.draw(ms, 0f, 0f, sw, sh, 0f, new Color(6, 7, 12, (int) (anim * 145f)));

        float s = Math.min(RenderService.getInstance().getScale(), Math.min(sw / 360f, sh / 245f));
        float cardW = 334f * s;
        float cardH = 224f * s;
        float cardX = (sw - cardW) * 0.5f;
        float cardY = (sh - cardH) * 0.5f + (1f - anim) * 10f;
        float pad = 12f * s;

        MenuBackground.drawGlassCard(ms, cardX, cardY, cardW, cardH, 5f * s, (int) (235 * anim), (int) (210 * anim));

        // Header
        float titleSize = 10.2f * s;
        float subSize = 6.0f * s;
        String title = "Crosshair Editor";
        Fonts.PS_BOLD.drawText(ms, title, cardX + pad, cardY + pad, titleSize, UIColors.textColor(alpha));
        Fonts.SF_REGULAR.drawText(ms, "LMB draw  /  RMB erase  /  17x17", cardX + pad, cardY + pad + 12.5f * s, subSize, UIColors.inactiveTextColor(alpha));

        // Close / Done button
        closeW = 54f * s;
        closeH = 16f * s;
        closeX = cardX + cardW - pad - closeW;
        closeY = cardY + pad;
        boolean closeHov = MouseUtil.isHovered(mouseX, mouseY, closeX, closeY, closeW, closeH);
        drawPillButton(ms, closeX, closeY, closeW, closeH, 3.0f * s, "Done", true, closeHov, s, alpha);

        // 17x17 Interactive Grid Canvas on the left
        int gridN = CrosshairModule.GRID_SIZE;
        cellPx = 10.2f * s;
        float gridSizePx = gridN * cellPx;
        gridX = cardX + pad;
        gridY = cardY + pad + 26f * s;

        Color frameCol = new Color(13, 14, 20, (int) (alpha * 0.96f));
        Color frameBorder = ColorUtil.setAlpha(new Color(38, 41, 54), alpha);
        MenuBackground.drawGlassSurface(ms, gridX - 2f * s, gridY - 2f * s, gridSizePx + 4f * s, gridSizePx + 4f * s, 3.0f * s, frameCol, frameBorder);

        int mid = gridN / 2;
        int hovGx = (int) Math.floor((mouseX - gridX) / cellPx);
        int hovGy = (int) Math.floor((mouseY - gridY) / cellPx);

        for (int gy = 0; gy < gridN; gy++) {
            for (int gx = 0; gx < gridN; gx++) {
                float cx = gridX + gx * cellPx;
                float cy = gridY + gy * cellPx;

                boolean isCenterAxis = (gx == mid || gy == mid);
                Color checker = ((gx + gy) & 1) == 0
                        ? new Color(20, 22, 31, alpha)
                        : new Color(26, 29, 40, alpha);
                if (isCenterAxis) {
                    checker = ColorUtil.interpolate(checker, UIColors.primary(), 0.14f);
                }
                RenderUtil.RECT.draw(ms, cx, cy, cellPx, cellPx, 0f, checker);

                int raw = CrosshairModule.getInstance().getPixel(gx, gy);
                if (raw != 0) {
                    Color pCol = CrosshairModule.resolvePixelColor(raw, UIColors.primary(alpha), UIColors.secondary(alpha), false);
                    RenderUtil.RECT.draw(ms, cx + 0.4f, cy + 0.4f, cellPx - 0.8f, cellPx - 0.8f, 1.0f * s, pCol);
                }

                if (gx == hovGx && gy == hovGy) {
                    RenderUtil.RECT.draw(ms, cx, cy, cellPx, cellPx, 0f, new Color(255, 255, 255, (int) (alpha * 0.22f)));
                }
            }
        }

        // Exact center hairline cross indicator on center pixel
        float centerPxX = gridX + mid * cellPx + cellPx * 0.5f;
        float centerPxY = gridY + mid * cellPx + cellPx * 0.5f;
        RenderUtil.RECT.draw(ms, centerPxX - 1.5f * s, centerPxY - 0.4f * s, 3f * s, 0.8f * s, 0f, new Color(255, 255, 255, (int) (alpha * 0.45f)));
        RenderUtil.RECT.draw(ms, centerPxX - 0.4f * s, centerPxY - 1.5f * s, 0.8f * s, 3f * s, 0f, new Color(255, 255, 255, (int) (alpha * 0.45f)));

        // Right studio column
        float rx = gridX + gridSizePx + 12f * s;
        float rw = cardX + cardW - pad - rx;
        float ry = gridY;

        // 1:1 Live Preview Box
        float prevH = 44f * s;
        MenuBackground.drawGlassSurface(ms, rx, ry, rw, prevH, 3.0f * s,
                new Color(14, 15, 22, (int) (alpha * 0.94f)),
                new Color(38, 41, 54, alpha));
        Fonts.SF_REGULAR.drawText(ms, "Preview 1:1", rx + 5f * s, ry + 4f * s, 5.5f * s, UIColors.inactiveTextColor(alpha));
        CrosshairModule.getInstance().renderCustomCanvas(
                ms,
                rx + rw * 0.5f,
                ry + prevH * 0.56f,
                CrosshairModule.getInstance().getPixelSize().getValue(),
                0f,
                false,
                UIColors.primary(alpha),
                UIColors.secondary(alpha)
        );
        ry += prevH + 8f * s;

        // Brush Palette
        Fonts.SF_MEDIUM.drawText(ms, "Brush color", rx, ry, 6.0f * s, UIColors.textColor(alpha));
        ry += 9f * s;
        float swSize = 15f * s;
        float swGap = 4f * s;
        for (int i = 0; i < PALETTE.length; i++) {
            int colIdx = i % 4;
            int rowIdx = i / 4;
            float sx = rx + colIdx * (swSize + swGap);
            float sy = ry + rowIdx * (swSize + swGap);
            swatchRects[i][0] = sx;
            swatchRects[i][1] = sy;
            swatchRects[i][2] = swSize;
            swatchRects[i][3] = swSize;

            Color c = CrosshairModule.resolvePixelColor(PALETTE[i], UIColors.primary(alpha), UIColors.secondary(alpha), false);
            boolean selected = activeBrush == PALETTE[i];
            if (selected) {
                RenderUtil.RECT.draw(ms, sx - 1.0f * s, sy - 1.0f * s, swSize + 2.0f * s, swSize + 2.0f * s, 2.5f * s, Color.WHITE);
            }
            RenderUtil.RECT.draw(ms, sx, sy, swSize, swSize, 2.0f * s, c);
            if (PALETTE[i] == CrosshairModule.THEME_PRIMARY || PALETTE[i] == CrosshairModule.THEME_SECONDARY) {
                Fonts.SF_MEDIUM.drawCenteredText(ms, PALETTE[i] == CrosshairModule.THEME_PRIMARY ? "T1" : "T2",
                        sx + swSize * 0.5f, sy + swSize * 0.5f - 2.8f * s, 5.2f * s, UIColors.contrastText(c, alpha));
            }
        }
        ry += 2 * (swSize + swGap) + 5f * s;

        // Symmetry toggles
        Fonts.SF_MEDIUM.drawText(ms, "Symmetry", rx, ry, 6.0f * s, UIColors.textColor(alpha));
        ry += 9f * s;
        Symmetry[] syms = Symmetry.values();
        float symW = (rw - 3f * 3f * s) / syms.length;
        float symH = 14f * s;
        for (int i = 0; i < syms.length; i++) {
            float sx = rx + i * (symW + 3f * s);
            symRects[i][0] = sx;
            symRects[i][1] = ry;
            symRects[i][2] = symW;
            symRects[i][3] = symH;
            boolean hov = MouseUtil.isHovered(mouseX, mouseY, sx, ry, symW, symH);
            drawPillButton(ms, sx, ry, symW, symH, 3.5f * s, syms[i].label, symmetry == syms[i], hov, s, alpha);
        }
        ry += symH + 8f * s;

        // Presets + Clear
        Fonts.SF_MEDIUM.drawText(ms, "Presets", rx, ry, 6.0f * s, UIColors.textColor(alpha));
        ry += 9f * s;
        float pGap = 3.2f * s;
        float pW = (rw - 2 * pGap) / 3f;
        float pH = 14f * s;
        for (int i = 0; i < PRESETS.length; i++) {
            int colIdx = i % 3;
            int rowIdx = i / 3;
            float px = rx + colIdx * (pW + pGap);
            float py = ry + rowIdx * (pH + pGap);
            presetRects[i][0] = px;
            presetRects[i][1] = py;
            presetRects[i][2] = pW;
            presetRects[i][3] = pH;
            boolean hov = MouseUtil.isHovered(mouseX, mouseY, px, py, pW, pH);
            drawPillButton(ms, px, py, pW, pH, 3.5f * s, PRESETS[i], false, hov, s, alpha);
        }

        clearX = rx + 2 * (pW + pGap);
        clearY = ry + (pH + pGap);
        clearW = pW;
        clearH = pH;
        boolean clearHov = MouseUtil.isHovered(mouseX, mouseY, clearX, clearY, clearW, clearH);
        drawPillButton(ms, clearX, clearY, clearW, clearH, 3.5f * s, "Clear", false, clearHov, s, alpha);
    }

    private void drawPillButton(MatrixStack ms, float x, float y, float w, float h, float r, String label, boolean active, boolean hovered, float s, int alpha) {
        float strictR = Math.min(r, 3.0f * s);
        Color textCol;
        if (active) {
            Color bg = UIColors.primary(alpha);
            RenderUtil.RECT.draw(ms, x, y, w, h, strictR, bg);
            textCol = UIColors.contrastText(bg, alpha);
        } else {
            Color border = hovered ? UIColors.primary(alpha) : new Color(38, 41, 54, alpha);
            Color bg = hovered ? new Color(30, 33, 46, (int) (alpha * 0.96f)) : new Color(18, 20, 28, (int) (alpha * 0.94f));
            MenuBackground.drawGlassSurface(ms, x, y, w, h, strictR, bg, border);
            textCol = new Color(245, 246, 255, alpha);
        }
        float fs = 5.6f * s;
        Fonts.SF_MEDIUM.drawCenteredText(ms, label, x + w * 0.5f, y + (h - fs) * 0.5f, fs, textCol);
    }

    private boolean applyBrushAt(double mx, double my, int button) {
        int gx = (int) Math.floor((mx - gridX) / cellPx);
        int gy = (int) Math.floor((my - gridY) / cellPx);
        if (gx < 0 || gy < 0 || gx >= CrosshairModule.GRID_SIZE || gy >= CrosshairModule.GRID_SIZE) {
            return false;
        }

        int color = (button == 1) ? 0 : activeBrush;
        int n = CrosshairModule.GRID_SIZE - 1;
        CrosshairModule mod = CrosshairModule.getInstance();
        mod.setPixel(gx, gy, color);

        switch (symmetry) {
            case MIRROR_X -> mod.setPixel(n - gx, gy, color);
            case MIRROR_Y -> mod.setPixel(gx, n - gy, color);
            case QUAD -> {
                mod.setPixel(n - gx, gy, color);
                mod.setPixel(gx, n - gy, color);
                mod.setPixel(n - gx, n - gy, color);
            }
            case NONE -> {}
        }
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();

        if (button == 0 || button == 1) {
            if (applyBrushAt(mx, my, button)) {
                draggingPaint = true;
                dragButton = button;
                return true;
            }
        }

        if (button == 0) {
            if (MouseUtil.isHovered(mx, my, closeX, closeY, closeW, closeH)) {
                close();
                return true;
            }
            for (int i = 0; i < PALETTE.length; i++) {
                float[] r = swatchRects[i];
                if (MouseUtil.isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                    activeBrush = PALETTE[i];
                    return true;
                }
            }
            Symmetry[] syms = Symmetry.values();
            for (int i = 0; i < syms.length; i++) {
                float[] r = symRects[i];
                if (MouseUtil.isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                    symmetry = syms[i];
                    return true;
                }
            }
            for (int i = 0; i < PRESETS.length; i++) {
                float[] r = presetRects[i];
                if (MouseUtil.isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                    CrosshairModule.getInstance().applyPreset(PRESETS[i]);
                    return true;
                }
            }
            if (MouseUtil.isHovered(mx, my, clearX, clearY, clearW, clearH)) {
                CrosshairModule.getInstance().clearCanvas();
                return true;
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (draggingPaint) {
            applyBrushAt(click.x(), click.y(), dragButton);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (draggingPaint) {
            draggingPaint = false;
            dragButton = -1;
            CrosshairModule.getInstance().saveCanvas();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        CrosshairModule.getInstance().saveCanvas();
        mc.setScreen(parentScreen);
    }

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
    @Override public boolean shouldPause() { return false; }
    @Override protected void applyBlur(DrawContext context) {}
}
