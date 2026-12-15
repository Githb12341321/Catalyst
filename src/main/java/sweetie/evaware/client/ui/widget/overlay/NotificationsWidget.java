package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import sweetie.evaware.api.utils.animation.FadeTimeline;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.ui.widget.Widget;

import java.util.concurrent.ConcurrentLinkedDeque;

public class NotificationsWidget extends Widget {
    private static final long FADE_IN = 240_000_000L;
    private static final long FADE_OUT = 360_000_000L;
    private static final class Notice {
        final String text;
        final long created;
        private volatile long exitStarted = Long.MAX_VALUE;
        private volatile float exitFrom = 1f;

        Notice(String text, long created) { this.text = text; this.created = created; }
        float opacity(long now) {
            float natural = FadeTimeline.opacity(now - created, LIFETIME, FADE_IN, FADE_OUT);
            long exit = exitStarted;
            return exit == Long.MAX_VALUE ? natural
                    : Math.min(natural, exitFrom * (1f - FadeTimeline.smooth((now - exit) / (double) FADE_OUT)));
        }
        boolean leaving(long now) { return exitStarted != Long.MAX_VALUE || now - created >= LIFETIME - FADE_OUT; }
        boolean finished(long now) { return now - created >= LIFETIME || (exitStarted != Long.MAX_VALUE && now - exitStarted >= FADE_OUT); }
        synchronized void dismiss(long now) {
            if (leaving(now)) return;
            exitFrom = opacity(now);
            exitStarted = now;
        }
    }
    private static final ConcurrentLinkedDeque<Notice> NOTICES = new ConcurrentLinkedDeque<>();
    private static final long LIFETIME = 3_000_000_000L;
    private ClientWorld renderedWorld;

    public NotificationsWidget() {
        super(314f, 253f);
        setDefaultAnchor(.46f, .66f);
        setEnabled(true);
    }

    @Override public String getName() { return "Notifications"; }

    public static void push(String text) {
        long now = System.nanoTime();
        NOTICES.removeIf(notice -> notice.finished(now));
        NOTICES.addLast(new Notice(text, now));
        int visible = 0;
        var iterator = NOTICES.descendingIterator();
        while (iterator.hasNext()) {
            Notice notice = iterator.next();
            if (!notice.leaving(now) && ++visible > 4) notice.dismiss(now);
        }
    }

    @Override
    public void render(MatrixStack matrices) {
        if (mc.player == null || mc.world == null) {
            NOTICES.clear(); renderedWorld = null; return;
        }
        if (renderedWorld != null && renderedWorld != mc.world) NOTICES.clear();
        renderedWorld = mc.world;
        long now = System.nanoTime();
        NOTICES.removeIf(notice -> notice.finished(now));
        float y = getDraggable().getY();
        float maxWidth = scaled(72f);
        int rows = 0;
        for (Notice notice : NOTICES) {
            float remaining = Math.max(0f, 1f - (now - notice.created) / (float) LIFETIME);
            float opacity = notice.opacity(now);
            maxWidth = Math.max(maxWidth, drawNotice(matrices, notice.text, y, remaining, opacity));
            y += scaled(16f) * opacity;
            rows++;
        }
        if (rows == 0 && mc.currentScreen instanceof ChatScreen) {
            maxWidth = drawNotice(matrices, "функция Aura включена", y, .75f, 1f);
            y += scaled(16f);
            rows = 1;
        }
        getDraggable().setWidth(maxWidth);
        getDraggable().setHeight(Math.max(0f, y - getDraggable().getY()));
    }

    private float drawNotice(MatrixStack matrices, String text, float y, float remaining, float opacity) {
        float font = scaled(5f);
        float width = getMediumFont().getWidth(text, font) + scaled(25f);
        float x = getDraggable().getX() + scaled(7f) * (1f - opacity);
        y += scaled(3f) * (1f - opacity);
        int alpha = Math.max(0, Math.min(255, Math.round(opacity * 255f)));
        if (alpha <= 1) return width;
        drawHudCard(matrices, x, y, width, scaled(14f), scaled(4f), alpha, false);
        sweetie.evaware.api.utils.render.fonts.Fonts.ICONS.drawText(matrices, "V", x + scaled(4f), y + scaled(4.5f), scaled(5.5f), hudAccent(alpha));
        getMediumFont().drawText(matrices, text, x + scaled(13f), y + scaled(4.5f), font, hudText(alpha));
        float cx = x + width - scaled(5.5f);
        float cy = y + scaled(7f);
        for (int i = 0; i < 24; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 12;
            float dot = scaled(.65f);
            RenderUtil.RECT.draw(matrices, cx + (float) Math.cos(angle) * scaled(2f),
                    cy + (float) Math.sin(angle) * scaled(2f), dot, dot, dot / 2f,
                    hudAccent(i / 24f <= remaining ? alpha : alpha / 5));
        }
        return width;
    }
}
