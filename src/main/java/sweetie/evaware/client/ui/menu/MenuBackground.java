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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MenuBackground implements QuickImports {
    private static final Map<String, ProfileComponent> PROFILE_CACHE = new ConcurrentHashMap<>();

    private MenuBackground() {
    }

    public static void renderBackdrop(MatrixStack matrices, float width, float height, int mouseX, int mouseY) {
        RenderService.getInstance().updateScale();
        matrices.loadIdentity();

        float parallaxX = width > 0 ? ((mouseX / width) - 0.5f) * 10f : 0f;
        float parallaxY = height > 0 ? ((mouseY / height) - 0.5f) * 8f : 0f;

        Color darkTop = ColorUtil.lerp(new Color(9, 10, 14, 255), UIColors.primary(), 0.06f);
        Color darkBottom = new Color(11, 12, 18, 255);
        RenderUtil.GRADIENT_RECT.draw(matrices, 0f, 0f, width, height, 0f, darkTop, darkTop, darkBottom, darkBottom);

        // Aurora wash behind everything, fading into the matte base.
        Color washA = ColorUtil.setAlpha(UIColors.primary(), 22);
        Color washB = ColorUtil.setAlpha(UIColors.secondary(), 14);
        Color washNone = new Color(0, 0, 0, 0);
        RenderUtil.GRADIENT_RECT.draw(matrices, 0f, 0f, width, height * 0.62f, 0f,
                washA, washB, washNone, washNone);

        // Subtle architectural grid
        float step = 36f;
        Color gridLine = new Color(255, 255, 255, 7);
        float offsetX = ((-parallaxX % step) + step) % step;
        float offsetY = ((-parallaxY % step) + step) % step;
        for (float gx = offsetX; gx < width; gx += step) {
            RenderUtil.RECT.draw(matrices, gx, 0f, 0.7f, height, 0f, gridLine);
        }
        for (float gy = offsetY; gy < height; gy += step) {
            RenderUtil.RECT.draw(matrices, 0f, gy, width, 0.7f, 0f, gridLine);
        }

        // Faint horizon rule tinted by theme primary
        RenderUtil.RECT.draw(matrices, 0f, height * 0.5f - parallaxY * 0.3f, width, 0.75f, 0f,
                ColorUtil.setAlpha(UIColors.primary(), 18));

        EvaRenderer.getInstance().flush();
        KawaseBlurProgram.render(matrices);
    }

    public static void drawGlassCard(MatrixStack matrices, float x, float y, float w, float h, float radius, int fillAlpha, int borderAlpha) {
        float strictR = Math.min(radius, 5.5f);
        Color fill = ColorUtil.setAlpha(new Color(12, 13, 18), Math.max(210, fillAlpha));
        drawGlassCard(matrices, x, y, w, h, new Vector4f(strictR, strictR, strictR, strictR), fill, Math.max(borderAlpha, 165));
    }

    public static void drawGlassCard(MatrixStack matrices, float x, float y, float w, float h, Vector4f radius, Color fillColor, int borderAlpha) {
        if (w <= 1f || h <= 1f) return;

        // Floating shadow.
        RenderUtil.RECT.draw(matrices, x - 1f, y + 1.5f, w + 2f, h + 2f,
                new Vector4f(radius.x + 1.5f, radius.y + 1.5f, radius.z + 1.5f, radius.w + 1.5f),
                new Color(0, 0, 0, Math.max(20, (int) (fillColor.getAlpha() * 0.24f))));

        Color borderColor = ColorUtil.setAlpha(
                ColorUtil.lerp(new Color(58, 63, 84), UIColors.primary(), 0.26f),
                Math.max(110, Math.min(235, borderAlpha)));
        Vector4f outerRadius = new Vector4f(radius.x + 0.8f, radius.y + 0.8f, radius.z + 0.8f, radius.w + 0.8f);
        RenderUtil.RECT.draw(matrices, x - 0.8f, y - 0.8f, w + 1.6f, h + 1.6f, outerRadius, borderColor);

        int a = Math.max(200, fillColor.getAlpha());
        Color top = ColorUtil.setAlpha(ColorUtil.lerp(new Color(21, 23, 33), UIColors.primary(), 0.10f), a);
        Color bottom = ColorUtil.setAlpha(new Color(9, 10, 15), Math.min(248, a + 4));
        RenderUtil.GRADIENT_RECT.draw(matrices, x, y, w, h, radius, top, top, bottom, bottom);

        float capInset = Math.min(Math.max(radius.x, radius.y) * 0.85f, w * 0.18f);
        if (w > capInset * 2f + 2f) {
            int ca = Math.min(255, a);
            RenderUtil.GRADIENT_RECT.draw(matrices, x + capInset, y, w - capInset * 2f, 1.05f, 0.5f,
                    UIColors.primary(ca), UIColors.secondary(ca), UIColors.primary(ca), UIColors.secondary(ca));
        }
    }

    public static void drawGlassSurface(MatrixStack matrices, float x, float y, float w, float h, float radius, Color fillColor, Color borderColor) {
        float strictR = Math.min(radius, 5.5f);
        if (borderColor != null && borderColor.getAlpha() > 0) {
            RenderUtil.RECT.draw(matrices, x - 0.75f, y - 0.75f, w + 1.5f, h + 1.5f, strictR + 0.75f, borderColor);
        }

        Color bottom = ColorUtil.lerp(fillColor, new Color(6, 7, 11, fillColor.getAlpha()), 0.20);
        RenderUtil.GRADIENT_RECT.draw(matrices, x, y, w, h, strictR, fillColor, fillColor, bottom, bottom);

        if (w > 4f && h > 4f) {
            float hlH = Math.min(h * 0.42f, Math.max(1.2f, h * 0.12f));
            Color hlTop = new Color(255, 255, 255, Math.max(2, (int) (fillColor.getAlpha() * 0.05f)));
            Color hlBottom = new Color(255, 255, 255, 0);
            RenderUtil.GRADIENT_RECT.draw(matrices, x + 0.7f, y + 0.7f, w - 1.4f, hlH,
                    Math.min(strictR, hlH * 0.5f), hlTop, hlTop, hlBottom, hlBottom);
        }
    }

    public static void drawAccentButton(MatrixStack matrices, float x, float y, float w, float h, float radius, float hoverAnim, float alphaRatio, String label, float fontSize) {
        int a = MathHelper.clamp((int) (alphaRatio * 255f), 0, 255);
        float strictR = Math.min(radius, 5.5f);
        Color base = UIColors.primary(Math.min(255, (int) ((205 + 45 * hoverAnim) * alphaRatio)));
        Color fill = ColorUtil.interpolate(base, Color.WHITE, 0.06f * hoverAnim);
        Color second = UIColors.secondary(Math.min(255, (int) ((190 + 50 * hoverAnim) * alphaRatio)));

        RenderUtil.GRADIENT_RECT.draw(matrices, x, y, w, h, strictR, fill, second, fill, second);
        Fonts.PS_BOLD.drawCenteredText(matrices, label, x + w * 0.5f, y + h * 0.5f - fontSize * 0.5f, fontSize, UIColors.contrastText(fill, a));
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
