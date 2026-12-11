package sweetie.evaware.client.ui.widget.overlay;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.api.utils.render.fonts.Icons;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;
import sweetie.evaware.client.features.modules.render.MediaPlayerModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;
import java.time.Duration;

/**
 * Dark aurora-glass Media Player widget showing real Browser / Spotify / Yandex Music track,
 * album cover, timeline, and interactive playback controls.
 */
public class MediaPlayerWidget extends Widget {
    private final AnimationUtil showAnimation = new AnimationUtil();
    private float smoothProgress = 0f;

    private float prevX, prevY, prevSize;
    private float playX, playY, playSize;
    private float nextX, nextY, nextSize;
    private float thumbX, thumbY, thumbW, thumbH;

    public MediaPlayerWidget() {
        super(8f, 290f);
        setEnabled(true);
    }

    @Override
    public String getName() {
        return "Media Player";
    }

    @Override
    public void render(MatrixStack matrixStack) {
        MediaPlayerModule mod = MediaPlayerModule.getInstance();
        MediaService media = MediaService.getInstance();
        boolean visible = mod.isEnabled() && mod.showPlayer.getValue()
                && (media.hasMedia() || mc.currentScreen instanceof ChatScreen);

        showAnimation.update();
        showAnimation.run(visible ? 1.0 : 0.0, 180, getEasing());
        float anim = (float) showAnimation.getValue();
        if (anim <= 0.02f) return;

        int alpha = MathHelper.clamp((int) (anim * 255f), 0, 255);
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float pad = scaled(6f);
        float round = scaled(5.5f);

        if (mod.videoPreview.getValue()) {
            renderPreviewLayout(matrixStack, media, x, y, pad, round, alpha);
        } else {
            renderCompactLayout(matrixStack, media, x, y, pad, round, alpha);
        }
    }

    private void renderPreviewLayout(MatrixStack matrixStack, MediaService media, float x, float y, float pad, float round, int alpha) {
        float width = scaled(172f);
        float previewW = width - pad * 2f;
        float previewH = previewW * (9f / 16f);
        float footerH = scaled(34f);
        float height = pad + previewH + scaled(6.5f) + footerH + pad;

        drawHudCard(matrixStack, x, y, width, height, round, alpha);

        float previewX = x + pad;
        float previewY = y + pad;
        float previewR = scaled(4.5f);

        thumbX = previewX;
        thumbY = previewY;
        thumbW = previewW;
        thumbH = previewH;

        GpuTextureView coverView = media.getCoverTextureView();
        if (coverView != null) {
            float[] uv = computeCenterCropUv(media.getCoverAspect(), previewW / previewH);
            RenderUtil.TEXTURE_RECT.draw(matrixStack, previewX, previewY, previewW, previewH, previewR,
                    ColorUtil.setAlpha(Color.WHITE, alpha), uv[0], uv[1], uv[2], uv[3], coverView,
                    EvaTextures.samplerNoMipmap());

            // Bottom scrim so the duration chip and progress bar stay legible.
            Color clear = new Color(0, 0, 0, 0);
            Color scrim = new Color(3, 4, 8, (int) (alpha * 0.55f));
            RenderUtil.GRADIENT_RECT.draw(matrixStack, previewX, previewY + previewH * 0.56f,
                    previewW, previewH * 0.44f, 0f, clear, clear, scrim, scrim);
        } else {
            Color top = ColorUtil.setAlpha(new Color(24, 27, 38), alpha);
            Color bottom = ColorUtil.setAlpha(new Color(12, 13, 19), alpha);
            RenderUtil.GRADIENT_RECT.draw(matrixStack, previewX, previewY, previewW, previewH, previewR,
                    top, top, bottom, bottom);
            RenderUtil.RECT.draw(matrixStack, previewX, previewY, previewW, previewH, previewR,
                    ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.10f)));

            float iconSize = scaled(17f);
            String glyph = media.hasMedia() ? Icons.PLAY.getLetter() : "♫";
            getSemiBoldFont().drawCenteredText(matrixStack, glyph, previewX + previewW * 0.5f,
                    previewY + (previewH - iconSize) * 0.5f, iconSize, UIColors.primary(alpha));
        }

        // Live status chip, top-left.
        if (media.hasMedia()) {
            String statusText = media.isPlaying() ? "Playing" : "Paused";
            float badgeFont = scaled(5.5f);
            float dot = scaled(3f);
            float badgePadX = scaled(4.5f);
            float badgeH = scaled(11f);
            float badgeW = dot + scaled(4f) + getSemiBoldFont().getWidth(statusText, badgeFont) + badgePadX * 2f
                    - dot;
            float badgeX = previewX + scaled(5f);
            float badgeY = previewY + scaled(5f);

            Color badgeFill = ColorUtil.setAlpha(new Color(9, 10, 16), (int) (alpha * 0.72f));
            Color badgeBorder = ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.16f));
            drawHudChipBackground(matrixStack, badgeX, badgeY, badgeW, badgeH, badgeH * 0.5f, badgeFill, badgeBorder);

            Color statusColor = media.isPlaying() ? UIColors.positiveColor(alpha) : UIColors.middleColor(alpha);
            RenderUtil.RECT.draw(matrixStack, badgeX + badgePadX, badgeY + (badgeH - dot) * 0.5f, dot, dot, dot * 0.5f, statusColor);
            getSemiBoldFont().drawText(matrixStack, statusText, badgeX + badgePadX + dot + scaled(4f),
                    badgeY + (badgeH - badgeFont) * 0.5f, badgeFont, ColorUtil.setAlpha(Color.WHITE, alpha));
        }

        // Duration chip, bottom-right of the thumbnail.
        long durMs = media.getDurationMs();
        String durBadge = durMs > 0L ? formatTime(durMs) : (media.hasMedia() ? "LIVE" : "00:00");
        float durFont = scaled(5.7f);
        float durPadX = scaled(4.5f);
        float durH = scaled(11f);
        float durW = getSemiBoldFont().getWidth(durBadge, durFont) + durPadX * 2f;
        float durX = previewX + previewW - durW - scaled(5f);
        float durY = previewY + previewH - durH - scaled(5f);
        drawHudChipBackground(matrixStack, durX, durY, durW, durH, durH * 0.5f,
                ColorUtil.setAlpha(new Color(8, 9, 14), (int) (alpha * 0.72f)),
                ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.12f)));
        getSemiBoldFont().drawText(matrixStack, durBadge, durX + durPadX,
                durY + (durH - durFont) * 0.5f, durFont, ColorUtil.setAlpha(Color.WHITE, alpha));

        // Footer: title + artist left, transport controls right.
        float footerY = previewY + previewH + scaled(6.5f);
        float btnSize = scaled(11f);
        float btnGap = scaled(2.5f);
        float rightEdge = x + width - pad;

        nextSize = btnSize;
        nextX = rightEdge - btnSize;
        nextY = footerY + scaled(1f);

        playSize = btnSize;
        playX = nextX - btnGap - btnSize;
        playY = nextY;

        prevSize = btnSize;
        prevX = playX - btnGap - btnSize;
        prevY = nextY;

        float controlsW = btnSize * 3f + btnGap * 2f + scaled(4f);
        float textMaxW = Math.max(scaled(40f), width - pad * 2f - controlsW);

        float titleSize = scaled(8f);
        float artistSize = scaled(6.4f);
        getSemiBoldFont().drawWrap(matrixStack, media.getTitle(), previewX, footerY, textMaxW, titleSize,
                UIColors.textColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1400));
        getMediumFont().drawWrap(matrixStack, media.getArtist(), previewX, footerY + scaled(10f), textMaxW, artistSize,
                UIColors.inactiveTextColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1500));

        drawControlButton(matrixStack, prevX, prevY, prevSize, Icons.STEP_B.getLetter(), false, alpha);
        drawPlayButton(matrixStack, playX, playY, playSize,
                (media.isPlaying() ? Icons.PAUSE : Icons.PLAY).getLetter(), alpha);
        drawControlButton(matrixStack, nextX, nextY, nextSize, Icons.STEP_F.getLetter(), false, alpha);

        // Timeline along the very bottom of the card.
        float barH = scaled(2.6f);
        float barY = y + height - pad - barH;
        float timeSize = scaled(5.4f);
        String timeStr = durMs > 0L
                ? formatTime(media.getPositionMs()) + " / " + formatTime(durMs)
                : (media.hasMedia() ? "Live" : "Idle");
        getMediumFont().drawText(matrixStack, timeStr, previewX, barY - timeSize - scaled(2f), timeSize,
                UIColors.inactiveTextColor(alpha));

        smoothProgress = smoothProgress + (media.getProgress() - smoothProgress) * 0.25f;
        drawTimeline(matrixStack, previewX, barY, previewW, barH, alpha);

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private void renderCompactLayout(MatrixStack matrixStack, MediaService media, float x, float y, float pad, float round, int alpha) {
        float coverSize = scaled(34f);
        float width = scaled(164f);
        float height = coverSize + pad * 2f;

        drawHudCard(matrixStack, x, y, width, height, round, alpha);

        float coverX = x + pad;
        float coverY = y + pad;
        float coverR = scaled(4f);
        GpuTextureView coverView = media.getCoverTextureView();
        if (coverView != null) {
            float[] uv = computeCenterCropUv(media.getCoverAspect(), 1f);
            RenderUtil.TEXTURE_RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, coverR,
                    ColorUtil.setAlpha(Color.WHITE, alpha), uv[0], uv[1], uv[2], uv[3], coverView,
                    EvaTextures.samplerNoMipmap());
        } else {
            Color top = ColorUtil.setAlpha(new Color(24, 27, 38), alpha);
            Color bottom = ColorUtil.setAlpha(new Color(12, 13, 19), alpha);
            RenderUtil.GRADIENT_RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, coverR,
                    top, top, bottom, bottom);
            float noteSize = scaled(11f);
            getSemiBoldFont().drawCenteredText(matrixStack, "♫", coverX + coverSize / 2f,
                    coverY + (coverSize - noteSize) / 2f, noteSize, UIColors.primary(alpha));
        }

        float infoX = coverX + coverSize + scaled(6.5f);
        float btnSize = scaled(11f);
        float btnGap = scaled(2.2f);
        float rightEdge = x + width - pad;

        nextSize = btnSize;
        nextX = rightEdge - btnSize;
        nextY = coverY + scaled(1f);

        playSize = btnSize;
        playX = nextX - btnGap - btnSize;
        playY = nextY;

        prevSize = btnSize;
        prevX = playX - btnGap - btnSize;
        prevY = nextY;

        float controlsW = btnSize * 3f + btnGap * 2f + scaled(3f);
        float textMaxW = Math.max(scaled(36f), width - (infoX - x) - pad - controlsW);

        float titleSize = scaled(8f);
        float artistSize = scaled(6.4f);
        getSemiBoldFont().drawWrap(matrixStack, media.getTitle(), infoX, coverY + scaled(1.5f), textMaxW, titleSize,
                UIColors.textColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1400));
        getMediumFont().drawWrap(matrixStack, media.getArtist(), infoX, coverY + scaled(11f), textMaxW, artistSize,
                UIColors.inactiveTextColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1500));

        drawControlButton(matrixStack, prevX, prevY, prevSize, Icons.STEP_B.getLetter(), false, alpha);
        drawPlayButton(matrixStack, playX, playY, playSize,
                (media.isPlaying() ? Icons.PAUSE : Icons.PLAY).getLetter(), alpha);
        drawControlButton(matrixStack, nextX, nextY, nextSize, Icons.STEP_F.getLetter(), false, alpha);

        float barH = scaled(2.4f);
        float barY = coverY + coverSize - barH - scaled(1.5f);
        float barX = infoX;
        float barW = x + width - pad - infoX;

        long durMs = media.getDurationMs();
        smoothProgress = smoothProgress + (media.getProgress() - smoothProgress) * 0.25f;
        drawTimeline(matrixStack, barX, barY, barW, barH, alpha);
        if (durMs > 0L) {
            float timeSize = scaled(5.3f);
            String timeStr = formatTime(media.getPositionMs());
            getMediumFont().drawText(matrixStack, timeStr, barX, barY - timeSize - scaled(1.4f), timeSize,
                    UIColors.inactiveTextColor(alpha));
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private void drawTimeline(MatrixStack matrixStack, float x, float y, float width, float height, int alpha) {
        float radius = height * 0.5f;
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, radius,
                ColorUtil.setAlpha(new Color(24, 26, 36), alpha));

        float progress = MathHelper.clamp(smoothProgress, 0f, 1f);
        if (progress > 0f) {
            float filledW = Math.max(height, width * progress);
            Color left = UIColors.primary(alpha);
            Color right = UIColors.secondary(alpha);
            RenderUtil.GRADIENT_RECT.draw(matrixStack, x, y, filledW, height, radius,
                    left, right, left, right);

            float knob = height * 1.75f;
            float knobX = MathHelper.clamp(x + filledW - knob * 0.5f, x - knob * 0.5f, x + width - knob * 0.5f);
            RenderUtil.RECT.draw(matrixStack, knobX, y + (height - knob) * 0.5f, knob, knob, knob * 0.5f,
                    ColorUtil.setAlpha(Color.WHITE, alpha));
        }
    }

    private void drawHudChipBackground(MatrixStack matrixStack, float x, float y, float width, float height, float radius,
                                       Color fill, Color border) {
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, radius, border);
        float inset = Math.max(0.6f, scaled(0.7f));
        RenderUtil.RECT.draw(matrixStack, x + inset, y + inset, width - inset * 2f, height - inset * 2f,
                Math.max(0f, radius - inset * 0.7f), fill);
    }

    private float[] computeCenterCropUv(float srcAspect, float dstAspect) {
        if (srcAspect <= 0f || dstAspect <= 0f) return new float[]{0f, 0f, 1f, 1f};
        if (Math.abs(srcAspect - dstAspect) < 0.02f) return new float[]{0f, 0f, 1f, 1f};
        if (srcAspect > dstAspect) {
            float uw = dstAspect / srcAspect;
            return new float[]{(1f - uw) * 0.5f, 0f, uw, 1f};
        } else {
            float vh = srcAspect / dstAspect;
            return new float[]{0f, (1f - vh) * 0.5f, 1f, vh};
        }
    }

    private void drawControlButton(MatrixStack matrixStack, float x, float y, float size, String glyph, boolean accent, int alpha) {
        double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
        double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
        boolean hovered = mc.currentScreen != null && MouseUtil.isHovered(mouseX, mouseY, x, y, size, size);

        Color fill = hovered
                ? ColorUtil.setAlpha(new Color(36, 40, 54), (int) (alpha * 0.96f))
                : ColorUtil.setAlpha(new Color(19, 21, 30), (int) (alpha * 0.88f));
        Color border = hovered
                ? ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.45f))
                : ColorUtil.setAlpha(Color.WHITE, (int) (alpha * 0.08f));

        RenderUtil.RECT.draw(matrixStack, x, y, size, size, size * 0.5f, border);
        float inset = Math.max(0.6f, scaled(0.7f));
        RenderUtil.RECT.draw(matrixStack, x + inset, y + inset, size - inset * 2f, size - inset * 2f,
                size * 0.5f - inset * 0.7f, fill);

        float iconSize = size * 0.52f;
        Color glyphCol = hovered ? UIColors.primary(alpha) : UIColors.textColor(alpha);
        Fonts.ICONS.drawCenteredText(matrixStack, glyph, x + size / 2f, y + size / 2f - iconSize / 2f, iconSize, glyphCol);
    }

    private void drawPlayButton(MatrixStack matrixStack, float x, float y, float size, String glyph, int alpha) {
        double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
        double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
        boolean hovered = mc.currentScreen != null && MouseUtil.isHovered(mouseX, mouseY, x, y, size, size);

        float glow = size * 1.45f;
        RenderUtil.RECT.draw(matrixStack, x + (size - glow) * 0.5f, y + (size - glow) * 0.5f, glow, glow,
                glow * 0.5f, ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * (hovered ? 0.22f : 0.12f))));

        Color left = UIColors.primary(alpha);
        Color right = UIColors.secondary(alpha);
        RenderUtil.GRADIENT_RECT.draw(matrixStack, x, y, size, size, size * 0.5f,
                left, right, left, right);

        float iconSize = size * 0.5f;
        Color glyphCol = UIColors.contrastText(left, alpha);
        Fonts.ICONS.drawCenteredText(matrixStack, glyph, x + size / 2f, y + size / 2f - iconSize / 2f, iconSize, glyphCol);
    }

    @Override
    public boolean handleClick(double mouseX, double mouseY, int button) {
        if (button != 0 || !MediaPlayerModule.getInstance().isEnabled() || showAnimation.getValue() < 0.5) {
            return false;
        }
        MediaService media = MediaService.getInstance();
        if (MouseUtil.isHovered(mouseX, mouseY, prevX, prevY, prevSize, prevSize)) {
            media.previousTrack();
            return true;
        }
        if (MouseUtil.isHovered(mouseX, mouseY, playX, playY, playSize, playSize)) {
            media.togglePlayback();
            return true;
        }
        if (MouseUtil.isHovered(mouseX, mouseY, nextX, nextY, nextSize, nextSize)) {
            media.nextTrack();
            return true;
        }
        return false;
    }

    private static String formatTime(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format("%d:%02d", min, sec);
    }
}
