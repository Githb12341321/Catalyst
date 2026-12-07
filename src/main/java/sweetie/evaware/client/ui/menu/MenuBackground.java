package sweetie.evaware.client.ui.menu;

import net.minecraft.client.texture.PlayerSkinCache;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector4f;
import sweetie.evaware.api.auth.UUIDUtils;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.KawaseBlurProgram;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.client.features.modules.render.InterfaceModule;
import sweetie.evaware.client.services.RenderService;

import java.awt.*;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MenuBackground implements QuickImports {
    private static final int PARTICLE_COUNT = 30;
    private static final float[] PARTICLE_X = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_Y = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_SPEED = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_SIZE = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_ALPHA = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_PHASE = new float[PARTICLE_COUNT];

    private static final Map<String, ProfileComponent> PROFILE_CACHE = new ConcurrentHashMap<>();

    static {
        Random random = new Random(1337L);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            PARTICLE_X[i] = random.nextFloat();
            PARTICLE_Y[i] = random.nextFloat();
            PARTICLE_SPEED[i] = 0.008f + random.nextFloat() * 0.018f;
            PARTICLE_SIZE[i] = 1.4f + random.nextFloat() * 2.6f;
            PARTICLE_ALPHA[i] = 0.16f + random.nextFloat() * 0.34f;
            PARTICLE_PHASE[i] = random.nextFloat() * 6.283185f;
        }
    }

    private MenuBackground() {
    }

    public static void renderBackdrop(MatrixStack matrices, float width, float height, int mouseX, int mouseY) {
        RenderService.getInstance().updateScale();
        matrices.loadIdentity();

        double timeSec = (System.currentTimeMillis() % 1_000_000L) / 1000.0;
        float parallaxX = width > 0 ? ((mouseX / width) - 0.5f) * 26f : 0f;
        float parallaxY = height > 0 ? ((mouseY / height) - 0.5f) * 18f : 0f;

        Color bg = UIColors.backgroundBlur();
        Color darkTop = new Color(
                Math.max(8, (int) (bg.getRed() * 0.36f)),
                Math.max(8, (int) (bg.getGreen() * 0.34f)),
                Math.max(14, (int) (bg.getBlue() * 0.42f)),
                255
        );
        Color darkBottom = new Color(
                Math.max(6, (int) (bg.getRed() * 0.22f)),
                Math.max(6, (int) (bg.getGreen() * 0.20f)),
                Math.max(12, (int) (bg.getBlue() * 0.30f)),
                255
        );

        RenderUtil.GRADIENT_RECT.draw(matrices, 0f, 0f, width, height, 0f, darkTop, darkTop, darkBottom, darkBottom);

        Color p = UIColors.primary();
        Color s = UIColors.secondary();

        drawGlowOrb(matrices,
                width * 0.24f + (float) Math.sin(timeSec * 0.35) * (width * 0.08f) - parallaxX * 0.7f,
                height * 0.28f + (float) Math.cos(timeSec * 0.28) * (height * 0.07f) - parallaxY * 0.7f,
                Math.min(width, height) * 0.42f,
                p, 62);

        drawGlowOrb(matrices,
                width * 0.76f + (float) Math.cos(timeSec * 0.30) * (width * 0.08f) + parallaxX * 0.5f,
                height * 0.72f + (float) Math.sin(timeSec * 0.33) * (height * 0.07f) + parallaxY * 0.5f,
                Math.min(width, height) * 0.46f,
                s, 54);

        drawGlowOrb(matrices,
                width * 0.52f + (float) Math.sin(timeSec * 0.22 + 1.4) * (width * 0.10f) - parallaxX * 0.35f,
                height * 0.50f + (float) Math.cos(timeSec * 0.24 + 0.8) * (height * 0.09f) - parallaxY * 0.35f,
                Math.min(width, height) * 0.34f,
                ColorUtil.interpolate(p, s, 0.5f), 34);

        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (float) timeSec;
            float px = ((PARTICLE_X[i] + t * PARTICLE_SPEED[i] * 0.35f) % 1.0f) * width - parallaxX * (0.2f + PARTICLE_SIZE[i] * 0.1f);
            float py = ((PARTICLE_Y[i] + (float) Math.sin(t * 0.7f + PARTICLE_PHASE[i]) * 0.025f - t * PARTICLE_SPEED[i] * 0.5f) % 1.0f);
            if (py < 0f) py += 1.0f;
            py *= height;
            py -= parallaxY * (0.2f + PARTICLE_SIZE[i] * 0.1f);

            float pulse = 0.65f + 0.35f * (float) Math.sin(t * 1.9f + PARTICLE_PHASE[i]);
            int alpha = MathHelper.clamp((int) (PARTICLE_ALPHA[i] * pulse * 255f), 8, 170);
            Color particleColor = ColorUtil.setAlpha(i % 2 == 0 ? p : UIColors.textColor(), alpha);
            float sz = PARTICLE_SIZE[i];
            RenderUtil.RECT.draw(matrices, px, py, sz, sz, sz * 0.5f, particleColor);
        }

        EvaRenderer.getInstance().flush();
        KawaseBlurProgram.render(matrices);
    }

    private static void drawGlowOrb(MatrixStack matrices, float cx, float cy, float size, Color color, int maxAlpha) {
        for (int layer = 0; layer < 3; layer++) {
            float factor = 1.0f - layer * 0.26f;
            float s = size * factor;
            int alpha = (int) (maxAlpha * (0.38f + layer * 0.31f));
            RenderUtil.RECT.draw(matrices, cx - s * 0.5f, cy - s * 0.5f, s, s, s * 0.5f, ColorUtil.setAlpha(color, alpha));
        }
    }

    public static void drawGlassCard(MatrixStack matrices, float x, float y, float w, float h, float radius, int fillAlpha, int borderAlpha) {
        drawGlassCard(matrices, x, y, w, h, new Vector4f(radius, radius, radius, radius), UIColors.blur(fillAlpha), borderAlpha);
    }

    public static void drawGlassCard(MatrixStack matrices, float x, float y, float w, float h, Vector4f radius, Color fillColor, int borderAlpha) {
        if (borderAlpha > 0) {
            Color borderColor = ColorUtil.setAlpha(ColorUtil.interpolate(UIColors.textColor(), UIColors.primary(), 0.45f), borderAlpha);
            Vector4f outerRadius = new Vector4f(radius.x + 0.8f, radius.y + 0.8f, radius.z + 0.8f, radius.w + 0.8f);
            RenderUtil.RECT.draw(matrices, x - 0.8f, y - 0.8f, w + 1.6f, h + 1.6f, outerRadius, borderColor);
        }

        if (KawaseBlurProgram.fbos.isEmpty() || InterfaceModule.getGlassy() >= 0.99f) {
            RenderUtil.RECT.draw(matrices, x, y, w, h, radius, fillColor);
        } else {
            RenderUtil.BLUR_RECT.draw(matrices, x, y, w, h, radius, fillColor);
        }
    }

    public static void drawGlassSurface(MatrixStack matrices, float x, float y, float w, float h, float radius, Color fillColor, Color borderColor) {
        if (borderColor != null && borderColor.getAlpha() > 0) {
            RenderUtil.RECT.draw(matrices, x - 0.75f, y - 0.75f, w + 1.5f, h + 1.5f, radius + 0.75f, borderColor);
        }

        if (KawaseBlurProgram.fbos.isEmpty() || InterfaceModule.getGlassy() >= 0.99f) {
            RenderUtil.RECT.draw(matrices, x, y, w, h, radius, fillColor);
        } else {
            RenderUtil.BLUR_RECT.draw(matrices, x, y, w, h, radius, fillColor);
        }
    }

    public static void drawAccentButton(MatrixStack matrices, float x, float y, float w, float h, float radius, float hoverAnim, float alphaRatio, String label, float fontSize) {
        int a = MathHelper.clamp((int) (alphaRatio * 255f), 0, 255);
        Color p = UIColors.primary(Math.min(255, (int) ((195 + 55 * hoverAnim) * alphaRatio)));
        Color s = UIColors.secondary(Math.min(255, (int) ((185 + 65 * hoverAnim) * alphaRatio)));
        Color p2 = ColorUtil.interpolate(p, Color.WHITE, 0.14f * hoverAnim);
        Color s2 = ColorUtil.interpolate(s, Color.WHITE, 0.10f * hoverAnim);

        RenderUtil.GRADIENT_RECT.draw(matrices, x, y, w, h, radius, p2, s2, s2, p2);
        Fonts.PS_BOLD.drawCenteredText(matrices, label, x + w * 0.5f, y + h * 0.5f - fontSize * 0.5f, fontSize, ColorUtil.setAlpha(Color.WHITE, a));
    }

    public static Identifier getSkinTexture(String username, UUID uuid) {
        UUID safeUuid = uuid != null ? uuid : UUIDUtils.generateOfflinePlayerUuid(username != null ? username : "Steve");
        try {
            if (username != null && !username.isBlank() && mc.getPlayerSkinCache() != null) {
                ProfileComponent component = PROFILE_CACHE.computeIfAbsent(username, ProfileComponent::ofDynamic);
                PlayerSkinCache.Entry entry = mc.getPlayerSkinCache().get(component);
                if (entry != null && entry.getTextures() != null && entry.getTextures().body() != null) {
                    Identifier path = entry.getTextures().body().texturePath();
                    if (path != null) return path;
                }
            }
        } catch (Exception ignored) {
        }
        return DefaultSkinHelper.getSkinTextures(safeUuid).body().texturePath();
    }
}
