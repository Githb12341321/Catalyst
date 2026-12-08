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
import sweetie.evaware.client.features.modules.render.MediaPlayerModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;
import java.time.Duration;

/**
 * Compact dark-glass Media Player widget showing real Browser / Spotify / Yandex Music track,
 * album cover, timeline, and interactive playback controls.
 */
public class MediaPlayerWidget extends Widget {
    private final AnimationUtil showAnimation = new AnimationUtil();
    private float smoothProgress = 0f;

    private float prevX, prevY, prevSize;
    private float playX, playY, playSize;
    private float nextX, nextY, nextSize;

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
        float pad = scaled(5.5f);
        float round = scaled(3.5f);

        if (mod.videoPreview.getValue()) {
            renderPreviewLayout(matrixStack, media, x, y, pad, round, alpha);
        } else {
            renderCompactLayout(matrixStack, media, x, y, pad, round, alpha);
        }
    }

    private void renderPreviewLayout(MatrixStack matrixStack, MediaService media, float x, float y, float pad, float round, int alpha) {
        float width = scaled(162f);
        float previewW = width - pad * 2f;
        float previewH = previewW * (9f / 16f);
        float footerH = scaled(33f);
        float height = pad + previewH + scaled(5f) + footerH + pad;

        drawGlassCard(matrixStack, x, y, width, height, round, alpha, false);

        float previewX = x + pad;
        float previewY = y + pad;
        float previewR = scaled(3f);

        GpuTextureView coverView = media.getCoverTextureView();
        if (coverView != null) {
            float[] uv = computeCenterCropUv(media.getCoverAspect(), previewW / previewH);
            RenderUtil.TEXTURE_RECT.draw(matrixStack, previewX, previewY, previewW, previewH, previewR,
                    ColorUtil.setAlpha(Color.WHITE, alpha), uv[0], uv[1], uv[2], uv[3], coverView);
        } else {
            RenderUtil.RECT.draw(matrixStack, previewX, previewY, previewW, previewH, previewR,
                    ColorUtil.setAlpha(new Color(19, 21, 30), alpha));
            float iconSize = scaled(15f);
            String glyph = media.hasMedia() ? Icons.PLAY.getLetter() : "♫";
            getSemiBoldFont().drawCenteredText(matrixStack, glyph, previewX + previewW * 0.5f,
                    previewY + (previewH - iconSize) * 0.5f, iconSize, UIColors.primary(alpha));
        }

        // Top-left live status badge
        if (media.hasMedia()) {
            String statusText = media.isPlaying() ? "Playing" : "Paused";
            float badgeFont = scaled(5.4f);
            float badgePadX = scaled(3.8f);
            float badgeH = scaled(9.5f);
            float badgeW = getSemiBoldFont().getWidth(statusText, badgeFont) + badgePadX * 2f;
            float badgeX = previewX + scaled(4f);
            float badgeY = previewY + scaled(4f);
            Color badgeBg = media.isPlaying()
                    ? ColorUtil.setAlpha(new Color(240, 244, 252), (int) (alpha * 0.92f))
                    : ColorUtil.setAlpha(new Color(14, 15, 22), (int) (alpha * 0.85f));
            Color badgeText = media.isPlaying()
                    ? new Color(16, 18, 26, alpha)
                    : ColorUtil.setAlpha(Color.WHITE, alpha);
            RenderUtil.RECT.draw(matrixStack, badgeX, badgeY, badgeW, badgeH, scaled(2f), badgeBg);
            getSemiBoldFont().drawText(matrixStack, statusText, badgeX + badgePadX,
                    badgeY + (badgeH - badgeFont) * 0.5f, badgeFont, badgeText);
        }

        // Bottom-right duration badge (YouTube thumbnail style)
        long durMs = media.getDurationMs();
        String durBadge = durMs > 0L ? formatTime(durMs) : (media.hasMedia() ? "LIVE" : "00:00");
        float durFont = scaled(5.6f);
        float durPadX = scaled(3.8f);
        float durH = scaled(9.5f);
        float durW = getSemiBoldFont().getWidth(durBadge, durFont) + durPadX * 2f;
        float durX = previewX + previewW - durW - scaled(4f);
        float durY = previewY + previewH - durH - scaled(4f);
        RenderUtil.RECT.draw(matrixStack, durX, durY, durW, durH, scaled(2f),
                ColorUtil.setAlpha(new Color(10, 11, 16), (int) (alpha * 0.86f)));
        getSemiBoldFont().drawText(matrixStack, durBadge, durX + durPadX,
                durY + (durH - durFont) * 0.5f, durFont, ColorUtil.setAlpha(Color.WHITE, alpha));

        // Footer: title + artist + controls + progress bar
        float footerY = previewY + previewH + scaled(5f);
        float btnSize = scaled(10.5f);
        float btnGap = scaled(2f);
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

        float titleSize = scaled(7.8f);
        float artistSize = scaled(6.3f);
        getSemiBoldFont().drawWrap(matrixStack, media.getTitle(), previewX, footerY, textMaxW, titleSize,
                UIColors.textColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1400));
        getMediumFont().drawWrap(matrixStack, media.getArtist(), previewX, footerY + scaled(9.5f), textMaxW, artistSize,
                UIColors.inactiveTextColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1500));

        drawControlButton(matrixStack, prevX, prevY, prevSize, Icons.STEP_B.getLetter(), false, alpha);
        drawControlButton(matrixStack, playX, playY, playSize,
                (media.isPlaying() ? Icons.PAUSE : Icons.PLAY).getLetter(), true, alpha);
        drawControlButton(matrixStack, nextX, nextY, nextSize, Icons.STEP_F.getLetter(), false, alpha);

        float barH = scaled(2.4f);
        float barY = y + height - pad - barH;
        float timeSize = scaled(5.4f);
        String timeStr = durMs > 0L
                ? formatTime(media.getPositionMs()) + " / " + formatTime(durMs)
                : (media.hasMedia() ? "Live" : "Idle");
        getMediumFont().drawText(matrixStack, timeStr, previewX, barY - timeSize - scaled(1.8f), timeSize, UIColors.inactiveTextColor(alpha));

        smoothProgress = smoothProgress + (media.getProgress() - smoothProgress) * 0.25f;
        float barR = scaled(1f);
        RenderUtil.RECT.draw(matrixStack, previewX, barY, previewW, barH, barR, ColorUtil.setAlpha(new Color(24, 26, 36), alpha));
        if (durMs > 0L) {
            float filledW = Math.max(barH, previewW * MathHelper.clamp(smoothProgress, 0f, 1f));
            RenderUtil.RECT.draw(matrixStack, previewX, barY, filledW, barH, barR, UIColors.primary(alpha));
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private void renderCompactLayout(MatrixStack matrixStack, MediaService media, float x, float y, float pad, float round, int alpha) {
        float coverSize = scaled(28f);
        float width = scaled(156f);
        float height = coverSize + pad * 2f;

        drawGlassCard(matrixStack, x, y, width, height, round, alpha, false);

        float coverX = x + pad;
        float coverY = y + pad;
        GpuTextureView coverView = media.getCoverTextureView();
        if (coverView != null) {
            float[] uv = computeCenterCropUv(media.getCoverAspect(), 1f);
            RenderUtil.TEXTURE_RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, scaled(2.5f),
                    ColorUtil.setAlpha(Color.WHITE, alpha), uv[0], uv[1], uv[2], uv[3], coverView);
        } else {
            RenderUtil.RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, scaled(2.5f),
                    ColorUtil.setAlpha(new Color(22, 24, 34), alpha));
            float noteSize = scaled(9.5f);
            getSemiBoldFont().drawCenteredText(matrixStack, "♫", coverX + coverSize / 2f,
                    coverY + (coverSize - noteSize) / 2f, noteSize, UIColors.primary(alpha));
        }

        float infoX = coverX + coverSize + scaled(6f);
        float controlsW = scaled(39f);
        float textMaxW = Math.max(scaled(36f), width - (infoX - x) - pad - controlsW);

        float titleSize = scaled(7.8f);
        float artistSize = scaled(6.4f);
        getSemiBoldFont().drawWrap(matrixStack, media.getTitle(), infoX, coverY + scaled(1f), textMaxW, titleSize,
                UIColors.textColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1400));
        getMediumFont().drawWrap(matrixStack, media.getArtist(), infoX, coverY + scaled(10.5f), textMaxW, artistSize,
                UIColors.inactiveTextColor(alpha), scaled(8f), Duration.ofMillis(2600), Duration.ofMillis(1500));

        // Controls top-right
        float btnSize = scaled(10.5f);
        float btnGap = scaled(2f);
        float ctrlY = coverY + scaled(1.5f);
        float rightEdge = x + width - pad;

        nextSize = btnSize;
        nextX = rightEdge - btnSize;
        nextY = ctrlY;

        playSize = btnSize;
        playX = nextX - btnGap - btnSize;
        playY = ctrlY;

        prevSize = btnSize;
        prevX = playX - btnGap - btnSize;
        prevY = ctrlY;

        drawControlButton(matrixStack, prevX, prevY, prevSize, Icons.STEP_B.getLetter(), false, alpha);
        drawControlButton(matrixStack, playX, playY, playSize,
                (media.isPlaying() ? Icons.PAUSE : Icons.PLAY).getLetter(), true, alpha);
        drawControlButton(matrixStack, nextX, nextY, nextSize, Icons.STEP_F.getLetter(), false, alpha);

        // Progress bar + timestamps cleanly along bottom right of cover
        float barH = scaled(2.4f);
        float barY = coverY + coverSize - barH - scaled(1f);
        float barW = x + width - pad - infoX;

        long durMs = media.getDurationMs();
        String timeStr = durMs > 0L
                ? formatTime(media.getPositionMs()) + " / " + formatTime(durMs)
                : (media.hasMedia() ? "Live" : "Idle");
        float timeSize = scaled(5.5f);
        getMediumFont().drawText(matrixStack, timeStr, infoX, barY - timeSize - scaled(1.8f), timeSize, UIColors.inactiveTextColor(alpha));

        smoothProgress = smoothProgress + (media.getProgress() - smoothProgress) * 0.25f;
        float barR = scaled(1f);
        RenderUtil.RECT.draw(matrixStack, infoX, barY, barW, barH, barR, ColorUtil.setAlpha(new Color(24, 26, 36), alpha));
        if (durMs > 0L) {
            float filledW = Math.max(barH, barW * MathHelper.clamp(smoothProgress, 0f, 1f));
            RenderUtil.RECT.draw(matrixStack, infoX, barY, filledW, barH, barR, UIColors.primary(alpha));
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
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

        Color bg = accent
                ? ColorUtil.setAlpha(UIColors.primary(), (int) ((hovered ? 215 : 165) * (alpha / 255f)))
                : ColorUtil.setAlpha(hovered ? new Color(34, 37, 50) : new Color(22, 24, 34), (int) (alpha * 0.92f));

        RenderUtil.RECT.draw(matrixStack, x, y, size, size, scaled(2f), bg);
        float iconSize = size * 0.54f;
        Color glyphCol = accent ? UIColors.contrastText(bg, alpha) : UIColors.textColor(alpha);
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
