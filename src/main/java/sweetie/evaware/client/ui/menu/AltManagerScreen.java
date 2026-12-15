package sweetie.evaware.client.ui.menu;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.auth.AltAccount;
import sweetie.evaware.api.auth.AltManager;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.api.utils.render.fonts.Icons;

import java.awt.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class AltManagerScreen extends Screen implements QuickImports {
    private enum AuthTab {
        OFFLINE("Offline"),
        MICROSOFT("Microsoft"),
        TOKEN("Token");

        private final String label;

        AuthTab(String label) {
            this.label = label;
        }
    }

    private final Screen parent;

    private final AnimationUtil openAnimation = new AnimationUtil();
    private final AnimationUtil scrollAnimation = new AnimationUtil();
    private final AnimationUtil backHover = new AnimationUtil();
    private final AnimationUtil[] tabHovers = { new AnimationUtil(), new AnimationUtil(), new AnimationUtil() };
    private final AnimationUtil primaryBtnHover = new AnimationUtil();
    private final AnimationUtil secondaryBtnHover = new AnimationUtil();
    private final AnimationUtil addOnlyBtnHover = new AnimationUtil();
    private final AnimationUtil saveCurrentBtnHover = new AnimationUtil();
    private final Map<String, AnimationUtil> rowHovers = new HashMap<>();

    private final MenuTextField searchField = new MenuTextField("Search...", 24, false, null);
    private final MenuTextField usernameField = new MenuTextField(
            "Nickname...",
            16,
            false,
            c -> (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_'
    );
    private final MenuTextField tokenField = new MenuTextField("Access token...", 2048, true, c -> c > 32 && c < 127);

    private AuthTab selectedTab = AuthTab.OFFLINE;
    private float targetScroll = 0f;
    private float maxScroll = 0f;

    private float backX, backY, backW, backH;
    private float listX, listY, listW, listH;
    private final float[][] tabRects = new float[3][4];
    private float primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH;
    private float secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH;
    private float addOnlyBtnX, addOnlyBtnY, addOnlyBtnW, addOnlyBtnH;
    private float saveCurrentBtnX, saveCurrentBtnY, saveCurrentBtnW, saveCurrentBtnH;

    private record RowBounds(AltAccount account, float x, float y, float w, float h, float starX, float starY, float starSize, float delX, float delY, float delSize) {}
    private final List<RowBounds> visibleRows = new ArrayList<>();

    private AltManagerScreen(Screen parent) {
        super(Text.of("Alt Manager"));
        this.parent = parent;
        this.usernameField.setOnEnter(() -> AltManager.getInstance().loginOffline(usernameField.getText(), true));
        this.tokenField.setOnEnter(() -> {
            AltManager.getInstance().loginWithToken(tokenField.getText());
            tokenField.setText("");
        });
    }

    public static AltManagerScreen create(Screen parent) {
        return new AltManagerScreen(parent);
    }

    @Override
    protected void init() {
        super.init();
        openAnimation.setValue(0.0);
        openAnimation.run(1.0, 420, Easing.EXPO_OUT);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        openAnimation.update();
        scrollAnimation.update();
        scrollAnimation.run(targetScroll, 280, Easing.EXPO_OUT, true);

        float openAnim = MathHelper.clamp((float) openAnimation.getValue(), 0.02f, 1f);
        int alpha = MathHelper.clamp((int) (openAnim * 255f), 0, 255);

        float sw = width;
        float sh = height;
        MatrixStack matrices = RenderUtil.matrices();

        MenuBackground.renderBackdrop(matrices, sw, sh, mouseX, mouseY);

        float panelW = MathHelper.clamp(sw * 0.80f, 368f, 548f);
        float panelH = MathHelper.clamp(sh * 0.80f, 206f, 340f);
        float panelX = (sw - panelW) * 0.5f;
        float panelY = (sh - panelH) * 0.5f + (1f - openAnim) * 14f;

        MenuBackground.drawGlassCard(matrices, panelX, panelY, panelW, panelH, 5f, (int) (232 * openAnim), (int) (210 * openAnim));

        float pad = 12f;
        float headerH = 26f;
        renderHeader(matrices, panelX, panelY, panelW, pad, headerH, mouseX, mouseY, openAnim, alpha);

        float sepY = panelY + pad + headerH + 6f;
        RenderUtil.RECT.draw(matrices, panelX + pad, sepY, panelW - pad * 2f, 0.7f, 0f, UIColors.textColor((int) (26 * openAnim)));

        float bodyY = sepY + 8f;
        float bodyH = panelY + panelH - pad - bodyY;
        float colGap = 10f;
        float contentW = panelW - pad * 2f;

        listX = panelX + pad;
        listY = bodyY;
        listW = contentW * 0.57f;
        listH = bodyH;

        float rightX = listX + listW + colGap;
        float rightW = contentW - listW - colGap;

        renderAccountsList(matrices, mouseX, mouseY, openAnim, alpha);
        renderRightPanel(matrices, rightX, bodyY, rightW, bodyH, mouseX, mouseY, openAnim, alpha);
    }

    private void renderHeader(MatrixStack matrices, float panelX, float panelY, float panelW, float pad, float headerH, int mouseX, int mouseY, float openAnim, int alpha) {
        float y = panelY + pad;
        backX = panelX + pad;
        backY = y + 3f;
        backW = 46f;
        backH = headerH - 6f;

        boolean backHovered = MouseUtil.isHovered(mouseX, mouseY, backX, backY, backW, backH);
        backHover.update();
        backHover.run(backHovered ? 1.0 : 0.0, 200, Easing.EXPO_OUT, true);
        float bh = (float) backHover.getValue();

        MenuBackground.drawGlassSurface(
                matrices, backX, backY, backW, backH, 3.5f,
                ColorUtil.setAlpha(new Color(18, 20, 28), (int) ((220 + 25 * bh) * openAnim)),
                ColorUtil.setAlpha(ColorUtil.interpolate(new Color(38, 41, 54), UIColors.primary(), bh), (int) (215 * openAnim))
        );
        Fonts.SF_MEDIUM.drawCenteredText(matrices, "< Back", backX + backW * 0.5f, backY + backH * 0.5f - 3.8f, 7.6f, UIColors.textColor(alpha));

        String title = "Alt Manager";
        float titleSize = 11.5f;
        float titleX = backX + backW + 10f;
        float titleY = y + headerH * 0.5f - titleSize * 0.5f;
        Fonts.PS_BOLD.drawText(matrices, title, titleX, titleY, titleSize, UIColors.textColor(alpha));

        int count = AltManager.getInstance().getAccounts().size();
        String countText = count + (count == 1 ? " alt" : " alts");
        float countX = titleX + Fonts.PS_BOLD.getWidth(title, titleSize) + 8f;
        float countW = Fonts.SF_REGULAR.getWidth(countText, 7f) + 10f;
        float countH = 13.5f;
        float countY = y + headerH * 0.5f - countH * 0.5f;
        RenderUtil.RECT.draw(matrices, countX, countY, countW, countH, 2.5f, ColorUtil.setAlpha(new Color(24, 27, 37), (int) (230 * openAnim)));
        Fonts.SF_REGULAR.drawCenteredText(matrices, countText, countX + countW * 0.5f, countY + countH * 0.5f - 3.5f, 7f, UIColors.inactiveTextColor(alpha));

        float searchW = MathHelper.clamp(panelW * 0.27f, 92f, 138f);
        float searchH = headerH - 5f;
        searchField.setX(panelX + panelW - pad - searchW);
        searchField.setY(y + 2.5f);
        searchField.setWidth(searchW);
        searchField.setHeight(searchH);
        searchField.render(matrices, openAnim, 7.6f);
    }

    private void renderAccountsList(MatrixStack matrices, int mouseX, int mouseY, float openAnim, int alpha) {
        MenuBackground.drawGlassSurface(
                matrices, listX, listY, listW, listH, 8f,
                UIColors.widgetBlur((int) (135 * openAnim)),
                UIColors.textColor((int) (20 * openAnim))
        );

        String query = searchField.getText().trim().toLowerCase();
        List<AltAccount> filtered = new ArrayList<>();
        for (AltAccount account : AltManager.getInstance().getAccounts()) {
            if (query.isEmpty() || account.getUsername().toLowerCase().contains(query)) {
                filtered.add(account);
            }
        }

        float innerPad = 6f;
        float rowH = 30f;
        float rowGap = 4.5f;
        float totalContentH = filtered.isEmpty() ? 0f : filtered.size() * rowH + (filtered.size() - 1) * rowGap;
        float viewH = listH - innerPad * 2f;
        maxScroll = Math.max(0f, totalContentH - viewH);
        targetScroll = MathHelper.clamp(targetScroll, 0f, maxScroll);
        float scroll = MathHelper.clamp((float) scrollAnimation.getValue(), 0f, maxScroll);

        visibleRows.clear();

        if (filtered.isEmpty()) {
            String msg = query.isEmpty() ? "No accounts saved yet" : "No accounts match \"" + query + "\"";
            Fonts.SF_REGULAR.drawCenteredText(matrices, msg, listX + listW * 0.5f, listY + listH * 0.5f - 4f, 8f, UIColors.inactiveTextColor(alpha));
            return;
        }

        ScissorUtil.start(matrices, listX + 2f, listY + 2f, listW - 4f, listH - 4f);
        float rowW = listW - innerPad * 2f;
        float curY = listY + innerPad - scroll;

        for (AltAccount account : filtered) {
            if (curY + rowH >= listY && curY <= listY + listH) {
                boolean active = AltManager.getInstance().isActive(account);
                boolean inList = MouseUtil.isHovered(mouseX, mouseY, listX, listY, listW, listH);
                boolean hovered = inList && MouseUtil.isHovered(mouseX, mouseY, listX + innerPad, curY, rowW, rowH);

                String animKey = account.getType().name() + ":" + account.getUsername();
                AnimationUtil rowAnim = rowHovers.computeIfAbsent(animKey, k -> new AnimationUtil());
                rowAnim.update();
                rowAnim.run(hovered ? 1.0 : 0.0, 180, Easing.EXPO_OUT, true);
                float hVal = (float) rowAnim.getValue();

                Color rowFill = active
                        ? ColorUtil.interpolate(UIColors.blur((int) (175 * openAnim)), UIColors.positiveColor((int) (60 * openAnim)), 0.16f + 0.10f * hVal)
                        : UIColors.blur((int) ((135 + 45 * hVal) * openAnim));
                Color rowBorder = active
                        ? UIColors.positiveColor((int) ((115 + 65 * hVal) * openAnim))
                        : UIColors.primary((int) (95 * hVal * openAnim));

                float rx = listX + innerPad;
                Color rowBottom = ColorUtil.lerp(rowFill, new Color(8, 9, 13, rowFill.getAlpha()), 0.22);
                RenderUtil.RECT.draw(matrices, rx - 0.6f, curY - 0.6f, rowW + 1.2f, rowH + 1.2f, 6.6f, rowBorder);
                RenderUtil.GRADIENT_RECT.draw(matrices, rx, curY, rowW, rowH, 6f, rowFill, rowFill, rowBottom, rowBottom);

                float headSize = 20f;
                float hx = rx + 6f;
                float hy = curY + (rowH - headSize) * 0.5f;
                Identifier skin = MenuBackground.getSkinTexture(account.getUsername(), account.getUuid());
                RenderUtil.TEXTURE_RECT.drawHead(matrices, skin, hx, hy, headSize, headSize, 1.4f, 3f, ColorUtil.setAlpha(Color.WHITE, alpha));

                float textX = hx + headSize + 7f;
                float nameSize = 8.4f;
                float subSize = 6.6f;
                Fonts.PS_MEDIUM.drawText(matrices, account.getUsername(), textX, curY + 5.5f, nameSize, UIColors.textColor(alpha));

                String typeLabel = account.getType().getLabel();
                Color typeColor = account.isOnline() ? UIColors.primary(alpha) : UIColors.inactiveTextColor(alpha);
                Fonts.SF_REGULAR.drawText(matrices, typeLabel, textX, curY + 17f, subSize, typeColor);

                if (active) {
                    float typeW = Fonts.SF_REGULAR.getWidth(typeLabel, subSize);
                    Fonts.SF_MEDIUM.drawText(matrices, "• Active", textX + typeW + 6f, curY + 17f, subSize, UIColors.positiveColor(alpha));
                }

                float iconBtnSize = 16f;
                float delX = rx + rowW - iconBtnSize - 6f;
                float delY = curY + (rowH - iconBtnSize) * 0.5f;
                boolean delHovered = inList && MouseUtil.isHovered(mouseX, mouseY, delX, delY, iconBtnSize, iconBtnSize);
                Color delBg = delHovered ? UIColors.negativeColor((int) (65 * openAnim)) : UIColors.widgetBlur((int) (130 * openAnim));
                Color delFg = delHovered ? UIColors.negativeColor(alpha) : UIColors.inactiveTextColor(alpha);
                RenderUtil.RECT.draw(matrices, delX, delY, iconBtnSize, iconBtnSize, 4.5f, delBg);
                Fonts.ICONS.drawCenteredText(matrices, Icons.TRASH.getLetter(), delX + iconBtnSize * 0.5f, delY + iconBtnSize * 0.5f - 4f, 8f, delFg);

                float starX = delX - iconBtnSize - 4f;
                float starY = delY;
                boolean starHovered = inList && MouseUtil.isHovered(mouseX, mouseY, starX, starY, iconBtnSize, iconBtnSize);
                Color starBg = account.isFavorite()
                        ? UIColors.middleColor((int) ((45 + 30 * (starHovered ? 1 : 0)) * openAnim))
                        : UIColors.widgetBlur((int) ((110 + 40 * (starHovered ? 1 : 0)) * openAnim));
                Color starFg = account.isFavorite() ? UIColors.middleColor(alpha) : UIColors.inactiveTextColor(alpha);
                RenderUtil.RECT.draw(matrices, starX, starY, iconBtnSize, iconBtnSize, 4.5f, starBg);
                Fonts.PS_BOLD.drawCenteredText(matrices, "*", starX + iconBtnSize * 0.5f, starY + iconBtnSize * 0.5f - 3.5f, 10f, starFg);

                visibleRows.add(new RowBounds(account, rx, curY, rowW, rowH, starX, starY, iconBtnSize, delX, delY, iconBtnSize));
            }
            curY += rowH + rowGap;
        }
        ScissorUtil.stop(matrices);
    }

    private void renderRightPanel(MatrixStack matrices, float x, float y, float w, float h, int mouseX, int mouseY, float openAnim, int alpha) {
        float sessionH = 42f;
        MenuBackground.drawGlassSurface(
                matrices, x, y, w, sessionH, 4f,
                ColorUtil.setAlpha(new Color(16, 18, 25), (int) (228 * openAnim)),
                ColorUtil.setAlpha(new Color(38, 41, 54), (int) (210 * openAnim))
        );

        String activeName = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        UUID activeUuid = mc.getSession() != null ? mc.getSession().getUuidOrNull() : null;
        AltAccount.AccountType activeType = AltManager.getInstance().getCurrentSessionType();

        float headSize = 26f;
        Identifier skin = MenuBackground.getSkinTexture(activeName, activeUuid);
        RenderUtil.TEXTURE_RECT.drawHead(matrices, skin, x + 8f, y + (sessionH - headSize) * 0.5f, headSize, headSize, 1.8f, 4f, ColorUtil.setAlpha(Color.WHITE, alpha));

        float infoX = x + 8f + headSize + 8f;
        Fonts.SF_REGULAR.drawText(matrices, "Active Session", infoX, y + 6.5f, 6.8f, UIColors.inactiveTextColor(alpha));
        Fonts.PS_BOLD.drawText(matrices, activeName, infoX, y + 16f, 9.2f, UIColors.textColor(alpha));
        Color typeCol = activeType == AltAccount.AccountType.OFFLINE ? UIColors.inactiveTextColor(alpha) : UIColors.positiveColor(alpha);
        Fonts.SF_MEDIUM.drawText(matrices, activeType.getLabel(), infoX, y + 28f, 7f, typeCol);

        float tabY = y + sessionH + 7f;
        float tabH = 19f;
        float tabGap = 4f;
        float tabW = (w - tabGap * 2f) / 3f;
        AuthTab[] tabs = AuthTab.values();

        for (int i = 0; i < tabs.length; i++) {
            float tx = x + i * (tabW + tabGap);
            tabRects[i][0] = tx;
            tabRects[i][1] = tabY;
            tabRects[i][2] = tabW;
            tabRects[i][3] = tabH;

            boolean selected = selectedTab == tabs[i];
            boolean hovered = MouseUtil.isHovered(mouseX, mouseY, tx, tabY, tabW, tabH);
            tabHovers[i].update();
            tabHovers[i].run(selected ? 1.0 : (hovered ? 0.45 : 0.0), 180, Easing.EXPO_OUT, true);
            float tAnim = (float) tabHovers[i].getValue();

            Color fill = selected
                    ? UIColors.primary((int) (205 * openAnim))
                    : ColorUtil.interpolate(ColorUtil.setAlpha(new Color(18, 20, 28), (int) (225 * openAnim)), UIColors.primary((int) (110 * openAnim)), tAnim);
            Color border = ColorUtil.setAlpha(ColorUtil.interpolate(new Color(38, 41, 54), UIColors.primary(), selected ? 1f : tAnim), (int) (215 * openAnim));
            MenuBackground.drawGlassSurface(matrices, tx, tabY, tabW, tabH, 3.5f, fill, border);

            Color txtColor = selected ? UIColors.contrastText(fill, alpha) : UIColors.textColor(alpha);
            Fonts.PS_MEDIUM.drawCenteredText(matrices, tabs[i].label, tx + tabW * 0.5f, tabY + tabH * 0.5f - 3.8f, 7.6f, txtColor);
        }

        float statusH = 20f;
        float formY = tabY + tabH + 7f;
        float formH = Math.max(60f, y + h - statusH - 6f - formY);

        MenuBackground.drawGlassSurface(
                matrices, x, formY, w, formH, 4f,
                ColorUtil.setAlpha(new Color(16, 18, 25), (int) (225 * openAnim)),
                ColorUtil.setAlpha(new Color(36, 39, 52), (int) (205 * openAnim))
        );

        renderAuthTabContent(matrices, x + 8f, formY + 8f, w - 16f, formH - 16f, mouseX, mouseY, openAnim, alpha);
        renderStatusBanner(matrices, x, y + h - statusH, w, statusH, openAnim, alpha);
    }

    private void renderAuthTabContent(MatrixStack matrices, float x, float y, float w, float h, int mouseX, int mouseY, float openAnim, int alpha) {
        primaryBtnW = 0f;
        secondaryBtnW = 0f;
        addOnlyBtnW = 0f;
        saveCurrentBtnW = 0f;

        float btnH = MathHelper.clamp(h * 0.26f, 20f, 24f);
        float gap = 6f;

        switch (selectedTab) {
            case OFFLINE -> {
                Fonts.SF_MEDIUM.drawText(matrices, "Cracked / Offline Login", x, y, 7.6f, UIColors.textColor(alpha));

                float fieldH = MathHelper.clamp(h * 0.25f, 20f, 24f);
                usernameField.setX(x);
                usernameField.setY(y + 12f);
                usernameField.setWidth(w);
                usernameField.setHeight(fieldH);
                usernameField.render(matrices, openAnim, 8f);

                float row1Y = y + 12f + fieldH + gap;
                float halfW = (w - gap) * 0.5f;

                primaryBtnX = x;
                primaryBtnY = row1Y;
                primaryBtnW = halfW;
                primaryBtnH = btnH;
                boolean pHover = MouseUtil.isHovered(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
                primaryBtnHover.update();
                primaryBtnHover.run(pHover ? 1.0 : 0.0, 180, Easing.EXPO_OUT, true);
                MenuBackground.drawAccentButton(matrices, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH, 6f, (float) primaryBtnHover.getValue(), openAnim, "Login", 8f);

                secondaryBtnX = x + halfW + gap;
                secondaryBtnY = row1Y;
                secondaryBtnW = halfW;
                secondaryBtnH = btnH;
                drawSecondaryButton(matrices, secondaryBtnHover, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH, "Random", mouseX, mouseY, openAnim, alpha);

                float row2Y = row1Y + btnH + gap;
                if (row2Y + 18f <= y + h + 2f) {
                    float smallH = Math.min(19f, btnH - 2f);
                    addOnlyBtnX = x;
                    addOnlyBtnY = row2Y;
                    addOnlyBtnW = halfW;
                    addOnlyBtnH = smallH;
                    drawSecondaryButton(matrices, addOnlyBtnHover, addOnlyBtnX, addOnlyBtnY, addOnlyBtnW, addOnlyBtnH, "Add Only", mouseX, mouseY, openAnim, alpha);

                    saveCurrentBtnX = x + halfW + gap;
                    saveCurrentBtnY = row2Y;
                    saveCurrentBtnW = halfW;
                    saveCurrentBtnH = smallH;
                    drawSecondaryButton(matrices, saveCurrentBtnHover, saveCurrentBtnX, saveCurrentBtnY, saveCurrentBtnW, saveCurrentBtnH, "Save Current", mouseX, mouseY, openAnim, alpha);
                }
            }
            case MICROSOFT -> {
                Fonts.SF_MEDIUM.drawText(matrices, "Microsoft OAuth2", x, y, 8f, UIColors.textColor(alpha));
                Fonts.SF_REGULAR.drawText(matrices, "Opens your browser to sign in", x, y + 13f, 7.2f, UIColors.inactiveTextColor(alpha));
                Fonts.SF_REGULAR.drawText(matrices, "Supports licensed servers & skins", x, y + 23f, 7.2f, UIColors.inactiveTextColor(alpha));

                boolean busy = AltManager.getInstance().isAuthenticating();
                primaryBtnX = x;
                primaryBtnY = y + h - btnH;
                primaryBtnW = w;
                primaryBtnH = btnH;

                boolean pHover = MouseUtil.isHovered(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
                primaryBtnHover.update();
                primaryBtnHover.run(pHover ? 1.0 : 0.0, 180, Easing.EXPO_OUT, true);
                float hv = (float) primaryBtnHover.getValue();

                if (busy) {
                    Color fill = UIColors.negativeColor((int) ((160 + 60 * hv) * openAnim));
                    MenuBackground.drawGlassSurface(matrices, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH, 6f, fill, UIColors.negativeColor(alpha));
                    Fonts.PS_BOLD.drawCenteredText(matrices, "Cancel Login", primaryBtnX + primaryBtnW * 0.5f, primaryBtnY + primaryBtnH * 0.5f - 4f, 8f, ColorUtil.setAlpha(Color.WHITE, alpha));
                } else {
                    MenuBackground.drawAccentButton(matrices, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH, 6f, hv, openAnim, "Login with Microsoft", 8f);
                }
            }
            case TOKEN -> {
                Fonts.SF_MEDIUM.drawText(matrices, "Minecraft Access Token", x, y, 7.6f, UIColors.textColor(alpha));
                Fonts.SF_REGULAR.drawText(matrices, "Paste bearer token (Ctrl+V)", x, y + 11f, 6.8f, UIColors.inactiveTextColor(alpha));

                float fieldH = MathHelper.clamp(h * 0.25f, 20f, 24f);
                tokenField.setX(x);
                tokenField.setY(y + 23f);
                tokenField.setWidth(w);
                tokenField.setHeight(fieldH);
                tokenField.render(matrices, openAnim, 8f);

                primaryBtnX = x;
                primaryBtnY = y + 23f + fieldH + gap;
                primaryBtnW = w;
                primaryBtnH = btnH;
                boolean pHover = MouseUtil.isHovered(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
                primaryBtnHover.update();
                primaryBtnHover.run(pHover ? 1.0 : 0.0, 180, Easing.EXPO_OUT, true);
                MenuBackground.drawAccentButton(matrices, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH, 6f, (float) primaryBtnHover.getValue(), openAnim, "Login with Token", 8f);
            }
        }
    }

    private void drawSecondaryButton(MatrixStack matrices, AnimationUtil anim, float x, float y, float w, float h, String label, int mouseX, int mouseY, float openAnim, int alpha) {
        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, x, y, w, h);
        anim.update();
        anim.run(hovered ? 1.0 : 0.0, 180, Easing.EXPO_OUT, true);
        float hv = (float) anim.getValue();

        MenuBackground.drawGlassSurface(
                matrices, x, y, w, h, 6f,
                UIColors.blur((int) ((150 + 55 * hv) * openAnim)),
                UIColors.primary((int) ((28 + 110 * hv) * openAnim))
        );
        Fonts.PS_MEDIUM.drawCenteredText(matrices, label, x + w * 0.5f, y + h * 0.5f - 3.7f, 7.4f, UIColors.textColor(alpha));
    }

    private void renderStatusBanner(MatrixStack matrices, float x, float y, float w, float h, float openAnim, int alpha) {
        AltManager mgr = AltManager.getInstance();
        String msg = mgr.getStatusMessage();
        if (msg == null || msg.isEmpty()) {
            msg = "Ready";
        }
        Color accent = switch (mgr.getStatusKind()) {
            case SUCCESS -> UIColors.positiveColor(alpha);
            case ERROR -> UIColors.negativeColor(alpha);
            case INFO -> UIColors.inactiveTextColor(alpha);
        };
        MenuBackground.drawGlassSurface(
                matrices, x, y, w, h, 6f,
                UIColors.widgetBlur((int) (145 * openAnim)),
                ColorUtil.setAlpha(accent, (int) (75 * openAnim))
        );
        Fonts.SF_REGULAR.drawWrap(
                matrices, msg, x + 7f, y + h * 0.5f - 3.5f, w - 14f, 7f,
                accent, 14f, Duration.ofSeconds(3), Duration.ofSeconds(1)
        );
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();

        searchField.mouseClicked(mx, my, click.button());
        if (selectedTab == AuthTab.OFFLINE) {
            usernameField.mouseClicked(mx, my, click.button());
            tokenField.setFocused(false);
        } else if (selectedTab == AuthTab.TOKEN) {
            tokenField.mouseClicked(mx, my, click.button());
            usernameField.setFocused(false);
        } else {
            usernameField.setFocused(false);
            tokenField.setFocused(false);
        }

        if (click.button() == 0) {
            if (MouseUtil.isHovered(mx, my, backX, backY, backW, backH)) {
                close();
                return true;
            }

            AuthTab[] tabs = AuthTab.values();
            for (int i = 0; i < tabs.length; i++) {
                float[] r = tabRects[i];
                if (MouseUtil.isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                    selectedTab = tabs[i];
                    return true;
                }
            }

            if (MouseUtil.isHovered(mx, my, listX, listY, listW, listH)) {
                for (RowBounds row : visibleRows) {
                    if (MouseUtil.isHovered(mx, my, row.delX, row.delY, row.delSize, row.delSize)) {
                        AltManager.getInstance().remove(row.account);
                        return true;
                    }
                    if (MouseUtil.isHovered(mx, my, row.starX, row.starY, row.starSize, row.starSize)) {
                        AltManager.getInstance().toggleFavorite(row.account);
                        return true;
                    }
                    if (MouseUtil.isHovered(mx, my, row.x, row.y, row.w, row.h)) {
                        AltManager.getInstance().login(row.account);
                        return true;
                    }
                }
            }

            if (primaryBtnW > 0 && MouseUtil.isHovered(mx, my, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH)) {
                handlePrimaryAction();
                return true;
            }
            if (secondaryBtnW > 0 && MouseUtil.isHovered(mx, my, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH)) {
                AltManager.getInstance().loginRandomOffline();
                return true;
            }
            if (addOnlyBtnW > 0 && MouseUtil.isHovered(mx, my, addOnlyBtnX, addOnlyBtnY, addOnlyBtnW, addOnlyBtnH)) {
                String clean = usernameField.getText().trim().replaceAll("[^A-Za-z0-9_]", "");
                if (clean.length() >= 3) {
                    AltManager.getInstance().addOrUpdate(AltAccount.offline(clean));
                    usernameField.setText("");
                }
                return true;
            }
            if (saveCurrentBtnW > 0 && MouseUtil.isHovered(mx, my, saveCurrentBtnX, saveCurrentBtnY, saveCurrentBtnW, saveCurrentBtnH)) {
                if (mc.getSession() != null) {
                    String name = mc.getSession().getUsername();
                    UUID uuid = mc.getSession().getUuidOrNull();
                    String tok = mc.getSession().getAccessToken();
                    AltAccount current = (tok != null && tok.length() > 20)
                            ? AltAccount.token(name, uuid, tok)
                            : AltAccount.offline(name);
                    AltManager.getInstance().addOrUpdate(current);
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void handlePrimaryAction() {
        switch (selectedTab) {
            case OFFLINE -> {
                AltManager.getInstance().loginOffline(usernameField.getText(), true);
                usernameField.setText("");
            }
            case MICROSOFT -> AltManager.getInstance().startMicrosoftLogin();
            case TOKEN -> {
                AltManager.getInstance().loginWithToken(tokenField.getText());
                tokenField.setText("");
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (MouseUtil.isHovered(mouseX, mouseY, listX, listY, listW, listH)) {
            targetScroll = MathHelper.clamp((float) (targetScroll - verticalAmount * 18.0), 0f, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (searchField.keyPressed(input.key(), input.modifiers())) return true;
        if (selectedTab == AuthTab.OFFLINE && usernameField.keyPressed(input.key(), input.modifiers())) return true;
        if (selectedTab == AuthTab.TOKEN && tokenField.keyPressed(input.key(), input.modifiers())) return true;

        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        char ch = (char) input.codepoint();
        if (searchField.charTyped(ch)) return true;
        if (selectedTab == AuthTab.OFFLINE && usernameField.charTyped(ch)) return true;
        if (selectedTab == AuthTab.TOKEN && tokenField.charTyped(ch)) return true;
        return super.charTyped(input);
    }

    @Override
    public void close() {
        mc.setScreen(parent != null ? parent : CustomMainMenuScreen.getInstance());
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
    @Override public boolean shouldPause() { return false; }
    @Override protected void applyBlur(DrawContext context) {}
}
