package sweetie.evaware.client.ui.menu;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.auth.AltAccount;
import sweetie.evaware.api.auth.AltManager;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.configs.ThemeManager;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.api.utils.render.fonts.Icons;
import sweetie.evaware.client.ui.theme.Theme;
import sweetie.evaware.client.ui.theme.ThemeEditor;
import sweetie.evaware.client.ui.theme.ThemeSelectable;

import java.awt.*;
import java.util.List;
import java.util.UUID;

public class CustomMainMenuScreen extends Screen implements QuickImports {
    @Getter private static final CustomMainMenuScreen instance = new CustomMainMenuScreen();
    @Getter @Setter private static boolean useVanillaMenu = false;

    private final AnimationUtil openAnimation = new AnimationUtil();
    private final AnimationUtil profileHover = new AnimationUtil();
    private final AnimationUtil themeHover = new AnimationUtil();
    private final AnimationUtil vanillaHover = new AnimationUtil();
    private final AnimationUtil[] buttonHovers = {
            new AnimationUtil(),
            new AnimationUtil(),
            new AnimationUtil(),
            new AnimationUtil(),
            new AnimationUtil()
    };

    private float profileX, profileY, profileW, profileH;
    private float themeX, themeY, themeW, themeH;
    private float vanillaX, vanillaY, vanillaW, vanillaH;
    private final float[][] buttonRects = new float[5][4];

    private CustomMainMenuScreen() {
        super(Text.of(ClientInfo.NAME));
    }

    @Override
    protected void init() {
        super.init();
        openAnimation.setValue(0.0);
        openAnimation.run(1.0, 480, Easing.EXPO_OUT);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        openAnimation.update();
        float openAnim = MathHelper.clamp((float) openAnimation.getValue(), 0.02f, 1f);
        int alpha = MathHelper.clamp((int) (openAnim * 255f), 0, 255);

        float sw = width;
        float sh = height;
        MatrixStack matrices = RenderUtil.matrices();

        MenuBackground.renderBackdrop(matrices, sw, sh, mouseX, mouseY);

        renderTopLeftProfile(matrices, mouseX, mouseY, openAnim, alpha);
        renderTopRightTheme(matrices, sw, mouseX, mouseY, openAnim, alpha);
        renderTopRightVanilla(matrices, mouseX, mouseY, openAnim, alpha);
        renderCenterMenu(matrices, sw, sh, mouseX, mouseY, openAnim, alpha);
        renderFooter(matrices, sw, sh, alpha);
    }

    private void renderTopLeftProfile(MatrixStack matrices, int mouseX, int mouseY, float openAnim, int alpha) {
        String username = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        UUID uuid = mc.getSession() != null ? mc.getSession().getUuidOrNull() : null;
        AltAccount.AccountType sessionType = AltManager.getInstance().getCurrentSessionType();

        float fontSize = 8.5f;
        float subSize = 6.8f;
        float headSize = 20f;
        float padX = 8f;
        float padY = 6f;

        float nameW = Fonts.PS_MEDIUM.getWidth(username, fontSize);
        float typeW = Fonts.SF_REGULAR.getWidth(sessionType.getLabel(), subSize);

        profileX = 12f;
        profileY = 12f - (1f - openAnim) * 10f;
        profileW = padX * 2f + headSize + 7f + Math.max(nameW, typeW) + 4f;
        profileH = headSize + padY * 2f;

        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, profileX, profileY, profileW, profileH);
        profileHover.update();
        profileHover.run(hovered ? 1.0 : 0.0, 200, Easing.EXPO_OUT, true);
        float hover = (float) profileHover.getValue();

        Color fill = ColorUtil.setAlpha(new Color(14, 15, 21), (int) ((215 + 25 * hover) * openAnim));
        Color border = ColorUtil.setAlpha(
                ColorUtil.interpolate(new Color(38, 41, 54), UIColors.primary(), hover),
                (int) ((185 + 60 * hover) * openAnim)
        );
        MenuBackground.drawGlassSurface(matrices, profileX, profileY, profileW, profileH, 3.5f, fill, border);

        Identifier skin = MenuBackground.getSkinTexture(username, uuid);
        RenderUtil.TEXTURE_RECT.drawHead(matrices, skin, profileX + padX, profileY + padY, headSize, headSize, 1.5f, 2f, ColorUtil.setAlpha(Color.WHITE, alpha));

        float textX = profileX + padX + headSize + 7f;
        float nameY = profileY + padY + 1.5f;
        float typeY = nameY + fontSize + 2.5f;
        Color typeColor = sessionType == AltAccount.AccountType.OFFLINE
                ? UIColors.inactiveTextColor(alpha)
                : UIColors.positiveColor(alpha);

        Fonts.PS_MEDIUM.drawText(matrices, username, textX, nameY, fontSize, UIColors.textColor(alpha));
        Fonts.SF_REGULAR.drawText(matrices, sessionType.getLabel(), textX, typeY, subSize, typeColor);
    }

    private void renderTopRightTheme(MatrixStack matrices, float sw, int mouseX, int mouseY, float openAnim, int alpha) {
        Theme theme = ThemeEditor.getInstance().getCurrentTheme();
        String label = "Theme: " + (theme != null ? theme.getName() : ClientInfo.NAME);
        float fontSize = 8f;
        float padX = 10f;
        float padY = 6.5f;

        themeW = Fonts.SF_MEDIUM.getWidth(label, fontSize) + padX * 2f + 12f;
        themeH = fontSize + padY * 2f;
        themeX = sw - themeW - 12f;
        themeY = 12f - (1f - openAnim) * 10f;

        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, themeX, themeY, themeW, themeH);
        themeHover.update();
        themeHover.run(hovered ? 1.0 : 0.0, 200, Easing.EXPO_OUT, true);
        float hover = (float) themeHover.getValue();

        Color fill = ColorUtil.setAlpha(new Color(14, 15, 21), (int) ((215 + 25 * hover) * openAnim));
        Color border = ColorUtil.setAlpha(
                ColorUtil.interpolate(new Color(38, 41, 54), UIColors.primary(), hover),
                (int) ((185 + 60 * hover) * openAnim)
        );
        MenuBackground.drawGlassSurface(matrices, themeX, themeY, themeW, themeH, 3.5f, fill, border);

        float dotSize = 5.5f;
        RenderUtil.RECT.draw(
                matrices,
                themeX + padX,
                themeY + themeH * 0.5f - dotSize * 0.5f,
                dotSize,
                dotSize,
                1.5f,
                UIColors.primary(alpha)
        );
        Fonts.SF_MEDIUM.drawText(matrices, label, themeX + padX + dotSize + 5f, themeY + padY, fontSize, UIColors.textColor(alpha));
    }

    private void renderTopRightVanilla(MatrixStack matrices, int mouseX, int mouseY, float openAnim, int alpha) {
        String label = "Vanilla GUI";
        float fontSize = 8f;
        float padX = 10f;
        float padY = 6.5f;

        vanillaW = Fonts.SF_MEDIUM.getWidth(label, fontSize) + padX * 2f;
        vanillaH = fontSize + padY * 2f;
        vanillaX = themeX - vanillaW - 6f;
        vanillaY = themeY;

        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, vanillaX, vanillaY, vanillaW, vanillaH);
        vanillaHover.update();
        vanillaHover.run(hovered ? 1.0 : 0.0, 200, Easing.EXPO_OUT, true);
        float hover = (float) vanillaHover.getValue();

        Color fill = ColorUtil.setAlpha(new Color(14, 15, 21), (int) ((215 + 25 * hover) * openAnim));
        Color border = ColorUtil.setAlpha(
                ColorUtil.interpolate(new Color(38, 41, 54), UIColors.primary(), hover),
                (int) ((185 + 60 * hover) * openAnim)
        );
        MenuBackground.drawGlassSurface(matrices, vanillaX, vanillaY, vanillaW, vanillaH, 3.5f, fill, border);
        Fonts.SF_MEDIUM.drawText(matrices, label, vanillaX + padX, vanillaY + padY, fontSize, UIColors.textColor(alpha));
    }

    private void renderCenterMenu(MatrixStack matrices, float sw, float sh, int mouseX, int mouseY, float openAnim, int alpha) {
        float cardW = MathHelper.clamp(sw * 0.30f, 198f, 248f);
        float pad = 14f;
        float btnH = MathHelper.clamp(sh * 0.082f, 23f, 29f);
        float gap = 6f;
        float headerH = 38f;
        float cardH = pad + headerH + gap + btnH * 4f + gap * 3f + pad;

        float cardX = (sw - cardW) * 0.5f;
        float cardY = (sh - cardH) * 0.5f + (1f - openAnim) * 14f;
        float round = 5f;

        MenuBackground.drawGlassCard(matrices, cardX, cardY, cardW, cardH, round, (int) (232 * openAnim), (int) (210 * openAnim));

        float titleSize = 18.0f;
        float subSize = 7.0f;
        String brand = ClientInfo.NAME;
        float brandW = Fonts.PS_BOLD.getWidth(brand, titleSize);
        float iconSize = 16.0f;
        float brandGap = 6f;
        float totalBrandW = iconSize + brandGap + brandW;
        float titleX = cardX + cardW * 0.5f;
        float brandStartX = titleX - totalBrandW * 0.5f;
        float titleY = cardY + pad + 1f;
        RenderUtil.TEXTURE_RECT.draw(
                matrices,
                brandStartX,
                titleY + 1.5f,
                iconSize,
                iconSize,
                0.5f,
                UIColors.gradient(0, alpha),
                0f, 0f, 1f, 1f,
                FileUtil.getImage("interface/logo")
        );
        Fonts.PS_BOLD.drawGradientText(matrices, brand, brandStartX + iconSize + brandGap, titleY, titleSize,
                ColorUtil.setAlpha(Color.WHITE, alpha), UIColors.primary(alpha), titleSize * 1.6f, 0f);

        String subtitle = "Minecraft 1.21.11  /  v" + ClientInfo.VERSION;
        Fonts.SF_REGULAR.drawCenteredText(matrices, subtitle, titleX, titleY + titleSize + 3.5f, subSize, UIColors.inactiveTextColor(alpha));

        RenderUtil.RECT.draw(matrices, cardX + pad, cardY + pad + headerH, cardW - pad * 2f, 0.75f, 0f,
                ColorUtil.setAlpha(new Color(36, 39, 52), alpha));

        float innerX = cardX + pad;
        float innerW = cardW - pad * 2f;
        float curY = cardY + pad + headerH + gap;

        drawMenuButton(matrices, 0, innerX, curY, innerW, btnH, Icons.SINGLEPLAYER, "Singleplayer", null, false, mouseX, mouseY, openAnim, alpha);
        curY += btnH + gap;

        drawMenuButton(matrices, 1, innerX, curY, innerW, btnH, Icons.MULTIPLAYER, "Multiplayer", null, false, mouseX, mouseY, openAnim, alpha);
        curY += btnH + gap;

        String currentUser = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        drawMenuButton(matrices, 2, innerX, curY, innerW, btnH, Icons.DOCUMENT, "Alt Manager", currentUser, false, mouseX, mouseY, openAnim, alpha);
        curY += btnH + gap;

        float halfW = (innerW - gap) * 0.5f;
        drawMenuButton(matrices, 3, innerX, curY, halfW, btnH, Icons.OPTIONS, "Options", null, false, mouseX, mouseY, openAnim, alpha);
        drawMenuButton(matrices, 4, innerX + halfW + gap, curY, halfW, btnH, Icons.QUIT, "Quit", null, true, mouseX, mouseY, openAnim, alpha);
    }

    private void drawMenuButton(
            MatrixStack matrices,
            int index,
            float x, float y, float w, float h,
            Icons icon,
            String label,
            String badge,
            boolean danger,
            int mouseX, int mouseY,
            float openAnim, int alpha
    ) {
        buttonRects[index][0] = x;
        buttonRects[index][1] = y;
        buttonRects[index][2] = w;
        buttonRects[index][3] = h;

        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, x, y, w, h);
        buttonHovers[index].update();
        buttonHovers[index].run(hovered ? 1.0 : 0.0, 200, Easing.EXPO_OUT, true);
        float hover = (float) buttonHovers[index].getValue();

        float round = 3.5f;
        Color accent = danger ? UIColors.negativeColor() : UIColors.primary();
        Color baseFill = ColorUtil.setAlpha(new Color(18, 20, 28), (int) (235 * openAnim));
        Color hoveredFill = ColorUtil.interpolate(baseFill, ColorUtil.setAlpha(new Color(28, 31, 44), (int) (245 * openAnim)), hover);
        Color border = ColorUtil.setAlpha(
                ColorUtil.interpolate(new Color(38, 41, 54), accent, 0.7f * hover),
                (int) ((195 + 55 * hover) * openAnim)
        );

        MenuBackground.drawGlassSurface(matrices, x, y, w, h, round, hoveredFill, border);

        if (hover > 0.03f) {
            float barH = h * (0.45f + 0.25f * hover);
            RenderUtil.RECT.draw(
                    matrices,
                    x,
                    y + h * 0.5f - barH * 0.5f,
                    1.6f,
                    barH,
                    0f,
                    ColorUtil.setAlpha(accent, (int) (235 * hover * openAnim))
            );
        }

        float fontSize = MathHelper.clamp(h * 0.34f, 7.8f, 9.5f);
        float iconSize = fontSize * 1.12f;
        float padX = 10f;
        Color iconColor = ColorUtil.interpolate(UIColors.inactiveTextColor(alpha), ColorUtil.setAlpha(accent, alpha), 0.25f + 0.75f * hover);
        Color textColor = ColorUtil.interpolate(UIColors.textColor(alpha), Color.WHITE, 0.35f * hover);

        if (badge != null && !badge.isEmpty()) {
            Fonts.ICONS.drawText(matrices, icon.getLetter(), x + padX, y + h * 0.5f - iconSize * 0.5f, iconSize, iconColor);
            Fonts.PS_MEDIUM.drawText(matrices, label, x + padX + iconSize + 6f, y + h * 0.5f - fontSize * 0.5f, fontSize, textColor);

            float badgeSize = fontSize * 0.80f;
            float badgeTextW = Fonts.SF_REGULAR.getWidth(badge, badgeSize);
            float badgePadX = 5f;
            float badgeW = badgeTextW + badgePadX * 2f + 1f;
            float badgeH = badgeSize + 4.5f;
            float maxBadgeW = w * 0.42f;
            if (badgeW > maxBadgeW) {
                badgeW = maxBadgeW;
            }
            float bx = x + w - badgeW - 7f;
            float by = y + h * 0.5f - badgeH * 0.5f;
            RenderUtil.RECT.draw(matrices, bx, by, badgeW, badgeH, 2.5f, ColorUtil.setAlpha(new Color(26, 29, 40), (int) (230 * openAnim)));
            Fonts.SF_REGULAR.drawWrap(matrices, badge, bx + badgePadX, by + badgeH * 0.5f - badgeSize * 0.5f, badgeW - badgePadX * 2f, badgeSize, UIColors.inactiveTextColor(alpha), 12f, java.time.Duration.ofSeconds(2), java.time.Duration.ofSeconds(1));
        } else {
            float iconW = Fonts.ICONS.getWidth(icon.getLetter(), iconSize);
            float labelW = Fonts.PS_MEDIUM.getWidth(label, fontSize);
            float totalW = iconW + 5.5f + labelW;
            float startX = x + (w - totalW) * 0.5f;
            Fonts.ICONS.drawText(matrices, icon.getLetter(), startX, y + h * 0.5f - iconSize * 0.5f, iconSize, iconColor);
            Fonts.PS_MEDIUM.drawText(matrices, label, startX + iconW + 5.5f, y + h * 0.5f - fontSize * 0.5f, fontSize, textColor);
        }
    }

    private void renderFooter(MatrixStack matrices, float sw, float sh, int alpha) {
        String currentUser = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        String footer = ClientInfo.NAME + " " + ClientInfo.VERSION + "  /  " + currentUser;
        Fonts.SF_REGULAR.drawCenteredText(matrices, footer, sw * 0.5f, sh - 15f, 7f, UIColors.inactiveTextColor((int) (alpha * 0.78f)));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mx = click.x();
            double my = click.y();

            if (MouseUtil.isHovered(mx, my, profileX, profileY, profileW, profileH)) {
                mc.setScreen(AltManagerScreen.create(this));
                return true;
            }

            if (MouseUtil.isHovered(mx, my, themeX, themeY, themeW, themeH)) {
                cycleTheme();
                return true;
            }

            if (MouseUtil.isHovered(mx, my, vanillaX, vanillaY, vanillaW, vanillaH)) {
                useVanillaMenu = true;
                mc.setScreen(new TitleScreen(false));
                return true;
            }

            for (int i = 0; i < buttonRects.length; i++) {
                float[] r = buttonRects[i];
                if (MouseUtil.isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                    handleButtonClick(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void handleButtonClick(int index) {
        switch (index) {
            case 0 -> mc.setScreen(new SelectWorldScreen(this));
            case 1 -> mc.setScreen(new MultiplayerScreen(this));
            case 2 -> mc.setScreen(AltManagerScreen.create(this));
            case 3 -> mc.setScreen(new OptionsScreen(this, mc.options));
            case 4 -> mc.scheduleStop();
        }
    }

    private void cycleTheme() {
        ThemeEditor editor = ThemeEditor.getInstance();
        if (editor.getThemeSelectables().size() <= 1) {
            ThemeManager.getInstance().refresh();
        }
        List<ThemeSelectable> selectables = editor.getThemeSelectables();
        if (selectables.isEmpty()) return;

        Theme current = editor.getCurrentTheme();
        int currentIndex = 0;
        for (int i = 0; i < selectables.size(); i++) {
            Theme t = selectables.get(i).getTheme();
            if (t != null && current != null && t.getName().equalsIgnoreCase(current.getName())) {
                currentIndex = i;
                break;
            }
        }
        Theme next = selectables.get((currentIndex + 1) % selectables.size()).getTheme();
        if (next != null) {
            editor.setCurrentTheme(next);
            ThemeManager.getInstance().saveLastSelected(next);
        }
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
    @Override public boolean shouldPause() { return false; }
    @Override protected void applyBlur(DrawContext context) {}
}
