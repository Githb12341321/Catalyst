package sweetie.evaware.client.ui.clickgui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.backend.KeyStorage;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.services.RenderService;
import sweetie.evaware.client.ui.clickgui.module.ModuleComponent;
import sweetie.evaware.client.ui.clickgui.module.SettingComponent;
import sweetie.evaware.client.ui.theme.ThemeEditor;

import java.awt.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rich-inspired 3-column CS ClickGUI view (sidebar, module list, settings inspector)
 * styled with the active client theme colors.
 */
public class CSClickGuiView implements QuickImports {
    private Category selectedCategory = Category.COMBAT;
    private ModuleComponent selectedModule = null;

    private double listScroll = 0.0;
    private float totalListHeight = 0f;
    private final AnimationUtil listScrollAnim = new AnimationUtil();

    private double inspScroll = 0.0;
    private float totalInspHeight = 0f;
    private final AnimationUtil inspScrollAnim = new AnimationUtil();

    private final Map<Category, AnimationUtil> tabAnimations = new EnumMap<>(Category.class);
    private final Map<Category, float[]> tabBounds = new EnumMap<>(Category.class);
    private final List<RowBound> rowBounds = new ArrayList<>();
    private final ClickGuiStyleUtil.SwitcherBounds switcherBounds = new ClickGuiStyleUtil.SwitcherBounds();

    private float winX, winY, winW, winH;
    private float sidebarW, headerX, headerY, headerW, headerH;
    private float midX, bodyY, midW, bodyH;
    private float inspX, inspW, inspHeaderH, inspBodyY, inspBodyH;
    private float searchX, searchY, searchW, searchH;
    private float clearX, clearY, clearW, clearH;
    private float themeBtnX, themeBtnY, themeBtnW, themeBtnH;
    private float mediaBtnX, mediaBtnY, mediaBtnW, mediaBtnH;
    private float statusPillX, statusPillY, statusPillW, statusPillH;

    private float dragOffsetX = 0f;
    private float dragOffsetY = 0f;
    private boolean dragging = false;
    private float dragStartMouseX, dragStartMouseY, dragBaseX, dragBaseY;

    private record RowBound(
            float x, float y, float w, float h,
            float gearX, float gearY, float gearW, float gearH,
            ModuleComponent card
    ) {}

    public CSClickGuiView() {
        for (Category c : Category.values()) {
            AnimationUtil anim = new AnimationUtil();
            anim.setValue(c == selectedCategory ? 1.0 : 0.0);
            tabAnimations.put(c, anim);
            tabBounds.put(c, new float[4]);
        }
    }

    public void render(
            DrawContext context,
            List<Panel> panels,
            int mouseX,
            int mouseY,
            float delta,
            float openAnim,
            int fullAlpha
    ) {
        listScrollAnim.update();
        listScrollAnim.run(listScroll, 300, Easing.EXPO_OUT);
        inspScrollAnim.update();
        inspScrollAnim.run(inspScroll, 300, Easing.EXPO_OUT);

        float s = RenderService.getInstance().getScale();
        float windowW = mc.getWindow().getScaledWidth();
        float windowH = mc.getWindow().getScaledHeight();

        ThemeEditor themeEditor = ThemeEditor.getInstance();
        float themeOpen = (float) themeEditor.getOpenAnimation().getValue();
        float availRight = themeEditor.getX() + themeEditor.getWidth() + 10f * s;
        float maxWinW = windowW - 20f * s - themeOpen * Math.max(0f, availRight - 10f * s);
        winW = Math.min(Math.max(240f * s, maxWinW), 495f * s);
        winH = Math.min(windowH - 22f * s, 294f * s);

        float centeredWinX = (windowW - winW) * 0.5f;
        float shiftedWinX = availRight + Math.max(0f, (windowW - availRight - winW) * 0.5f);
        float baseWinX = centeredWinX + (shiftedWinX - centeredWinX) * themeOpen;
        float baseWinY = (windowH - winH) * 0.5f;

        if (dragging) {
            dragOffsetX = (mouseX - dragStartMouseX) + dragBaseX;
            dragOffsetY = (mouseY - dragStartMouseY) + dragBaseY;
            float clampedX = MathHelper.clamp(baseWinX + dragOffsetX, 6f * s, Math.max(6f * s, windowW - winW - 6f * s));
            float clampedY = MathHelper.clamp(baseWinY + dragOffsetY, 6f * s, Math.max(6f * s, windowH - winH - 6f * s));
            dragOffsetX = clampedX - baseWinX;
            dragOffsetY = clampedY - baseWinY;
        }

        winX = baseWinX + dragOffsetX;
        winY = baseWinY + dragOffsetY;

        MatrixStack ms = RenderUtil.matrices();
        float popScale = 0.94f + 0.06f * openAnim;
        RenderUtil.OTHER.scaleStart(ms, winX + winW * 0.5f, winY + winH * 0.5f, popScale);

        float round = 8.0f * s;
        Color outerBorder = ColorUtil.lerp(new Color(58, 63, 84), UIColors.primary(), 0.26f);
        RenderUtil.RECT.draw(ms, winX - 1.6f, winY + 1.6f, winW + 3.2f, winH + 3.2f, round + 1.8f,
                new Color(0, 0, 0, (int) (fullAlpha * 0.28f)));
        RenderUtil.RECT.draw(ms, winX, winY, winW, winH, round,
                ColorUtil.setAlpha(outerBorder, (int) (fullAlpha * 0.64f)));
        RenderUtil.BLUR_RECT.draw(ms, winX + 0.9f, winY + 0.9f, winW - 1.8f, winH - 1.8f,
                Math.max(0f, round - 0.7f), UIColors.blur(fullAlpha));

        Color shellTop = ColorUtil.setAlpha(ColorUtil.lerp(new Color(21, 23, 33), UIColors.primary(), 0.10f),
                (int) (fullAlpha * 0.94f));
        Color shellBottom = ColorUtil.setAlpha(new Color(9, 10, 15), (int) (fullAlpha * 0.95f));
        RenderUtil.GRADIENT_RECT.draw(ms, winX + 0.9f, winY + 0.9f, winW - 1.8f, winH - 1.8f,
                Math.max(0f, round - 0.7f), shellTop, shellTop, shellBottom, shellBottom);

        float capInset = Math.min(round * 0.85f, winW * 0.18f);
        if (winW > capInset * 2f + 2f) {
            RenderUtil.GRADIENT_RECT.draw(ms, winX + capInset, winY, winW - capInset * 2f, 1.1f * s, 0.55f * s,
                    UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha),
                    UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha));
        }

        sidebarW = Math.min(104f * s, winW * 0.23f);

        renderSidebar(ms, panels, mouseX, mouseY, s, fullAlpha);
        renderTopHeader(ms, mouseX, mouseY, s, fullAlpha);

        float contentLeft = winX + sidebarW + 6f * s;
        float contentW = winW - sidebarW - 13f * s;
        float colGap = 6.0f * s;
        bodyY = headerY + headerH + 6f * s;
        bodyH = winY + winH - bodyY - 7f * s;

        midX = contentLeft;
        midW = (contentW - colGap) * 0.46f;
        inspX = midX + midW + colGap;
        inspW = contentW - colGap - midW;

        List<ModuleComponent> visibleCards = collectVisibleCards(panels);
        resolveSelectedModule(visibleCards);

        renderModuleListColumn(ms, visibleCards, mouseX, mouseY, s, openAnim, fullAlpha);
        renderInspectorColumn(context, ms, mouseX, mouseY, delta, s, openAnim, fullAlpha);

        // Top subtle theme accent strip
        float topLineW = winW * 0.45f;
        RenderUtil.GRADIENT_RECT.draw(ms, winX + (winW - topLineW) * 0.5f, winY, topLineW, 1.2f * s, 0.6f * s,
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha),
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha));

        RenderUtil.OTHER.scaleStop(ms);
    }

    private void renderSidebar(MatrixStack ms, List<Panel> panels, int mouseX, int mouseY, float s, int fullAlpha) {
        // Sidebar vertical hairline divider
        RenderUtil.RECT.draw(ms, winX + sidebarW, winY + 7f * s, 0.7f, winH - 14f * s, 0f,
                new Color(255, 255, 255, (int) (fullAlpha * 0.09f)));

        float pad = 6.5f * s;
        float innerW = sidebarW - pad * 2f;
        float sx = winX + pad;

        // 1) Profile Card at top
        float profY = winY + 7f * s;
        float profH = 33f * s;
        ClickGuiStyleUtil.drawBorderedBox(ms, sx, profY, innerW, profH, 5.0f * s, 0.7f,
                new Color(17, 18, 27, (int) (fullAlpha * 0.92f)),
                new Color(255, 255, 255, (int) (fullAlpha * 0.11f)));
        RenderUtil.GRADIENT_RECT.draw(ms, sx + 0.7f, profY + 0.7f, innerW - 1.4f, profH * 0.65f, 4.4f * s,
                UIColors.primary((int) (fullAlpha * 0.16f)), UIColors.secondary((int) (fullAlpha * 0.12f)),
                new Color(0, 0, 0, 0), new Color(0, 0, 0, 0));

        String user = mc.getSession() != null && mc.getSession().getUsername() != null
                ? mc.getSession().getUsername()
                : "Player";
        String initial = user.isEmpty() ? "E" : user.substring(0, 1).toUpperCase(Locale.ROOT);

        float avD = 19f * s;
        float avX = sx + 5.5f * s;
        float avY = profY + (profH - avD) * 0.5f;
        RenderUtil.GRADIENT_RECT.draw(ms, avX, avY, avD, avD, avD * 0.5f,
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha),
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha));
        RenderUtil.RECT.draw(ms, avX + 1.1f, avY + 1.1f, avD - 2.2f, avD - 2.2f, (avD - 2.2f) * 0.5f,
                new Color(18, 19, 29, fullAlpha));
        float initFont = 8.0f * s;
        Fonts.SF_BOLD.drawCenteredText(ms, initial, avX + avD * 0.5f, avY + (avD - initFont) * 0.5f,
                initFont, UIColors.textColor(fullAlpha));

        float dotD = 4.6f * s;
        RenderUtil.RECT.draw(ms, avX + avD - dotD + 0.4f, avY + avD - dotD + 0.4f, dotD, dotD, dotD * 0.5f,
                new Color(14, 15, 22, fullAlpha));
        RenderUtil.RECT.draw(ms, avX + avD - dotD + 1.1f, avY + avD - dotD + 1.1f, dotD - 1.4f, dotD - 1.4f,
                (dotD - 1.4f) * 0.5f, UIColors.positiveColor(fullAlpha));

        float nameX = avX + avD + 5.5f * s;
        float nameW = Math.max(12f, sx + innerW - nameX - 4f * s);
        float nameFont = 6.8f * s;
        float subFont = 5.5f * s;
        Fonts.SF_SEMIBOLD.drawWrap(ms, user, nameX, profY + 8.5f * s, nameW, nameFont,
                UIColors.textColor(fullAlpha), 12f * s, Duration.ofMillis(2600), Duration.ofMillis(400));
        Fonts.SF_MEDIUM.drawText(ms, ClientInfo.NAME, nameX, profY + 18.0f * s, subFont,
                UIColors.primary((int) (fullAlpha * 0.90f)));

        // 2) Section divider: "Categories"
        float secY = profY + profH + 8.5f * s;
        float secFont = 5.4f * s;
        String secText = "Categories";
        float secW = Fonts.SF_MEDIUM.getWidth(secText, secFont);
        float lineW = Math.max(4f, (innerW - secW - 8f * s) * 0.5f);
        float midSecY = secY + secFont * 0.5f;
        RenderUtil.RECT.draw(ms, sx, midSecY, lineW, 0.6f, 0f, new Color(255, 255, 255, (int) (fullAlpha * 0.08f)));
        RenderUtil.RECT.draw(ms, sx + innerW - lineW, midSecY, lineW, 0.6f, 0f,
                new Color(255, 255, 255, (int) (fullAlpha * 0.08f)));
        Fonts.SF_MEDIUM.drawCenteredText(ms, secText, sx + innerW * 0.5f, secY, secFont,
                UIColors.inactiveTextColor((int) (fullAlpha * 0.78f)));

        // 3) Category Tabs
        float tabY = secY + 10.5f * s;
        float tabH = 19.5f * s;
        float tabGap = 2.5f * s;

        for (int i = 0; i < Category.values().length; i++) {
            Category cat = Category.values()[i];
            float ty = tabY + i * (tabH + tabGap);
            float[] b = tabBounds.get(cat);
            b[0] = sx;
            b[1] = ty;
            b[2] = innerW;
            b[3] = tabH;

            boolean active = cat == selectedCategory;
            boolean hovered = MouseUtil.isHovered(mouseX, mouseY, sx, ty, innerW, tabH);

            AnimationUtil anim = tabAnimations.get(cat);
            anim.update();
            anim.run(active ? 1.0 : 0.0, 220, Easing.EXPO_OUT);
            float a = (float) anim.getValue();

            Color tabBg = ColorUtil.lerp(
                    new Color(20, 22, 32, (int) (fullAlpha * (hovered ? 0.65f : 0.0f))),
                    ColorUtil.setAlpha(ColorUtil.lerp(new Color(24, 26, 40), UIColors.primary(), 0.26f),
                            (int) (fullAlpha * 0.88f)),
                    a
            );
            RenderUtil.RECT.draw(ms, sx, ty, innerW, tabH, 4.0f * s, tabBg);

            if (a > 0.04f) {
                float dotR = 2.6f * s * a;
                RenderUtil.RECT.draw(ms, sx + 4.0f * s, ty + (tabH - dotR) * 0.5f, dotR, dotR, dotR * 0.5f,
                        UIColors.primary((int) (fullAlpha * a)));
            }

            Color iconCol = ColorUtil.lerp(
                    hovered ? UIColors.textColor(fullAlpha) : UIColors.inactiveTextColor(fullAlpha),
                    UIColors.primary(fullAlpha),
                    a
            );
            ClickGuiStyleUtil.drawCategoryIcon(ms, cat, sx + 12.5f * s, ty + tabH * 0.5f, 6.4f * s, iconCol);

            float textFont = 7.0f * s;
            Color textCol = ColorUtil.lerp(
                    hovered ? UIColors.textColor(fullAlpha) : UIColors.inactiveTextColor(fullAlpha),
                    UIColors.textColor(fullAlpha),
                    a
            );
            (a > 0.5f ? Fonts.SF_SEMIBOLD : Fonts.SF_MEDIUM)
                    .drawText(ms, cat.getLabel(), sx + 19.5f * s, ty + (tabH - textFont) * 0.5f, textFont, textCol);

            long activeCount = countActiveModules(panels, cat);
            if (activeCount > 0) {
                String badge = String.valueOf(activeCount);
                float badgeFont = 5.4f * s;
                float bw = Math.max(9.5f * s, Fonts.SF_MEDIUM.getWidth(badge, badgeFont) + 4.5f * s);
                float bh = badgeFont + 2.2f * s;
                float bx = sx + innerW - bw - 3.5f * s;
                float by = ty + (tabH - bh) * 0.5f;
                Color badgeBg = ColorUtil.lerp(
                        new Color(28, 30, 44, (int) (fullAlpha * 0.85f)),
                        UIColors.tintedSurface(UIColors.primary(), 0.28f, (int) (fullAlpha * 0.94f)),
                        a
                );
                RenderUtil.RECT.draw(ms, bx, by, bw, bh, bh * 0.45f, badgeBg);
                Fonts.SF_MEDIUM.drawCenteredText(ms, badge, bx + bw * 0.5f, by + (bh - badgeFont) * 0.5f,
                        badgeFont, a > 0.5f ? UIColors.textColor(fullAlpha) : UIColors.inactiveTextColor(fullAlpha));
            }
        }

        // 4) Bottom Sidebar Controls: Switcher [ Panel | CS ] + Themes / Media
        float bottomY = winY + winH - 7f * s;
        float switchH = 15.0f * s;
        float switchY = bottomY - switchH;
        ClickGuiStyleUtil.drawStyleSwitcherFullWidth(ms, sx, switchY, innerW, switchH, s,
                mouseX, mouseY, fullAlpha, switcherBounds);

        float rowH = 14.5f * s;
        float rowY = switchY - 3.5f * s - rowH;
        float halfW = (innerW - 3.0f * s) * 0.5f;
        float btnFont = 6.1f * s;

        ThemeEditor themeEditor = ThemeEditor.getInstance();
        themeBtnX = sx;
        themeBtnY = rowY;
        themeBtnW = halfW;
        themeBtnH = rowH;
        boolean themeHover = MouseUtil.isHovered(mouseX, mouseY, themeBtnX, themeBtnY, themeBtnW, themeBtnH);
        Color themeFill = themeEditor.isOpen()
                ? UIColors.tintedSurface(UIColors.primary(), 0.26f, (int) (fullAlpha * 0.96f))
                : new Color(20, 22, 32, (int) (fullAlpha * (themeHover ? 0.95f : 0.84f)));
        Color themeBorder = themeEditor.isOpen()
                ? UIColors.primary((int) (fullAlpha * 0.85f))
                : new Color(255, 255, 255, (int) (fullAlpha * (themeHover ? 0.22f : 0.11f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, themeBtnX, themeBtnY, themeBtnW, themeBtnH, 3.6f * s, 0.6f, themeFill, themeBorder);
        Fonts.SF_MEDIUM.drawCenteredText(ms, "Themes", themeBtnX + themeBtnW * 0.5f,
                themeBtnY + (themeBtnH - btnFont) * 0.5f, btnFont, UIColors.textColor(fullAlpha));

        MediaService media = MediaService.getInstance();
        mediaBtnX = sx + halfW + 3.0f * s;
        mediaBtnY = rowY;
        mediaBtnW = halfW;
        mediaBtnH = rowH;
        boolean mediaHover = MouseUtil.isHovered(mouseX, mouseY, mediaBtnX, mediaBtnY, mediaBtnW, mediaBtnH);
        Color mediaFill = media.isPlaying()
                ? UIColors.tintedSurface(UIColors.secondary(), 0.26f, (int) (fullAlpha * 0.96f))
                : new Color(20, 22, 32, (int) (fullAlpha * (mediaHover ? 0.95f : 0.84f)));
        Color mediaBorder = media.isPlaying()
                ? UIColors.secondary((int) (fullAlpha * 0.82f))
                : new Color(255, 255, 255, (int) (fullAlpha * (mediaHover ? 0.22f : 0.11f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, mediaBtnX, mediaBtnY, mediaBtnW, mediaBtnH, 3.6f * s, 0.6f, mediaFill, mediaBorder);
        Fonts.SF_MEDIUM.drawCenteredText(ms, media.isPlaying() ? "♪ On" : "♪ Media", mediaBtnX + mediaBtnW * 0.5f,
                mediaBtnY + (mediaBtnH - btnFont) * 0.5f, btnFont, UIColors.textColor(fullAlpha));

        float footDivY = rowY - 5.5f * s;
        RenderUtil.RECT.draw(ms, sx, footDivY, innerW, 0.6f, 0f,
                new Color(255, 255, 255, (int) (fullAlpha * 0.08f)));
    }

    private void renderTopHeader(MatrixStack ms, int mouseX, int mouseY, float s, int fullAlpha) {
        headerX = winX + sidebarW + 6f * s;
        headerY = winY + 7f * s;
        headerW = winW - sidebarW - 13f * s;
        headerH = 26f * s;

        ClickGuiStyleUtil.drawBorderedBox(ms, headerX, headerY, headerW, headerH, 5.0f * s, 0.7f,
                new Color(16, 17, 25, (int) (fullAlpha * 0.86f)),
                new Color(255, 255, 255, (int) (fullAlpha * 0.10f)));

        String searchQuery = ScreenClickGUI.getInstance().getSearchQuery();
        boolean searching = searchQuery != null && !searchQuery.isBlank();
        String title = searching ? "Search Results" : selectedCategory.getLabel();

        float titleSize = 8.8f * s;
        Fonts.SF_BOLD.drawText(ms, title, headerX + 10f * s, headerY + (headerH - titleSize) * 0.5f,
                titleSize, UIColors.textColor(fullAlpha));

        searchW = Math.min(138f * s, headerW * 0.44f);
        searchH = 16.5f * s;
        searchX = headerX + headerW - searchW - 5.5f * s;
        searchY = headerY + (headerH - searchH) * 0.5f;

        boolean focused = ScreenClickGUI.getInstance().isSearchFocused();
        Color searchBorder = focused
                ? UIColors.primary((int) (fullAlpha * 0.80f))
                : new Color(255, 255, 255, (int) (fullAlpha * 0.13f));
        Color searchFill = new Color(11, 12, 19, (int) (fullAlpha * 0.94f));
        ClickGuiStyleUtil.drawBorderedBox(ms, searchX, searchY, searchW, searchH, 3.6f * s, 0.7f, searchFill, searchBorder);

        float searchFont = 6.3f * s;
        boolean showCursor = focused && (System.currentTimeMillis() / 500L) % 2L == 0L;
        String shown = (searchQuery == null || searchQuery.isEmpty())
                ? (focused ? "|" : "Search Modules...")
                : (searchQuery + (showCursor ? "|" : ""));
        Color queryCol = (searchQuery == null || searchQuery.isEmpty()) && !focused
                ? UIColors.inactiveTextColor(fullAlpha)
                : UIColors.textColor(fullAlpha);

        float rightCtrlW = 14f * s;
        ScissorUtil.start(ms, searchX + 4f * s, searchY, Math.max(1f, searchW - rightCtrlW - 6f * s), searchH);
        Fonts.SF_MEDIUM.drawText(ms, shown, searchX + 6f * s, searchY + (searchH - searchFont) * 0.5f,
                searchFont, queryCol);
        ScissorUtil.stop(ms);

        clearW = 0f;
        if (searchQuery != null && !searchQuery.isEmpty()) {
            clearW = 11f * s;
            clearH = searchH;
            clearX = searchX + searchW - clearW - 2f * s;
            clearY = searchY;
            Fonts.SF_BOLD.drawCenteredText(ms, "×", clearX + clearW * 0.5f, clearY + (clearH - searchFont) * 0.5f,
                    searchFont + 0.6f * s, UIColors.inactiveTextColor(fullAlpha));
        } else {
            float iconX = searchX + searchW - 9.0f * s;
            float iconY = searchY + searchH * 0.5f;
            ClickGuiStyleUtil.drawSearchIcon(ms, iconX, iconY, 6.2f * s,
                    UIColors.inactiveTextColor(fullAlpha), searchFill);
        }
    }

    private void renderModuleListColumn(
            MatrixStack ms,
            List<ModuleComponent> visibleCards,
            int mouseX,
            int mouseY,
            float s,
            float openAnim,
            int fullAlpha
    ) {
        ClickGuiStyleUtil.drawBorderedBox(ms, midX, bodyY, midW, bodyH, 5.5f * s, 0.7f,
                new Color(14, 15, 23, (int) (fullAlpha * 0.78f)),
                new Color(255, 255, 255, (int) (fullAlpha * 0.09f)));

        rowBounds.clear();
        float pad = 5.0f * s;
        float rowH = 21.5f * s;
        float rowGap = 3.2f * s;
        float cardW = midW - pad * 2f - 2.0f * s;
        float contentH = visibleCards.isEmpty()
                ? bodyH
                : visibleCards.size() * rowH + Math.max(0, visibleCards.size() - 1) * rowGap + pad * 2f;
        totalListHeight = Math.max(bodyH, contentH);

        float minScroll = Math.min(0f, -(totalListHeight - bodyH));
        if (listScroll < minScroll) listScroll = minScroll;
        if (listScroll > 0) listScroll = 0;

        float curY = (float) (bodyY + pad + listScrollAnim.getValue());

        ScissorUtil.start(ms, midX + 1f, bodyY + 1f, Math.max(1f, midW - 2f), Math.max(1f, bodyH - 2f));
        if (visibleCards.isEmpty()) {
            float emptyFont = 7.4f * s;
            Fonts.SF_MEDIUM.drawCenteredText(ms, "No modules found", midX + midW * 0.5f,
                    bodyY + (bodyH - emptyFont) * 0.5f, emptyFont, UIColors.inactiveTextColor(fullAlpha));
        } else {
            for (ModuleComponent card : visibleCards) {
                card.getEnableAnimation().update();
                card.getEnableAnimation().run(card.getModule().isEnabled() ? 1.0 : 0.0, 220, Easing.EXPO_OUT);
                card.getBindAnimation().update();
                card.getBindAnimation().run(card.isBind() ? 1.0 : 0.0, 300, Easing.EXPO_OUT);

                boolean isSelected = card == selectedModule;
                float cx = midX + pad;
                float cy = curY;

                boolean inView = cy + rowH >= bodyY - 2f && cy <= bodyY + bodyH + 2f;
                if (inView) {
                    boolean hovered = MouseUtil.isHovered(mouseX, mouseY, cx, cy, cardW, rowH);
                    float enabled = (float) card.getEnableAnimation().getValue();
                    float bindAnim = (float) card.getBindAnimation().getValue();

                    Color offBg = new Color(19, 20, 30, (int) (fullAlpha * (hovered ? 0.94f : 0.78f)));
                    Color onBg = ColorUtil.setAlpha(ColorUtil.lerp(new Color(22, 24, 36), UIColors.primary(), 0.22f),
                            (int) (fullAlpha * 0.92f));
                    Color cardFill = ColorUtil.lerp(offBg, onBg, enabled);

                    Color baseBorder = new Color(255, 255, 255, (int) (fullAlpha * (hovered ? 0.16f : 0.08f)));
                    Color activeBorder = UIColors.primary((int) (fullAlpha * 0.78f));
                    Color cardBorder = isSelected ? activeBorder : ColorUtil.lerp(baseBorder, UIColors.primary((int) (fullAlpha * 0.45f)), enabled);

                    ClickGuiStyleUtil.drawBorderedBox(ms, cx, cy, cardW, rowH, 4.0f * s, 0.7f, cardFill, cardBorder);

                    if (enabled > 0.04f) {
                        float barH = (rowH - 6.5f * s) * enabled;
                        int barA = (int) (fullAlpha * enabled);
                        RenderUtil.GRADIENT_RECT.draw(ms, cx + 1.8f * s, cy + (rowH - barH) * 0.5f,
                                1.6f * s, barH, 0.8f * s,
                                UIColors.primary(barA), UIColors.secondary(barA),
                                UIColors.primary(barA), UIColors.secondary(barA));
                    }

                    // Module name + bind pill OR binding prompt
                    float textFont = 7.0f * s;
                    float textY = cy + (rowH - textFont) * 0.5f;
                    float textLeft = cx + 6.5f * s + enabled * 2.0f * s;
                    if (bindAnim > 0.02f) {
                        String bindPrompt = "Press key...";
                        Fonts.SF_SEMIBOLD.drawCenteredText(ms, bindPrompt, cx + cardW * 0.5f, textY, textFont,
                                UIColors.primary((int) (fullAlpha * bindAnim)));
                    }
                    if (bindAnim < 0.98f) {
                        int nameAlpha = (int) (fullAlpha * (1f - bindAnim));
                        Color nameCol = ColorUtil.lerp(
                                hovered ? UIColors.textColor(nameAlpha) : UIColors.inactiveTextColor(nameAlpha),
                                UIColors.textColor(nameAlpha),
                                Math.max(enabled, isSelected ? 0.65f : 0f)
                        );
                        String modName = card.getModule().getName();
                        (enabled > 0.5f || isSelected ? Fonts.SF_SEMIBOLD : Fonts.SF_MEDIUM)
                                .drawText(ms, modName, textLeft, textY, textFont, nameCol);

                        if (card.getModule().hasBind()) {
                            String keyName = KeyStorage.getBind(card.getModule().getBind());
                            float keyFont = 5.2f * s;
                            float keyW = Fonts.SF_MEDIUM.getWidth(keyName, keyFont) + 5.0f * s;
                            float keyH = keyFont + 3.0f * s;
                            float keyX = textLeft + Fonts.SF_SEMIBOLD.getWidth(modName, textFont) + 5.0f * s;
                            float maxKeyRight = cx + cardW - (!card.getSettings().isEmpty() ? 20f * s : 6f * s);
                            if (keyX + keyW <= maxKeyRight) {
                                ClickGuiStyleUtil.drawBorderedBox(ms, keyX, cy + (rowH - keyH) * 0.5f, keyW, keyH,
                                        2.2f * s, 0.6f,
                                        new Color(28, 30, 42, (int) (nameAlpha * 0.90f)),
                                        new Color(255, 255, 255, (int) (nameAlpha * 0.14f)));
                                Fonts.SF_MEDIUM.drawCenteredText(ms, keyName, keyX + keyW * 0.5f,
                                        cy + (rowH - keyFont) * 0.5f, keyFont, UIColors.inactiveTextColor(nameAlpha));
                            }
                        }
                    }

                    // Draw settings indicator ONLY if module actually has settings
                    float gearW = 0f, gearH = 0f, gearX = 0f, gearY = 0f;
                    if (!card.getSettings().isEmpty() && bindAnim < 0.5f) {
                        gearW = 14f * s;
                        gearH = rowH;
                        gearX = cx + cardW - gearW - 3f * s;
                        gearY = cy;
                        float gCx = gearX + gearW * 0.5f;
                        float gCy = gearY + gearH * 0.5f;
                        if (isSelected) {
                            ClickGuiStyleUtil.drawGearIcon(ms, gCx, gCy, 7.2f * s, UIColors.primary(fullAlpha), cardFill);
                        } else {
                            float dotD = 1.4f * s;
                            float dotGap = 2.4f * s;
                            Color dotCol = UIColors.inactiveTextColor((int) (fullAlpha * (hovered ? 0.95f : 0.68f)));
                            for (int d = -1; d <= 1; d++) {
                                RenderUtil.RECT.draw(ms, gCx + d * dotGap - dotD * 0.5f, gCy - dotD * 0.5f,
                                        dotD, dotD, dotD * 0.5f, dotCol);
                            }
                        }
                    }

                    rowBounds.add(new RowBound(cx, cy, cardW, rowH, gearX, gearY, gearW, gearH, card));
                }

                curY += rowH + rowGap;
            }
        }
        ScissorUtil.stop(ms);

        // Middle Column vertical scrollbar
        if (totalListHeight > bodyH + 1f && bodyH > 14f * s) {
            float trackH = bodyH - 8f * s;
            float thumbH = Math.max(14f * s, trackH * (bodyH / totalListHeight));
            float frac = (float) (-listScrollAnim.getValue() / Math.max(1f, totalListHeight - bodyH));
            float thumbY = bodyY + 4f * s + (trackH - thumbH) * MathHelper.clamp(frac, 0f, 1f);
            RenderUtil.GRADIENT_RECT.draw(ms, midX + midW - 3.2f * s, thumbY, 1.4f * s, thumbH, 0.7f * s,
                    UIColors.primary((int) (fullAlpha * 0.78f)), UIColors.secondary((int) (fullAlpha * 0.78f)),
                    UIColors.primary((int) (fullAlpha * 0.78f)), UIColors.secondary((int) (fullAlpha * 0.78f)));
        }
    }

    private void renderInspectorColumn(
            DrawContext context,
            MatrixStack ms,
            int mouseX,
            int mouseY,
            float delta,
            float s,
            float openAnim,
            int fullAlpha
    ) {
        ClickGuiStyleUtil.drawBorderedBox(ms, inspX, bodyY, inspW, bodyH, 5.5f * s, 0.7f,
                new Color(14, 15, 23, (int) (fullAlpha * 0.78f)),
                new Color(255, 255, 255, (int) (fullAlpha * 0.09f)));

        if (selectedModule == null || selectedModule.getSettings().isEmpty()) {
            statusPillW = 0f;
            inspBodyY = bodyY;
            inspBodyH = bodyH;
            totalInspHeight = bodyH;
            return;
        }

        inspHeaderH = 22f * s;
        float modFont = 8.4f * s;
        Fonts.SF_BOLD.drawText(ms, selectedModule.getModule().getName(),
                inspX + 8.5f * s, bodyY + (inspHeaderH - modFont) * 0.5f,
                modFont, UIColors.textColor(fullAlpha));

        // Module enabled state badge in inspector header
        boolean modOn = selectedModule.getModule().isEnabled();
        String stateText = modOn ? "Enabled" : "Disabled";
        float stateFont = 5.4f * s;
        statusPillW = Fonts.SF_MEDIUM.getWidth(stateText, stateFont) + 8.5f * s;
        statusPillH = 11.5f * s;
        statusPillX = inspX + inspW - statusPillW - 8.0f * s;
        statusPillY = bodyY + (inspHeaderH - statusPillH) * 0.5f;
        Color pillFill = modOn
                ? UIColors.tintedSurface(UIColors.primary(), 0.24f, (int) (fullAlpha * 0.96f))
                : new Color(24, 26, 36, (int) (fullAlpha * 0.90f));
        Color pillBorder = modOn
                ? UIColors.primary((int) (fullAlpha * 0.85f))
                : new Color(255, 255, 255, (int) (fullAlpha * 0.14f));
        ClickGuiStyleUtil.drawBorderedBox(ms, statusPillX, statusPillY, statusPillW, statusPillH,
                statusPillH * 0.45f, 0.6f, pillFill, pillBorder);
        Fonts.SF_MEDIUM.drawCenteredText(ms, stateText, statusPillX + statusPillW * 0.5f,
                statusPillY + (statusPillH - stateFont) * 0.5f, stateFont,
                modOn ? UIColors.textColor(fullAlpha) : UIColors.inactiveTextColor(fullAlpha));

        RenderUtil.RECT.draw(ms, inspX + 7f * s, bodyY + inspHeaderH, inspW - 14f * s, 0.6f, 0f,
                new Color(255, 255, 255, (int) (fullAlpha * 0.08f)));

        inspBodyY = bodyY + inspHeaderH + 2f * s;
        inspBodyH = Math.max(12f * s, bodyH - inspHeaderH - 5f * s);
        float innerPadX = 8.0f * s;
        float innerW = Math.max(20f, inspW - innerPadX * 2f - 2.0f * s);
        float settingGap = 4.2f * s;

        float measuredH = selectedModule.measureSettingsHeight(innerW, settingGap) + 8f * s;
        totalInspHeight = Math.max(inspBodyH, measuredH);
        float minScroll = Math.min(0f, -(totalInspHeight - inspBodyH));
        if (inspScroll < minScroll) inspScroll = minScroll;
        if (inspScroll > 0) inspScroll = 0;

        float startY = (float) (inspBodyY + 4f * s + inspScrollAnim.getValue());
        ScissorUtil.start(ms, inspX + 1f, inspBodyY, Math.max(1f, inspW - 2f), inspBodyH);
        selectedModule.renderSettingsList(context, inspX + innerPadX, startY, innerW, settingGap,
                openAnim, 1.0f, mouseX, mouseY, delta);
        ScissorUtil.stop(ms);

        // Right Column vertical scrollbar
        if (totalInspHeight > inspBodyH + 1f && inspBodyH > 14f * s) {
            float trackH = inspBodyH - 6f * s;
            float thumbH = Math.max(14f * s, trackH * (inspBodyH / totalInspHeight));
            float frac = (float) (-inspScrollAnim.getValue() / Math.max(1f, totalInspHeight - inspBodyH));
            float thumbY = inspBodyY + 3f * s + (trackH - thumbH) * MathHelper.clamp(frac, 0f, 1f);
            RenderUtil.GRADIENT_RECT.draw(ms, inspX + inspW - 3.2f * s, thumbY, 1.4f * s, thumbH, 0.7f * s,
                    UIColors.primary((int) (fullAlpha * 0.78f)), UIColors.secondary((int) (fullAlpha * 0.78f)),
                    UIColors.primary((int) (fullAlpha * 0.78f)), UIColors.secondary((int) (fullAlpha * 0.78f)));
        }
    }

    private void resolveSelectedModule(List<ModuleComponent> visibleCards) {
        if (visibleCards.isEmpty()) {
            selectedModule = null;
            return;
        }
        if (selectedModule != null && visibleCards.contains(selectedModule) && !selectedModule.getSettings().isEmpty()) {
            return;
        }
        selectedModule = visibleCards.stream()
                .filter(c -> !c.getSettings().isEmpty())
                .findFirst()
                .orElse(null);
    }

    public boolean mouseClicked(List<Panel> panels, double mx, double my, int button) {
        if (!MouseUtil.isHovered(mx, my, winX, winY, winW, winH)) {
            return false;
        }

        // Handle any module waiting on extra mouse button bind
        for (RowBound rb : rowBounds) {
            if (rb.card().isBind() && button != 0 && button != 1 && button != 2) {
                rb.card().getModule().setBind(-100 + button);
                rb.card().toggleBind();
                return true;
            }
        }

        if (switcherBounds.handleClick(mx, my, button)) {
            return true;
        }

        if (button == 0) {
            if (MouseUtil.isHovered(mx, my, themeBtnX, themeBtnY, themeBtnW, themeBtnH)) {
                ThemeEditor.getInstance().setOpen(!ThemeEditor.getInstance().isOpen());
                return true;
            }
            if (MouseUtil.isHovered(mx, my, mediaBtnX, mediaBtnY, mediaBtnW, mediaBtnH)) {
                MediaService.getInstance().togglePlayback();
                return true;
            }
            if (clearW > 0f && MouseUtil.isHovered(mx, my, clearX, clearY, clearW, clearH)) {
                ScreenClickGUI.getInstance().clearSearch();
                listScroll = 0.0;
                inspScroll = 0.0;
                return true;
            }
            if (MouseUtil.isHovered(mx, my, searchX, searchY, searchW, searchH)) {
                ScreenClickGUI.getInstance().setSearchFocused(true);
                return true;
            }
            ScreenClickGUI.getInstance().setSearchFocused(false);

            for (Category cat : Category.values()) {
                float[] b = tabBounds.get(cat);
                if (MouseUtil.isHovered(mx, my, b[0], b[1], b[2], b[3])) {
                    if (selectedCategory != cat) {
                        selectedCategory = cat;
                        selectedModule = null;
                        listScroll = 0.0;
                        inspScroll = 0.0;
                    }
                    ScreenClickGUI.getInstance().clearSearch();
                    return true;
                }
            }
        }

        // Middle Column (Module list)
        if (MouseUtil.isHovered(mx, my, midX, bodyY, midW, bodyH)) {
            for (RowBound rb : rowBounds) {
                if (!MouseUtil.isHovered(mx, my, rb.x(), rb.y(), rb.w(), rb.h())) continue;

                ModuleComponent card = rb.card();
                boolean hasSettings = !card.getSettings().isEmpty();

                if (button == 2) {
                    card.toggleBind();
                    return true;
                }
                if (hasSettings && ((button == 0 && rb.gearW() > 0f && MouseUtil.isHovered(mx, my, rb.gearX(), rb.gearY(), rb.gearW(), rb.gearH()))
                        || button == 1)) {
                    if (selectedModule != card) {
                        selectedModule = card;
                        inspScroll = 0.0;
                    }
                    return true;
                }
                if (button == 0) {
                    card.getModule().toggle();
                    if (hasSettings && selectedModule != card) {
                        selectedModule = card;
                        inspScroll = 0.0;
                    }
                    return true;
                }
                return true;
            }
            return true;
        }

        // Right Column (Settings Inspector)
        if (MouseUtil.isHovered(mx, my, inspX, bodyY, inspW, bodyH)) {
            if (selectedModule != null && !selectedModule.getSettings().isEmpty()) {
                if (button == 0 && statusPillW > 0f && MouseUtil.isHovered(mx, my, statusPillX, statusPillY, statusPillW, statusPillH)) {
                    selectedModule.getModule().toggle();
                    return true;
                }
                if (MouseUtil.isHovered(mx, my, inspX, inspBodyY, inspW, inspBodyH)) {
                    for (SettingComponent setting : selectedModule.getSettings()) {
                        if (setting.getAlpha() < 0.85f) continue;
                        if (MouseUtil.isHovered(mx, my, setting.getX(), setting.getY(), setting.getWidth(), setting.getHeight())) {
                            setting.mouseClicked(mx, my, button);
                            return true;
                        }
                    }
                }
            }
            return true;
        }

        // Top bar drag
        if (button == 0 && (MouseUtil.isHovered(mx, my, headerX, headerY, headerW, headerH)
                || MouseUtil.isHovered(mx, my, winX, winY, sidebarW, 42f))) {
            dragging = true;
            dragStartMouseX = (float) mx;
            dragStartMouseY = (float) my;
            dragBaseX = dragOffsetX;
            dragBaseY = dragOffsetY;
            return true;
        }

        return true;
    }

    public void mouseReleased(List<Panel> panels, double mx, double my, int button) {
        if (button == 0) {
            dragging = false;
        }
        if (selectedModule != null) {
            for (SettingComponent setting : selectedModule.getSettings()) {
                setting.mouseReleased(mx, my, button);
            }
        }
    }

    public boolean mouseScrolled(double mx, double my, double verticalAmount) {
        float s = RenderService.getInstance().getScale();
        if (totalListHeight > bodyH && MouseUtil.isHovered(mx, my, midX, bodyY, midW, bodyH)) {
            listScroll += verticalAmount * 18f * s;
            double minScroll = -(totalListHeight - bodyH);
            listScroll = MathHelper.clamp(listScroll, minScroll, 0.0);
            return true;
        }
        if (totalInspHeight > inspBodyH && MouseUtil.isHovered(mx, my, inspX, inspBodyY, inspW, inspBodyH)) {
            inspScroll += verticalAmount * 18f * s;
            double minScroll = -(totalInspHeight - inspBodyH);
            inspScroll = MathHelper.clamp(inspScroll, minScroll, 0.0);
            return true;
        }
        return false;
    }

    public void keyPressed(List<Panel> panels, int keyCode, int scanCode, int modifiers) {
        for (ModuleComponent card : collectVisibleCards(panels)) {
            if (card.isBind()) {
                card.keyPressed(keyCode, scanCode, modifiers);
                return;
            }
        }
        if (selectedModule != null) {
            for (SettingComponent setting : selectedModule.getSettings()) {
                if (setting.getAlpha() < 0.85f) continue;
                setting.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    private List<ModuleComponent> collectVisibleCards(List<Panel> panels) {
        String q = ScreenClickGUI.getInstance().getSearchQuery();
        boolean searching = q != null && !q.isBlank();
        String norm = searching ? q.trim().toLowerCase(Locale.ROOT) : "";

        List<ModuleComponent> result = new ArrayList<>();
        for (Panel panel : panels) {
            if (!searching && panel.getCategory() != selectedCategory) continue;
            for (ModuleComponent card : panel.getModuleComponents()) {
                if (!searching || card.getModule().getName().toLowerCase(Locale.ROOT).contains(norm)) {
                    result.add(card);
                }
            }
        }
        return result;
    }

    private long countActiveModules(List<Panel> panels, Category cat) {
        for (Panel panel : panels) {
            if (panel.getCategory() == cat) {
                return panel.getModuleComponents().stream().filter(m -> m.getModule().isEnabled()).count();
            }
        }
        return 0L;
    }

    public boolean isHoveredWindow(double mx, double my) {
        return MouseUtil.isHovered(mx, my, winX, winY, winW, winH);
    }
}
