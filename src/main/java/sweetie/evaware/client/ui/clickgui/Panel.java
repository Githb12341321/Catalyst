package sweetie.evaware.client.ui.clickgui;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleManager;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.ui.UIComponent;
import sweetie.evaware.client.ui.clickgui.module.ModuleComponent;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Getter
public class Panel extends UIComponent {
    private final Category category;
    private final List<ModuleComponent> moduleComponents = new ArrayList<>();

    @Setter private int categoryIndex;

    private double scroll = 0.0;
    private float totalContentHeight = 0f;
    private final AnimationUtil scrollAnimation = new AnimationUtil();

    public Panel(Category category) {
        this.category = category;

        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module.getCategory() == category) {
                ModuleComponent moduleComponent = new ModuleComponent(module);
                moduleComponent.setRound(getRound());
                moduleComponents.add(moduleComponent);
            }
        }

        if (!moduleComponents.isEmpty()) {
            moduleComponents.getLast().setLast(true);
        }

        int index = categoryIndex;
        for (ModuleComponent module : moduleComponents) {
            module.setIndex(index);
            index += 45;
        }
    }

    @Override
    protected boolean usesPanelScale() {
        return true;
    }

    public void setFixedBounds(float x, float y, float width, float height) {
        setX(x);
        setY(y);
        setWidth(width);
        setHeight(height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        scrollAnimation.update();
        scrollAnimation.run(scroll, 320, Easing.EXPO_OUT);

        if (getWidth() <= 0f) setWidth(scaled(95f));
        if (getHeight() <= 0f) setHeight(scaled(240f));

        renderPanel(context, mouseX, mouseY, delta);
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        for (ModuleComponent module : moduleComponents) {
            if (matchesSearch(module)) {
                module.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (!inPanel(mouseX, mouseY)) return;

        for (ModuleComponent module : moduleComponents) {
            if (!matchesSearch(module)) continue;
            if (MouseUtil.isHovered(mouseX, mouseY, module.getX(), module.getY(), module.getWidth(), module.getHeight())) {
                module.mouseClicked(mouseX, mouseY, button);
                return;
            }
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        for (ModuleComponent module : moduleComponents) {
            if (!matchesSearch(module)) continue;
            module.mouseReleased(mouseX, mouseY, button);
        }
    }

    public boolean handleScroll(double mouseX, double mouseY, double verticalAmount) {
        float bodyHeight = getBodyHeight();
        if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            if (totalContentHeight > bodyHeight) {
                scroll += verticalAmount * scaled(18f);
                double minScroll = -(totalContentHeight - bodyHeight);
                scroll = MathHelper.clamp(scroll, minScroll, 0.0);
            }
            return true;
        }
        return false;
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        handleScroll(mouseX, mouseY, verticalAmount);
    }

    private void renderPanel(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack ms = RenderUtil.matrices();

        calcModules();

        float bodyH = getBodyHeight();
        float minScroll = Math.min(0f, -(totalContentHeight - bodyH));
        if (scroll < minScroll) scroll = minScroll;
        if (scroll > 0) scroll = 0;

        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        float round = getRound();

        // Dark frosted glass panel matching Nursultan aesthetic with thin outer border
        ClickGuiStyleUtil.drawPanelShell(ms, getX(), getY(), getWidth(), getHeight(), round, fullAlpha, 0.16f);

        // Aurora header: gradient tick, left title, live module-count chip.
        float headerH = getHeaderHeight();
        float fontSize = scaled(7.6f);
        float tickW = scaled(2.2f);
        float tickH = scaled(8.4f);
        float tickX = getX() + scaled(6f);
        float tickY = getY() + (headerH - tickH) / 2f;
        RenderUtil.GRADIENT_RECT.draw(ms, tickX, tickY, tickW, tickH, tickW * 0.5f,
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha),
                UIColors.primary(fullAlpha), UIColors.secondary(fullAlpha));

        String countText = String.valueOf(moduleComponents.size());
        float chipFont = scaled(5.5f);
        float chipW = Math.max(scaled(12f), Fonts.SF_MEDIUM.getWidth(countText, chipFont) + scaled(7f));
        float chipH = scaled(10f);
        float chipX = getX() + getWidth() - scaled(5f) - chipW;
        float chipY = getY() + (headerH - chipH) / 2f;
        ClickGuiStyleUtil.drawBorderedBox(ms, chipX, chipY, chipW, chipH, chipH * 0.5f, 0.6f,
                ColorUtil.setAlpha(UIColors.primary(), (int) (fullAlpha * 0.14f)),
                ColorUtil.setAlpha(UIColors.primary(), (int) (fullAlpha * 0.34f)));
        Fonts.SF_BOLD.drawCenteredText(ms, countText, chipX + chipW * 0.5f, chipY + (chipH - chipFont) * 0.5f,
                chipFont, UIColors.primary(fullAlpha));

        float titleX = tickX + tickW + scaled(4.5f);
        float titleMaxW = Math.max(scaled(10f), chipX - titleX - scaled(3f));
        ScissorUtil.start(ms, titleX, getY(), titleMaxW, headerH);
        Fonts.SF_BOLD.drawText(ms, category.getLabel(), titleX,
                getY() + (headerH - fontSize) / 2f + scaled(0.6f), fontSize,
                new Color(246, 248, 255, fullAlpha));
        ScissorUtil.stop(ms);

        RenderUtil.GRADIENT_RECT.draw(ms, getX() + scaled(4.5f), getY() + headerH - scaled(0.5f),
                Math.max(1f, getWidth() - scaled(9f)), Math.max(0.7f, scaled(0.7f)), 0f,
                UIColors.primary((int) (fullAlpha * 0.30f)), ColorUtil.setAlpha(Color.WHITE, (int) (fullAlpha * 0.05f)),
                UIColors.primary((int) (fullAlpha * 0.30f)), ColorUtil.setAlpha(Color.WHITE, (int) (fullAlpha * 0.05f)));

        float bodyY = getY() + headerH;
        ScissorUtil.start(ms, getX() + scaled(1.5f), bodyY, Math.max(1f, getWidth() - scaled(3f)), bodyH);
        for (ModuleComponent module : moduleComponents) {
            if (!matchesSearch(module)) continue;
            if (module.getY() + module.getHeight() < bodyY - 2f || module.getY() > bodyY + bodyH + 2f) continue;
            module.setAlpha(getAlpha());
            module.render(context, mouseX, mouseY, delta);
        }
        ScissorUtil.stop(ms);

        // Subtle thin scrollbar when content overflows fixed height
        if (totalContentHeight > bodyH + 1f && bodyH > scaled(14f)) {
            float barTrackH = bodyH - scaled(6f);
            float thumbH = Math.max(scaled(14f), barTrackH * (bodyH / totalContentHeight));
            float scrollFraction = (float) (-scrollAnimation.getValue() / Math.max(1f, totalContentHeight - bodyH));
            float thumbY = bodyY + scaled(3f) + (barTrackH - thumbH) * MathHelper.clamp(scrollFraction, 0f, 1f);
            RenderUtil.RECT.draw(ms, getX() + getWidth() - scaled(2.3f), thumbY,
                    scaled(1.1f), thumbH, scaled(0.55f),
                    new Color(215, 220, 238, (int) (fullAlpha * 0.45f)));
        }
    }

    private void calcModules() {
        float moduleY = scaled(1.5f);
        float marginX = scaled(4.5f);
        float cardGap = scaled(3.0f);

        for (ModuleComponent module : moduleComponents) {
            if (!matchesSearch(module)) continue;
            module.setWidth(getWidth() - marginX * 2f);
            module.setHeight(module.computeCardHeight());
            module.setRound(scaled(4.0f));
            module.setX(getX() + marginX);
            module.setY((float) (getY() + getHeaderHeight() + scrollAnimation.getValue() + moduleY));

            moduleY += module.getHeight() + cardGap;
        }

        totalContentHeight = Math.max(scaled(12f), moduleY + scaled(2.5f));
    }

    private boolean matchesSearch(ModuleComponent module) {
        String q = ScreenClickGUI.getInstance().getSearchQuery();
        if (q == null || q.isBlank()) return true;
        return module.getModule().getName().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT));
    }

    public float getBodyHeight() {
        return Math.max(scaled(24f), getHeight() - getHeaderHeight() - scaled(4.0f));
    }

    public float getHeaderHeight() {
        return scaled(20f);
    }

    public float getRound() {
        return scaled(6.5f);
    }

    public boolean inPanel(double mouseX, double mouseY) {
        return MouseUtil.isHovered(mouseX, mouseY, getX(), getY() + getHeaderHeight(), getWidth(), getBodyHeight());
    }
}
