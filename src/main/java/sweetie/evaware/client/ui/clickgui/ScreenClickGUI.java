package sweetie.evaware.client.ui.clickgui;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.services.RenderService;
import sweetie.evaware.client.ui.clickgui.module.settings.BindComponent;
import sweetie.evaware.client.ui.theme.ThemeEditor;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

@Getter
public class ScreenClickGUI extends Screen implements QuickImports {
    @Getter private static final ScreenClickGUI instance = new ScreenClickGUI();

    private boolean open;
    private final AnimationUtil openAnimation = new AnimationUtil();

    private String searchQuery = "";
    @Setter private boolean searchFocused = false;

    private float searchX, searchY, searchW, searchH;
    private float clearX, clearY, clearW, clearH;

    private final List<Panel> panels = new ArrayList<>();
    private final CSClickGuiView csView = new CSClickGuiView();
    private final ThemeEditor themeEditor = ThemeEditor.getInstance();

    public ScreenClickGUI() {
        super(Text.of(""));

        for (int i = 0; i < Category.values().length; i++) {
            Category category = Category.values()[i];
            Panel panel = new Panel(category);
            panel.setCategoryIndex(i * 45);
            panels.add(panel);
        }
    }

    public void clearSearch() {
        searchQuery = "";
        searchFocused = false;
    }

    @Override
    public void close() {
        ThemeEditor.getInstance().save(false);
        open = false;
        searchFocused = false;
        themeEditor.setTyping(false);
        super.close();
    }

    @Override
    protected void init() {
        ThemeEditor.getInstance().init();
        open = true;
        searchFocused = false;
        themeEditor.setTyping(false);
        if (ClickGUIModule.getInstance().isPanelStyle()) {
            themeEditor.setOpen(true);
            themeEditor.getOpenAnimation().setValue(0.0);
        }
        super.init();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        openAnimation.update();
        openAnimation.run(open ? 1.0 : 0.0, 340, Easing.EXPO_OUT);

        float openAnim = (float) openAnimation.getValue();
        if (!open && openAnim < 0.08) close();

        float windowHeight = mc.getWindow().getScaledHeight();
        float windowWidth = mc.getWindow().getScaledWidth();
        int fullAlpha = MathHelper.clamp((int) (openAnim * 255f), 0, 255);
        MatrixStack matrixStack = RenderUtil.matrices();

        // Subtle dark backdrop vignette
        RenderUtil.RECT.draw(matrixStack, 0f, 0f, windowWidth, windowHeight, 0f,
                new Color(6, 7, 12, (int) (openAnim * 125f)));

        float s = RenderService.getInstance().getScale();
        float ps = s * ClickGUIModule.getInstance().getPanelScaleValue();

        float leftMargin = 8f * s;
        float themeW = Math.min(92f * s, Math.max(76f * s, windowWidth * 0.145f));
        float themeH = Math.min(206f * s, Math.max(150f * s, windowHeight - 40f * s));
        float themeTopY = Math.max(10f * s, (windowHeight - themeH) * 0.5f);
        float themeOpenAnim = (float) themeEditor.getOpenAnimation().getValue();
        float slideFactor = themeOpenAnim * openAnim;

        themeEditor.setAnim(openAnim);
        themeEditor.setWidth(themeW);
        themeEditor.setHeight(themeH);
        themeEditor.setY(themeTopY);
        themeEditor.setX(leftMargin - (1f - slideFactor) * (themeW + 16f * s));

        if (ClickGUIModule.getInstance().isCsStyle()) {
            csView.render(context, panels, mouseX, mouseY, delta, openAnim, fullAlpha);
        } else {
            renderPanelMode(context, matrixStack, mouseX, mouseY, delta, s, ps,
                    windowWidth, windowHeight, leftMargin, themeW, openAnim, fullAlpha);
        }

        themeEditor.render(context, mouseX, mouseY, delta);
    }

    private void renderPanelMode(
            DrawContext context,
            MatrixStack matrixStack,
            int mouseX,
            int mouseY,
            float delta,
            float s,
            float ps,
            float windowWidth,
            float windowHeight,
            float leftMargin,
            float themeW,
            float openAnim,
            int fullAlpha
    ) {
        int count = panels.size();
        float panelGap = 5.0f * ps;
        float rightMargin = 8.0f * s;

        boolean themeVisible = themeEditor.isOpen() || themeEditor.getOpenAnimation().getValue() > 0.05;
        float themeRight = leftMargin + themeW;
        float minGapAfterTheme = 8.0f * s;

        float targetW = ClickGUIModule.getInstance().getPanelWidthValue() * ps;
        float availMaxW = (windowWidth - (themeVisible ? themeRight + minGapAfterTheme : leftMargin) - rightMargin - (count - 1) * panelGap) / count;
        float uniformPanelW = Math.max(52f * s, Math.min(targetW, availMaxW));

        float searchPillH = 16.5f * Math.min(ps, s * 1.05f);
        float searchBlockH = searchPillH + 9.0f * s;
        float targetH = ClickGUIModule.getInstance().getPanelHeightValue() * ps;
        float availMaxH = windowHeight - 18f * s - searchBlockH;
        float uniformPanelH = Math.max(100f * s, Math.min(targetH, availMaxH));

        float totalRowW = count * uniformPanelW + (count - 1) * panelGap;
        float centeredX = (windowWidth - totalRowW) * 0.5f;
        float firstX = themeVisible ? Math.max(themeRight + minGapAfterTheme, centeredX) : centeredX;
        firstX = Math.max(6f * s, Math.min(firstX, windowWidth - totalRowW - 6f * s));

        float panelTopY = Math.max(8f * s, (windowHeight - (uniformPanelH + searchBlockH)) * 0.5f);
        float animatedY = panelTopY + (1f - openAnim) * 14f * s;

        for (int i = 0; i < count; i++) {
            Panel panel = panels.get(i);
            panel.setAlpha(openAnim);
            float px = firstX + i * (uniformPanelW + panelGap);
            panel.setFixedBounds(px, animatedY, uniformPanelW, uniformPanelH);
            panel.render(context, mouseX, mouseY, delta);
        }

        renderSearchPill(matrixStack, mouseX, mouseY, s, ps, searchPillH, firstX, totalRowW, animatedY + uniformPanelH, openAnim, fullAlpha);
    }

    private void renderSearchPill(
            MatrixStack ms,
            int mouseX,
            int mouseY,
            float s,
            float ps,
            float searchPillH,
            float rowLeftX,
            float rowWidth,
            float panelsBottomY,
            float openAnim,
            int alpha
    ) {
        searchW = Math.min(155f * s, Math.max(92f * s, rowWidth * 0.38f));
        searchH = searchPillH;
        searchX = rowLeftX + (rowWidth - searchW) * 0.5f;
        searchY = panelsBottomY + 8.5f * s + (1f - openAnim) * 12f * s;

        float round = 5.0f * s;
        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, searchX, searchY, searchW, searchH);
        Color border = searchFocused
                ? UIColors.primary((int) (alpha * 0.78f))
                : new Color(235, 240, 255, (int) (alpha * (hovered ? 0.26f : 0.14f)));

        RenderUtil.RECT.draw(ms, searchX - 1.2f, searchY - 0.6f, searchW + 2.4f, searchH + 2.2f, round + 1f,
                new Color(0, 0, 0, (int) (alpha * 0.30f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, searchX, searchY, searchW, searchH, round, 0.7f,
                new Color(12, 13, 18, (int) (alpha * 0.90f)), border);

        float font = Math.min(6.8f * s, searchPillH * 0.43f);
        boolean showCursor = searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L;
        String shown = searchQuery.isEmpty()
                ? (searchFocused ? "|" : "Search")
                : (searchQuery + (showCursor ? "|" : ""));
        Color queryCol = searchQuery.isEmpty() && !searchFocused
                ? new Color(150, 155, 170, alpha)
                : new Color(246, 248, 255, alpha);

        float textPad = 7f * s;
        clearW = searchQuery.isEmpty() ? 0f : 11f * s;
        ScissorUtil.start(ms, searchX + 3f * s, searchY, Math.max(1f, searchW - 6f * s - clearW), searchH);
        if (searchQuery.isEmpty() && !searchFocused) {
            Fonts.SF_MEDIUM.drawCenteredText(ms, shown, searchX + searchW / 2f, searchY + (searchH - font) / 2f, font, queryCol);
        } else {
            Fonts.SF_MEDIUM.drawText(ms, shown, searchX + textPad, searchY + (searchH - font) / 2f, font, queryCol);
        }
        ScissorUtil.stop(ms);

        if (clearW > 0f) {
            clearH = searchH;
            clearX = searchX + searchW - clearW - 2.5f * s;
            clearY = searchY;
            boolean clearHover = MouseUtil.isHovered(mouseX, mouseY, clearX, clearY, clearW, clearH);
            Fonts.SF_BOLD.drawCenteredText(ms, "×", clearX + clearW / 2f, clearY + (clearH - font) / 2f,
                    font + 0.6f * s, clearHover ? new Color(248, 250, 255, alpha) : new Color(160, 165, 180, alpha));
        }
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        boolean anyBinding = panels.stream()
                .flatMap(p -> p.getModuleComponents().stream())
                .anyMatch(m -> m.isBind() || m.getSettings().stream()
                        .anyMatch(s -> s instanceof BindComponent b && b.isBinding()));

        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (anyBinding) {
                forwardKey(input);
                return true;
            }
            if (themeEditor.isTyping()) {
                themeEditor.setTyping(false);
                return true;
            }
            if (searchFocused && !searchQuery.isEmpty()) {
                clearSearch();
                return true;
            }
            open = false;
            mc.mouse.lockCursor();
            return true;
        }

        if (searchFocused && !anyBinding && !themeEditor.isTyping()) {
            if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                return true;
            }
            if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                return true;
            }
        }

        if (themeEditor.isTyping()) {
            themeEditor.keyPressed(input.key(), input.scancode(), input.modifiers());
            return true;
        }

        if (!searchFocused || anyBinding) {
            forwardKey(input);
        }
        return super.keyPressed(input);
    }

    private void forwardKey(KeyInput input) {
        if (ClickGUIModule.getInstance().isCsStyle()) {
            csView.keyPressed(panels, input.key(), input.scancode(), input.modifiers());
        } else {
            panels.forEach(panel -> panel.keyPressed(input.key(), input.scancode(), input.modifiers()));
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int btn = click.button();

        if (themeEditor.isOpen() && MouseUtil.isHovered(mx, my, themeEditor.getX(), themeEditor.getY(), themeEditor.getWidth(), themeEditor.getHeight())) {
            searchFocused = false;
            themeEditor.mouseClicked(mx, my, btn);
            return true;
        }
        themeEditor.setTyping(false);

        if (ClickGUIModule.getInstance().isCsStyle()) {
            if (csView.mouseClicked(panels, mx, my, btn)) {
                return true;
            }
            if (btn == 0) searchFocused = false;
        } else {
            if (btn == 0) {
                if (clearW > 0f && MouseUtil.isHovered(mx, my, clearX, clearY, clearW, clearH)) {
                    clearSearch();
                    return true;
                }
                searchFocused = MouseUtil.isHovered(mx, my, searchX, searchY, searchW, searchH);
                if (searchFocused) return true;
            }

            for (Panel panel : panels) {
                if (panel.inPanel(mx, my)) {
                    panel.mouseClicked(mx, my, btn);
                    return true;
                }
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (ClickGUIModule.getInstance().isCsStyle()) {
            csView.mouseReleased(panels, click.x(), click.y(), click.button());
        } else {
            panels.forEach(panel -> panel.mouseReleased(click.x(), click.y(), click.button()));
        }
        themeEditor.mouseReleased(click.x(), click.y(), click.button());
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (themeEditor.handleScroll(mouseX, mouseY, verticalAmount)) {
            return true;
        }

        if (ClickGUIModule.getInstance().isCsStyle()) {
            if (csView.mouseScrolled(mouseX, mouseY, verticalAmount)) {
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }

        for (Panel panel : panels) {
            if (panel.handleScroll(mouseX, mouseY, verticalAmount)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (themeEditor.isTyping()) {
            return themeEditor.charTyped((char) input.codepoint(), input.modifiers());
        }
        if (searchFocused) {
            char c = (char) input.codepoint();
            if (!Character.isISOControl(c) && searchQuery.length() < 28) {
                searchQuery += c;
                return true;
            }
        }
        return super.charTyped(input);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
    @Override public boolean shouldPause() { return false; }
    @Override protected void applyBlur(DrawContext context) {}
}
