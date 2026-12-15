package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector2f;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.RunSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.ProjectionUtil;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Font;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.services.RenderService;

import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Real-time Browser / Spotify / Yandex Music Media Player + Custom MSDF Lyrics Orbit around player.
 */
@ModuleRegister(name = "Media Player", category = Category.RENDER)
public class MediaPlayerModule extends Module {
    @Getter private static final MediaPlayerModule instance = new MediaPlayerModule();

    public final BooleanSetting showPlayer = new BooleanSetting("Show player").value(true);
    public final BooleanSetting videoPreview = new BooleanSetting("Video preview").value(true)
            .setVisible(showPlayer::getValue);
    public final BooleanSetting aroundPlayer = new BooleanSetting("Around player").value(true);
    public final BooleanSetting orbitFirstPerson = new BooleanSetting("Orbit 1st person").value(false)
            .setVisible(aroundPlayer::getValue);
    public final ModeSetting wordFont = new ModeSetting("Word font").value("SF Pro").values("SF Pro", "Product Sans")
            .setVisible(aroundPlayer::getValue);
    public final SliderSetting orbitRadius = new SliderSetting("Orbit radius").value(1.35f).range(0.8f, 2.6f).step(0.05f)
            .setVisible(aroundPlayer::getValue);
    public final SliderSetting orbitSpeed = new SliderSetting("Orbit speed").value(1.0f).range(0.2f, 2.5f).step(0.1f)
            .setVisible(aroundPlayer::getValue);
    public final SliderSetting textScale = new SliderSetting("Text scale").value(1.0f).range(0.6f, 1.8f).step(0.05f)
            .setVisible(aroundPlayer::getValue);
    public final BooleanSetting beatPulse = new BooleanSetting("Beat pulse").value(true);

    private final RunSetting playPauseBtn = new RunSetting("Play / Pause").value(() -> MediaService.getInstance().togglePlayback());
    private final RunSetting nextTrackBtn = new RunSetting("Next track").value(() -> MediaService.getInstance().nextTrack());
    private final RunSetting prevTrackBtn = new RunSetting("Prev track").value(() -> MediaService.getInstance().previousTrack());

    public MediaPlayerModule() {
        addSettings(
                showPlayer, videoPreview, aroundPlayer, orbitFirstPerson, wordFont, orbitRadius, orbitSpeed, textScale,
                beatPulse, playPauseBtn, nextTrackBtn, prevTrackBtn
        );
        setEnabled(true);
        MediaService.getInstance().start();
    }

    @Override
    public void onEnable() {
        MediaService.getInstance().start();
    }

    @Override
    public void onEvent() {
        // Priority 10 renders before WidgetManager (priority 0) so HUD widgets stay cleanly on top.
        EventListener render2d = Render2DEvent.getInstance().subscribe(new Listener<>(10, event -> {
            renderWordsAroundPlayer(event.matrixStack());
        }));
        addEvents(render2d);
    }

    private void renderWordsAroundPlayer(MatrixStack matrixStack) {
        if (!aroundPlayer.getValue() || mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null && !(mc.currentScreen instanceof ChatScreen)) return;
        boolean firstPerson = mc.options.getPerspective().isFirstPerson();
        if (firstPerson && !orbitFirstPerson.getValue()) return;

        MediaService media = MediaService.getInstance();
        if (!media.hasMedia()) return;

        MediaService.LyricWindow lyric = media.getCurrentLyricWindow();
        String sourceText = lyric.current() != null ? lyric.current().trim() : "";
        // Strictly render real song lyrics; never fall back to video or track titles.
        if (sourceText.isEmpty()) return;

        String[] rawTokens = sourceText.split("\\s+");
        List<String> words = new ArrayList<>();
        for (String token : rawTokens) {
            if (!token.isBlank()) words.add(token);
        }
        if (words.isEmpty()) return;
        if (words.size() > 10) {
            words = words.subList(0, 10);
        }

        double px = MathUtil.interpolate((float) mc.player.lastRenderX, (float) mc.player.getX());
        double py = MathUtil.interpolate((float) mc.player.lastRenderY, (float) mc.player.getY());
        double pz = MathUtil.interpolate((float) mc.player.lastRenderZ, (float) mc.player.getZ());
        Vec3d playerCenter = new Vec3d(px, py + mc.player.getHeight() * 0.60, pz);

        Vec3d camPos = mc.getEntityRenderDispatcher().camera.getCameraPos();
        double camToPlayer = camPos.distanceTo(playerCenter);

        float beat = beatPulse.getValue() ? media.getBeatPulse() : 0f;
        double radius = (firstPerson ? Math.max(orbitRadius.getValue(), 1.65f) : orbitRadius.getValue()) + beat * 0.12;
        double timeSec = System.currentTimeMillis() / 1000.0;
        double baseAngle = timeSec * orbitSpeed.getValue() * 1.1;

        int count = words.size();
        int activeIdx = MathHelper.clamp((int) (lyric.lineProgress() * count), 0, count - 1);
        float winW = mc.getWindow().getScaledWidth();
        float winH = mc.getWindow().getScaledHeight();

        List<ProjectedWord> projectedList = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double theta = baseAngle + (2.0 * Math.PI * i) / count;
            double wx = playerCenter.x + Math.cos(theta) * radius;
            double wz = playerCenter.z + Math.sin(theta) * radius;
            double wy = playerCenter.y + Math.sin(theta * 2.0 + timeSec * 1.6) * 0.25 + beat * 0.05;

            Vec3d worldPos = new Vec3d(wx, wy, wz);
            Vector2f screen = ProjectionUtil.project(worldPos);
            if (screen.x == Float.MAX_VALUE || screen.y == Float.MAX_VALUE) continue;
            if (screen.x < -120f || screen.x > winW + 120f || screen.y < -80f || screen.y > winH + 80f) continue;

            double dist = camPos.distanceTo(worldPos);
            projectedList.add(new ProjectedWord(words.get(i), screen.x, screen.y, dist, i, i == activeIdx));
        }

        if (projectedList.isEmpty()) return;
        projectedList.sort(Comparator.comparingDouble((ProjectedWord w) -> w.distance).reversed());

        Font font = wordFont.is("Product Sans") ? Fonts.PS_BOLD : Fonts.SF_BOLD;
        float uiScale = RenderService.getInstance().getScale();

        for (ProjectedWord pw : projectedList) {
            float perspective = MathHelper.clamp(3.3f / (float) Math.max(1.15, pw.distance), 0.55f, 1.75f);
            float depthAlpha = (!firstPerson && pw.distance > camToPlayer + 0.25) ? 0.62f : 1.0f;
            float activeScale = pw.active ? (1.16f + beat * 0.12f) : 1.0f;

            float fontSize = 8.4f * textScale.getValue() * uiScale * perspective * activeScale;
            float thickness = pw.active ? 0.07f : 0.02f;
            float textW = font.getWidth(pw.word, fontSize, thickness);
            float padX = 5.0f * uiScale * perspective;
            float padY = 2.6f * uiScale * perspective;
            float pillW = textW + padX * 2f;
            float pillH = fontSize + padY * 2f;
            float pillX = pw.x - pillW / 2f;
            float pillY = pw.y - pillH / 2f;

            int alpha = MathHelper.clamp((int) (depthAlpha * (pw.active ? 255f : 220f)), 35, 255);
            Color pillBg = UIColors.widgetBlur((int) (alpha * (pw.active ? 0.85f : 0.65f)));

            RenderUtil.BLUR_RECT.draw(matrixStack, pillX, pillY, pillW, pillH, pillH * 0.46f, pillBg);

            if (pw.active) {
                float accentW = Math.max(4f, pillW * 0.52f);
                float accentH = Math.max(1f, 1.1f * uiScale * perspective);
                RenderUtil.GRADIENT_RECT.draw(matrixStack, pw.x - accentW / 2f, pillY + pillH - accentH,
                        accentW, accentH, accentH * 0.5f,
                        UIColors.primary(alpha), UIColors.secondary(alpha),
                        UIColors.primary(alpha), UIColors.secondary(alpha));
            }

            float textX = pw.x - textW / 2f;
            float textY = pw.y - fontSize / 2f;
            Color shadowCol = new Color(0, 0, 0, (int) (alpha * 0.55f));
            font.drawText(matrixStack, pw.word, textX + 0.7f * perspective, textY + 0.7f * perspective, fontSize, shadowCol, thickness);

            Color colA = pw.active
                    ? ColorUtil.interpolate(UIColors.primary(alpha), new Color(255, 255, 255, alpha), 0.35f + beat * 0.35f)
                    : UIColors.textColor(alpha);
            Color colB = pw.active
                    ? UIColors.secondary(alpha)
                    : UIColors.gradient(pw.index * 55, alpha);

            font.drawGradientText(matrixStack, pw.word, textX, textY, fontSize, colA, colB, Math.max(6f, textW / 3f), thickness);
        }
    }

    private record ProjectedWord(String word, float x, float y, double distance, int index, boolean active) {}
}
