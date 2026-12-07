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
        float coverSize = scaled(28f);
        float width = scaled(156f);
        float height = coverSize + pad * 2f;
        float round = scaled(6.5f);

        drawGlassCard(matrixStack, x, y, width, height, round, alpha, false);

        float coverX = x + pad;
        float coverY = y + pad;
        GpuTextureView coverView = media.getCoverTextureView();
        if (coverView != null) {
            RenderUtil.TEXTURE_RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, scaled(4f),
                    ColorUtil.setAlpha(Color.WHITE, alpha), 0f, 0f, 1f, 1f, coverView);
        } else {
            RenderUtil.GRADIENT_RECT.draw(matrixStack, coverX, coverY, coverSize, coverSize, scaled(4f),
                    UIColors.primary(alpha), UIColors.secondary(alpha), UIColors.secondary(alpha), UIColors.primary(alpha));
            float noteSize = scaled(9.5f);
            getSemiBoldFont().drawCenteredText(matrixStack, "♫", coverX + coverSize / 2f,
                    coverY + (coverSize - noteSize) / 2f, noteSize, UIColors.textColor(alpha));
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
        RenderUtil.RECT.draw(matrixStack, infoX, barY, barW, barH, barH * 0.5f, UIColors.backgroundBlur(alpha));
        if (durMs > 0L) {
            float filledW = Math.max(barH, barW * MathHelper.clamp(smoothProgress, 0f, 1f));
            RenderUtil.GRADIENT_RECT.draw(matrixStack, infoX, barY, filledW, barH, barH * 0.5f,
                    UIColors.primary(alpha), UIColors.secondary(alpha), UIColors.primary(alpha), UIColors.secondary(alpha));
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private void drawControlButton(MatrixStack matrixStack, float x, float y, float size, String glyph, boolean accent, int alpha) {
        double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
        double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
        boolean hovered = mc.currentScreen != null && MouseUtil.isHovered(mouseX, mouseY, x, y, size, size);

        Color bg = accent
                ? ColorUtil.setAlpha(UIColors.primary(), (int) ((hovered ? 195 : 140) * (alpha / 255f)))
                : ColorUtil.setAlpha(UIColors.backgroundBlur(), (int) ((hovered ? 210 : 145) * (alpha / 255f)));

        RenderUtil.RECT.draw(matrixStack, x, y, size, size, size * 0.35f, bg);
        float iconSize = size * 0.56f;
        Fonts.ICONS.drawCenteredText(matrixStack, glyph, x + size / 2f, y + size / 2f - iconSize / 2f, iconSize, UIColors.textColor(alpha));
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
