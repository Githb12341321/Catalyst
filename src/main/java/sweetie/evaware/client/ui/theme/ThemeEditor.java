package sweetie.evaware.client.ui.theme;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.other.WindowResizeEvent;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.configs.ThemeManager;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.UIComponent;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.settings.ColorComponent;
import sweetie.evaware.client.ui.clickgui.module.settings.SliderComponent;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

@Getter
public class ThemeEditor extends UIComponent {
    @Getter private static final ThemeEditor instance = new ThemeEditor();

    private final List<ThemeSelectable> themeSelectables = new ArrayList<>();
    private final List<ElementBound> elementBounds = new ArrayList<>();
    private final List<PresetBound> presetBounds = new ArrayList<>();
    private final List<SliderComponent> sizeSliders = new ArrayList<>();

    private final ClickGuiStyleUtil.SwitcherBounds styleSwitcherBounds = new ClickGuiStyleUtil.SwitcherBounds();
    private final ClickGuiStyleUtil.SwitcherBounds tabSwitcherBounds = new ClickGuiStyleUtil.SwitcherBounds();
    private final AnimationUtil tabAnim = new AnimationUtil();
    private boolean sizeTab = false;

    private final Theme defaultTheme = new Theme(ClientInfo.NAME);
    @Setter private Theme currentTheme = defaultTheme;

    private final String placeHolderText = "Name...";
    private String typingText = "";
    @Setter private boolean typing;

    private final AnimationUtil openAnimation = new AnimationUtil();
    private final AnimationUtil scrollAnimation = new AnimationUtil();
    private double scroll = 0.0;
    private float totalListHeight = 0f;

    @Setter private boolean open;
    @Setter private float anim;

    private float inputX, inputY, inputW, inputH;
    private float createX, createY, createW, createH;
    private float listX, listY, listW, listH;
    private float resetX, resetY, resetW, resetH;
    private float deleteBtnX, deleteBtnY, deleteBtnW, deleteBtnH;

    private record ElementBound(float x, float y, float width, float rowHeight, float totalHeight, Theme.ElementColor elementColor) {}
    private record PresetBound(float cx, float cy, float radius, Theme theme) {}

    public ThemeEditor() {
        setWidth(scaled(92f));
        setHeight(scaled(190f));

        WindowResizeEvent.getInstance().subscribe(new Listener<>(-1, event -> {
            setWidth(scaled(92f));
        }));
    }

    private void ensureSizeSliders() {
        if (!sizeSliders.isEmpty()) return;
        ClickGUIModule gui = ClickGUIModule.getInstance();
        SliderComponent scaleSlider = new SliderComponent(gui.panelScale);
        SliderComponent widthSlider = new SliderComponent(gui.panelWidth);
        SliderComponent heightSlider = new SliderComponent(gui.panelHeight);
        scaleSlider.setIgnorePanelScale(true);
        widthSlider.setIgnorePanelScale(true);
        heightSlider.setIgnorePanelScale(true);
        sizeSliders.add(scaleSlider);
        sizeSliders.add(widthSlider);
        sizeSliders.add(heightSlider);
    }

    public void init() {
        refresh();
    }

    private void refresh() {
        String activeName = currentTheme != null ? currentTheme.getName() : defaultTheme.getName();
        ThemeManager.getInstance().refresh();

        Theme matched = findThemeByName(activeName);
        if (matched != null) {
            currentTheme = matched;
        } else if (!themeSelectables.isEmpty()) {
            currentTheme = themeSelectables.getFirst().getTheme();
        } else {
            themeSelectables.add(new ThemeSelectable(defaultTheme));
            currentTheme = defaultTheme;
        }
    }

    private Theme findThemeByName(String name) {
        if (name == null) return null;
        for (ThemeSelectable ts : themeSelectables) {
            if (ts != null && ts.getTheme() != null && ts.getTheme().getName().equalsIgnoreCase(name)) {
                return ts.getTheme();
            }
        }
        return null;
    }

    public void save(boolean last) {
        if (!last) {
            ThemeManager.getInstance().saveAll();
            if (currentTheme != null) {
                ThemeManager.getInstance().saveLastSelected(currentTheme);
            }
        } else if (currentTheme != null) {
            ThemeManager.getInstance().saveLastSelected(currentTheme);
        }
    }

    public void load() {
        ThemeManager.getInstance().refresh();
        Theme last = ThemeManager.getInstance().loadLastSelected();
        if (last != null) {
            Theme existing = findThemeByName(last.getName());
            if (existing != null) {
                currentTheme = existing;
            } else {
                themeSelectables.add(new ThemeSelectable(last));
                currentTheme = last;
            }
        } else if (!themeSelectables.isEmpty()) {
            currentTheme = themeSelectables.getFirst().getTheme();
        } else {
            themeSelectables.add(new ThemeSelectable(defaultTheme));
            currentTheme = defaultTheme;
        }
    }

    private int alphaAnim() {
        return MathHelper.clamp((int) (openAnimation.getValue() * anim * 255f), 0, 255);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        openAnimation.update();
        openAnimation.run(open ? 1.0 : 0.0, 240, Easing.EXPO_OUT);
        scrollAnimation.update();
        scrollAnimation.run(scroll, 320, Easing.EXPO_OUT);

        if (openAnimation.getValue() <= 0.04) return;
        if (currentTheme == null) currentTheme = defaultTheme;

        int fullAlpha = alphaAnim();
        if (fullAlpha <= 2) return;

        ensureSizeSliders();

        float s = getScale();
        float x = getX();
        float y = getY();
        float w = getWidth();
        float h = getHeight();
        float round = scaled(6.0f);
        float pad = scaled(5.5f);
        float innerW = w - pad * 2f;

        MatrixStack ms = RenderUtil.matrices();
        ClickGuiStyleUtil.drawPanelShell(ms, x, y, w, h, round, fullAlpha, 0.16f);

        // Centered header
        float headerH = scaled(18f);
        float titleFont = scaled(7.8f);
        Fonts.SF_BOLD.drawCenteredText(ms, "Theme Editor", x + w / 2f, y + (headerH - titleFont) / 2f + scaled(0.8f),
                titleFont, new Color(246, 248, 255, fullAlpha));

        // 1) Style Switcher [ Panel | CS ]
        float switchY = y + headerH + scaled(1.5f);
        float switchH = scaled(13.5f);
        ClickGuiStyleUtil.drawStyleSwitcherFullWidth(ms, x + pad, switchY, innerW, switchH, s,
                mouseX, mouseY, fullAlpha, styleSwitcherBounds);

        // 2) Section Tab Switcher [ Colors | Size ]
        float tabY = switchY + switchH + scaled(3.0f);
        float tabH = scaled(12.0f);
        ClickGuiStyleUtil.drawSegmentedToggle(ms, x + pad, tabY, innerW, tabH, s,
                "Colors", "Size", sizeTab, tabAnim, mouseX, mouseY, fullAlpha, tabSwitcherBounds);

        float contentTopY = tabY + tabH + scaled(4.0f);

        if (sizeTab) {
            renderSizeTab(context, ms, mouseX, mouseY, delta, x, y, w, h, pad, innerW, contentTopY, fullAlpha);
            return;
        }

        // Name input + Create button row
        float rowH = scaled(13.5f);
        float btnGap = scaled(3.0f);
        createW = scaled(28f);
        inputW = Math.max(scaled(28f), innerW - createW - btnGap);
        inputX = x + pad;
        inputY = contentTopY;
        inputH = rowH;
        createX = inputX + inputW + btnGap;
        createY = contentTopY;
        createH = rowH;

        boolean hoverInput = MouseUtil.isHovered(mouseX, mouseY, inputX, inputY, inputW, inputH);
        Color inputBorder = typing
                ? UIColors.primary((int) (fullAlpha * 0.78f))
                : new Color(255, 255, 255, (int) (fullAlpha * (hoverInput ? 0.22f : 0.12f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, inputX, inputY, inputW, inputH, scaled(3.0f), 0.7f,
                new Color(16, 17, 23, (int) (fullAlpha * 0.90f)), inputBorder);

        float inputFont = scaled(5.9f);
        boolean blink = typing && (System.currentTimeMillis() / 500L) % 2L == 0L;
        String shownName = typingText.isEmpty() && !typing
                ? placeHolderText
                : typingText + (blink ? "|" : "");
        Color nameCol = typingText.isEmpty() && !typing
                ? new Color(138, 142, 158, fullAlpha)
                : new Color(242, 244, 252, fullAlpha);
        ScissorUtil.start(ms, inputX + scaled(2.5f), inputY, Math.max(1f, inputW - scaled(5f)), inputH);
        Fonts.SF_MEDIUM.drawText(ms, shownName, inputX + scaled(3.5f), inputY + (inputH - inputFont) / 2f,
                inputFont, nameCol);
        ScissorUtil.stop(ms);

        boolean hoverCreate = MouseUtil.isHovered(mouseX, mouseY, createX, createY, createW, createH);
        Color createBg = new Color(26, 28, 38, (int) (fullAlpha * (hoverCreate ? 0.96f : 0.84f)));
        Color createBorder = new Color(255, 255, 255, (int) (fullAlpha * (hoverCreate ? 0.26f : 0.14f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, createX, createY, createW, createH, scaled(3.0f), 0.7f, createBg, createBorder);
        Fonts.SF_MEDIUM.drawCenteredText(ms, "Create", createX + createW / 2f, createY + (createH - inputFont) / 2f,
                inputFont, new Color(238, 240, 248, fullAlpha));

        // Footer height reserved for active theme label + preset color dots
        float footerH = scaled(24f);
        float footerTopY = y + h - footerH;

        listX = x + pad;
        listY = contentTopY + rowH + scaled(4.0f);
        listW = innerW;
        listH = Math.max(scaled(20f), footerTopY - listY - scaled(3f));

        renderElementColors(context, ms, mouseX, mouseY, delta, fullAlpha);
        renderPresetFooter(ms, mouseX, mouseY, x, footerTopY, w, footerH, pad, fullAlpha);
    }

    private void renderSizeTab(
            DrawContext context,
            MatrixStack ms,
            int mouseX,
            int mouseY,
            float delta,
            float x,
            float y,
            float w,
            float h,
            float pad,
            float innerW,
            float topY,
            int fullAlpha
    ) {
        float curY = topY + scaled(2.0f);
        float sliderAlpha = (float) (openAnimation.getValue() * anim);

        for (SliderComponent slider : sizeSliders) {
            slider.setX(x + pad);
            slider.setY(curY);
            slider.setWidth(innerW);
            slider.setAlpha(sliderAlpha);
            slider.render(context, mouseX, mouseY, delta);
            curY += slider.getHeight() + scaled(4.5f);
        }

        resetX = x + pad;
        resetY = Math.min(curY + scaled(2.5f), y + h - scaled(20f));
        resetW = innerW;
        resetH = scaled(14.0f);
        boolean hoverReset = MouseUtil.isHovered(mouseX, mouseY, resetX, resetY, resetW, resetH);
        Color resetFill = new Color(24, 26, 36, (int) (fullAlpha * (hoverReset ? 0.96f : 0.84f)));
        Color resetBorder = new Color(255, 255, 255, (int) (fullAlpha * (hoverReset ? 0.28f : 0.14f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, resetX, resetY, resetW, resetH, scaled(3.2f), 0.7f, resetFill, resetBorder);

        float btnFont = scaled(5.9f);
        Fonts.SF_MEDIUM.drawCenteredText(ms, "Reset Size", resetX + resetW / 2f,
                resetY + (resetH - btnFont) / 2f, btnFont, new Color(242, 244, 252, fullAlpha));

        listW = 0f;
        listH = 0f;
        deleteBtnW = 0f;
    }

    private void renderElementColors(DrawContext context, MatrixStack ms, int mouseX, int mouseY, float delta, int fullAlpha) {
        elementBounds.clear();

        float rowH = scaled(11.8f);
        float rowGap = scaled(2.2f);
        float cursorY = 0f;

        List<Theme.ElementColor> elements = currentTheme.getElementColors();
        for (Theme.ElementColor ec : elements) {
            ColorComponent cc = ec.getColorComponent();
            cc.updateOpen();
            float cAnim = cc.getValue();
            float totalRowH = rowH;
            if (cAnim > 0.0f) {
                totalRowH += cc.getHeight() + scaled(3.0f) * cAnim;
            }
            cursorY += totalRowH + rowGap;
        }
        totalListHeight = Math.max(listH, cursorY);
        float minScroll = Math.min(0f, -(totalListHeight - listH));
        if (scroll < minScroll) scroll = minScroll;
        if (scroll > 0) scroll = 0;

        float itemY = (float) (listY + scrollAnimation.getValue());
        float labelFont = scaled(6.0f);
        float dotSize = scaled(7.0f);
        float elementAlpha = (float) (openAnimation.getValue() * anim);

        ScissorUtil.start(ms, listX - scaled(1f), listY, listW + scaled(2f), listH);
        for (Theme.ElementColor ec : elements) {
            ColorComponent cc = ec.getColorComponent();
            float cAnim = cc.getValue();
            float totalRowH = rowH + (cAnim > 0.0f ? cc.getHeight() + scaled(3.0f) * cAnim : 0f);

            boolean inView = itemY + totalRowH >= listY - 2f && itemY <= listY + listH + 2f;
            boolean hoveredRow = inView && MouseUtil.isHovered(mouseX, mouseY, listX, itemY, listW, rowH);

            if (inView) {
                Color textCol = hoveredRow || cAnim > 0.1f
                        ? new Color(250, 251, 255, fullAlpha)
                        : new Color(202, 206, 218, fullAlpha);
                Fonts.SF_MEDIUM.drawText(ms, ec.getName(), listX + scaled(1.5f),
                        itemY + (rowH - labelFont) / 2f, labelFont, textCol);

                float dotX = listX + listW - dotSize - scaled(1.5f);
                float dotY = itemY + (rowH - dotSize) / 2f;
                ClickGuiStyleUtil.drawBorderedBox(ms, dotX, dotY, dotSize, dotSize, dotSize * 0.5f, 0.75f,
                        ColorUtil.setAlpha(ec.getColor(), fullAlpha),
                        new Color(255, 255, 255, (int) (fullAlpha * (cAnim > 0.1f ? 0.72f : 0.28f))));

                if (cAnim > 0.0f) {
                    cc.setX(listX + scaled(1.5f));
                    cc.setY(itemY + rowH + scaled(1.5f));
                    cc.setWidth(listW - scaled(3f));
                    cc.setAlpha(elementAlpha);
                    cc.render(context, mouseX, mouseY, delta);
                }
            }

            elementBounds.add(new ElementBound(listX, itemY, listW, rowH, totalRowH, ec));
            itemY += totalRowH + rowGap;
        }
        ScissorUtil.stop(ms);

        if (totalListHeight > listH + 1f && listH > scaled(14f)) {
            float trackH = listH - scaled(4f);
            float thumbH = Math.max(scaled(12f), trackH * (listH / totalListHeight));
            float frac = (float) (-scrollAnimation.getValue() / Math.max(1f, totalListHeight - listH));
            float thumbY = listY + scaled(2f) + (trackH - thumbH) * MathHelper.clamp(frac, 0f, 1f);
            RenderUtil.RECT.draw(ms, getX() + getWidth() - scaled(2.4f), thumbY,
                    scaled(1.1f), thumbH, scaled(0.55f), new Color(220, 224, 240, (int) (fullAlpha * 0.45f)));
        }
    }

    private void renderPresetFooter(
            MatrixStack ms,
            int mouseX,
            int mouseY,
            float panelX,
            float footerTopY,
            float panelW,
            float footerH,
            float pad,
            int fullAlpha
    ) {
        presetBounds.clear();

        RenderUtil.RECT.draw(ms, panelX + pad, footerTopY, panelW - pad * 2f, 0.6f, 0f,
                new Color(255, 255, 255, (int) (fullAlpha * 0.10f)));

        float subFont = scaled(5.4f);
        String activeName = currentTheme != null ? currentTheme.getName() : ClientInfo.NAME;
        Fonts.SF_MEDIUM.drawText(ms, activeName, panelX + pad + scaled(1f), footerTopY + scaled(2.4f),
                subFont, new Color(165, 170, 185, fullAlpha));

        deleteBtnW = 0f;
        if (themeSelectables.size() > 1 && currentTheme != null) {
            deleteBtnW = scaled(10f);
            deleteBtnH = scaled(8.0f);
            deleteBtnX = panelX + panelW - pad - deleteBtnW;
            deleteBtnY = footerTopY + scaled(1.8f);
            boolean hoverDel = MouseUtil.isHovered(mouseX, mouseY, deleteBtnX, deleteBtnY, deleteBtnW, deleteBtnH);
            Fonts.SF_BOLD.drawCenteredText(ms, "×", deleteBtnX + deleteBtnW / 2f,
                    deleteBtnY + (deleteBtnH - subFont) / 2f, subFont + scaled(0.8f),
                    hoverDel ? new Color(255, 110, 125, fullAlpha) : new Color(155, 160, 175, fullAlpha));
        }

        float dotDiameter = scaled(7.8f);
        float dotGap = scaled(4.0f);
        float rowY = footerTopY + footerH - dotDiameter - scaled(4.0f);
        int maxShown = Math.min(themeSelectables.size(), Math.max(1, (int) ((panelW - pad * 2f) / (dotDiameter + dotGap))));
        float totalDotsW = maxShown * dotDiameter + Math.max(0, maxShown - 1) * dotGap;
        float dotX = panelX + (panelW - totalDotsW) / 2f;

        for (int i = 0; i < maxShown; i++) {
            ThemeSelectable ts = themeSelectables.get(i);
            Theme t = ts.getTheme();
            if (t == null) continue;

            boolean selected = currentTheme != null && t.getName().equalsIgnoreCase(currentTheme.getName());
            float cx = dotX + dotDiameter * 0.5f;
            float cy = rowY + dotDiameter * 0.5f;
            boolean hovered = MouseUtil.isHovered(mouseX, mouseY, dotX - 1f, rowY - 1f, dotDiameter + 2f, dotDiameter + 2f);

            if (selected || hovered) {
                float ringSize = dotDiameter + scaled(2.4f);
                Color ringCol = selected
                        ? new Color(250, 252, 255, fullAlpha)
                        : new Color(200, 205, 220, (int) (fullAlpha * 0.55f));
                ClickGuiStyleUtil.drawBorderedBox(ms, cx - ringSize / 2f, cy - ringSize / 2f, ringSize, ringSize,
                        ringSize * 0.5f, 0.8f, new Color(12, 13, 18, fullAlpha), ringCol);
            }

            Color c1 = ColorUtil.setAlpha(t.getPrimaryColor(), fullAlpha);
            Color c2 = ColorUtil.setAlpha(t.getSecondaryColor(), fullAlpha);
            RenderUtil.GRADIENT_RECT.draw(ms, dotX, rowY, dotDiameter, dotDiameter, dotDiameter * 0.5f, c1, c2, c1, c2);

            presetBounds.add(new PresetBound(cx, cy, dotDiameter * 0.5f + scaled(1.5f), t));
            dotX += dotDiameter + dotGap;
        }
    }

    private void createCurrentThemeCopy() {
        String trimmed = typingText.trim();
        if (trimmed.isEmpty()) return;

        boolean exists = themeSelectables.stream()
                .anyMatch(ts -> ts.getTheme() != null && ts.getTheme().getName().equalsIgnoreCase(trimmed));
        if (!exists) {
            Theme newTheme = new Theme(ThemeManager.getInstance().safeFileName(trimmed));
            newTheme.getElementColors().clear();
            for (Theme.ElementColor ec : currentTheme.getElementColors()) {
                newTheme.getElementColors().add(new Theme.ElementColor(ec.getName(), ec.getColor()));
            }
            themeSelectables.add(new ThemeSelectable(newTheme));
            currentTheme = newTheme;
            ThemeManager.getInstance().save(newTheme);
            ThemeManager.getInstance().saveLastSelected(newTheme);
        }

        typingText = "";
        typing = false;
    }

    private void deleteActiveTheme() {
        if (themeSelectables.size() <= 1 || currentTheme == null) return;
        String victimName = currentTheme.getName();
        themeSelectables.removeIf(ts -> ts.getTheme() == currentTheme
                || (ts.getTheme() != null && ts.getTheme().getName().equalsIgnoreCase(victimName)));
        ThemeManager.getInstance().remove(victimName);
        if (!themeSelectables.isEmpty()) {
            currentTheme = themeSelectables.getFirst().getTheme();
            ThemeManager.getInstance().saveLastSelected(currentTheme);
        }
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!open || !typing) return;

        switch (keyCode) {
            case GLFW.GLFW_KEY_ESCAPE -> typing = false;
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!typingText.isEmpty()) {
                    typingText = typingText.substring(0, typingText.length() - 1);
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> createCurrentThemeCopy();
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return;

        if (!MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            typing = false;
            return;
        }

        if (styleSwitcherBounds.handleClick(mouseX, mouseY, button)) {
            typing = false;
            return;
        }

        if (button == 0) {
            if (MouseUtil.isHovered(mouseX, mouseY, tabSwitcherBounds.panelX, tabSwitcherBounds.panelY,
                    tabSwitcherBounds.panelW, tabSwitcherBounds.panelH)) {
                sizeTab = false;
                return;
            }
            if (MouseUtil.isHovered(mouseX, mouseY, tabSwitcherBounds.csX, tabSwitcherBounds.csY,
                    tabSwitcherBounds.csW, tabSwitcherBounds.csH)) {
                sizeTab = true;
                typing = false;
                return;
            }
        }

        if (sizeTab) {
            ensureSizeSliders();
            if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, resetX, resetY, resetW, resetH)) {
                ClickGUIModule.getInstance().resetPanelSize();
                return;
            }
            for (SliderComponent slider : sizeSliders) {
                slider.mouseClicked(mouseX, mouseY, button);
            }
            return;
        }

        if (button == 0) {
            if (MouseUtil.isHovered(mouseX, mouseY, inputX, inputY, inputW, inputH)) {
                typing = true;
                return;
            }
            if (MouseUtil.isHovered(mouseX, mouseY, createX, createY, createW, createH)) {
                createCurrentThemeCopy();
                return;
            }
            if (deleteBtnW > 0f && MouseUtil.isHovered(mouseX, mouseY, deleteBtnX, deleteBtnY, deleteBtnW, deleteBtnH)) {
                deleteActiveTheme();
                return;
            }
        }

        typing = false;

        for (PresetBound pb : presetBounds) {
            float dx = (float) mouseX - pb.cx;
            float dy = (float) mouseY - pb.cy;
            if (dx * dx + dy * dy <= pb.radius * pb.radius) {
                if (button == 0) {
                    currentTheme = pb.theme;
                    ThemeManager.getInstance().saveLastSelected(currentTheme);
                } else if (button == 1 && themeSelectables.size() > 1) {
                    currentTheme = pb.theme;
                    deleteActiveTheme();
                }
                return;
            }
        }

        if (MouseUtil.isHovered(mouseX, mouseY, listX, listY, listW, listH)) {
            for (ElementBound bound : elementBounds) {
                if (MouseUtil.isHovered(mouseX, mouseY, bound.x, bound.y, bound.width, bound.rowHeight)) {
                    bound.elementColor.getColorComponent().toggleOpen();
                    return;
                }
                if (MouseUtil.isHovered(mouseX, mouseY, bound.x, bound.y, bound.width, bound.totalHeight)) {
                    bound.elementColor.getColorComponent().mouseClicked(mouseX, mouseY, button);
                    return;
                }
            }
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (!open) return;

        for (SliderComponent slider : sizeSliders) {
            slider.mouseReleased(mouseX, mouseY, button);
        }
        for (ElementBound bound : elementBounds) {
            bound.elementColor.getColorComponent().mouseReleased(mouseX, mouseY, button);
        }
    }

    public boolean charTyped(char chr, int modifiers) {
        if (!open || sizeTab) return false;

        if (typing && !Character.isISOControl(chr) && typingText.length() < 16) {
            typingText += chr;
            return true;
        }
        return false;
    }

    public boolean handleScroll(double mouseX, double mouseY, double verticalAmount) {
        if (!open || sizeTab) return false;
        if (totalListHeight > listH + 1f && MouseUtil.isHovered(mouseX, mouseY, getX(), listY, getWidth(), listH)) {
            scroll += verticalAmount * scaled(18f);
            double minScroll = -(totalListHeight - listH);
            scroll = MathHelper.clamp(scroll, minScroll, 0.0);
            return true;
        }
        return false;
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        handleScroll(mouseX, mouseY, verticalAmount);
    }
}
