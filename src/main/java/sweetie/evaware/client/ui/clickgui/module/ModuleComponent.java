package sweetie.evaware.client.ui.clickgui.module;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.setting.*;
import sweetie.evaware.api.system.backend.KeyStorage;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.math.TimerUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.settings.*;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

@Getter
public class ModuleComponent extends ExpandableComponent {
    private final List<SettingComponent> settings = new ArrayList<>();
    private final Module module;
    @Setter private float round;
    @Setter private boolean last;
    @Setter private int index;

    private boolean bind;
    private final TimerUtil shakeTimer = new TimerUtil();

    private final AnimationUtil enableAnimation = new AnimationUtil();
    private final AnimationUtil bindAnimation = new AnimationUtil();
    private final AnimationUtil hoverAnimation = new AnimationUtil();

    // CS:GO card interactive button bounds for LMB settings expand
    private float csGearX, csGearY, csGearW, csGearH;

    public ModuleComponent(Module module) {
        this.module = module;

        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof BooleanSetting bool) {
                settings.add(new BooleanComponent(bool));
            } else if (setting instanceof MultiBooleanSetting multi) {
                settings.add(new MultiBooleanComponent(multi));
            } else if (setting instanceof ModeSetting mode) {
                settings.add(new ModeComponent(mode));
            } else if (setting instanceof SliderSetting slider) {
                settings.add(new SliderComponent(slider));
            } else if (setting instanceof ColorSetting color) {
                settings.add(new ColorComponent(color));
            } else if (setting instanceof RunSetting run) {
                settings.add(new ButtonComponent(run));
            } else if (setting instanceof BindSetting keyBind) {
                settings.add(new BindComponent(keyBind));
            }
        }

        enableAnimation.setValue(module.isEnabled() ? 1.0 : 0.0);
    }

    @Override
    protected boolean usesPanelScale() {
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (ClickGUIModule.getInstance().isCsStyle()) {
            renderCsCard(context, mouseX, mouseY, delta);
        } else {
            renderPanelRow(context, mouseX, mouseY, delta);
        }
    }

    private void updateCommonAnimations(int mouseX, int mouseY, float headerH) {
        updateOpen();
        hoverAnimation.update();
        enableAnimation.update();
        bindAnimation.update();
        bindAnimation.run(bind ? 1.0 : 0.0, 350, Easing.EXPO_OUT);
        hoverAnimation.run(MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), headerH) ? 1.0 : 0.0, 240, Easing.QUINT_OUT);
        enableAnimation.run(module.isEnabled() ? 1.0 : 0.0, 220, Easing.EXPO_OUT);
    }

    /**
     * Nursultan-inspired bordered module card inside a category panel.
     */
    private void renderPanelRow(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack ms = RenderUtil.matrices();
        float headerH = getPanelHeaderHeight();
        updateCommonAnimations(mouseX, mouseY, headerH);

        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        float enabled = (float) enableAnimation.getValue();
        float hovered = (float) hoverAnimation.getValue();
        float openAnim = getAnim();

        float cardRound = scaled(4.0f);
        float totalH = Math.max(headerH, getHeight());

        // Crisp Nursultan bordered card: dark obsidian when off -> brighter elevated surface + border when on
        Color offBorder = new Color(255, 255, 255, (int) (fullAlpha * (0.12f + hovered * 0.14f)));
        Color onBorder = ColorUtil.setAlpha(ColorUtil.lerp(new Color(175, 180, 198), UIColors.primary(), 0.45f),
                (int) (fullAlpha * 0.85f));
        Color cardBorder = ColorUtil.lerp(offBorder, onBorder, enabled);

        Color offFill = new Color(19, 20, 27, (int) (fullAlpha * (0.82f + hovered * 0.10f)));
        Color onFill = ColorUtil.setAlpha(ColorUtil.lerp(new Color(62, 65, 78), UIColors.primary(), 0.28f),
                (int) (fullAlpha * 0.90f));
        Color headerFill = ColorUtil.lerp(offFill, onFill, enabled);

        if (openAnim > 0.04f) {
            // Single outer card border wrapping both header and settings drawer cleanly
            ClickGuiStyleUtil.drawBorderedBox(ms, getX(), getY(), getWidth(), totalH, cardRound, 0.7f,
                    new Color(14, 15, 21, (int) (fullAlpha * 0.92f)), cardBorder);

            float inset = 0.7f;
            float topR = Math.max(0f, cardRound - inset * 0.6f);
            Vector4f topRad = new Vector4f(topR, topR, 0f, 0f);
            RenderUtil.RECT.draw(ms, getX() + inset, getY() + inset, getWidth() - inset * 2f, headerH - inset,
                    topRad, headerFill);
            RenderUtil.RECT.draw(ms, getX() + scaled(4f), getY() + headerH, getWidth() - scaled(8f), 0.6f, 0f,
                    new Color(255, 255, 255, (int) (fullAlpha * openAnim * 0.10f)));

            renderSettingsContent(context, mouseX, mouseY, delta, headerH, openAnim, scaled(5.0f));
        } else {
            ClickGuiStyleUtil.drawBorderedBox(ms, getX(), getY(), getWidth(), headerH, cardRound, 0.7f,
                    headerFill, cardBorder);
        }

        // Aurora cap: lit when the module is active, faint on hover.
        float capStrength = Math.max(enabled, hovered * 0.38f);
        if (capStrength > 0.03f) {
            int capAlpha = (int) (fullAlpha * capStrength * 0.92f);
            float capInset = scaled(4.5f);
            RenderUtil.GRADIENT_RECT.draw(ms, getX() + capInset, getY(), getWidth() - capInset * 2f, 1.05f, 0.5f,
                    UIColors.primary(capAlpha), UIColors.secondary(capAlpha),
                    UIColors.primary(capAlpha), UIColors.secondary(capAlpha));
        }

        float nameAnim = 1f - (float) bindAnimation.getValue();
        float bindAnim = (float) bindAnimation.getValue();
        float fontSize = scaled(6.9f);
        float textY = getY() + (headerH - fontSize) / 2f;
        float textLeft = getX() + scaled(6.0f);

        renderTitleOrBind(ms, nameAnim, bindAnim, fontSize, textLeft, textY, headerH, fullAlpha, enabled);

        if (bindAnim <= 0.02f) {
            float rightPad = getX() + getWidth() - scaled(5.5f);
            if (!settings.isEmpty()) {
                float dashW = scaled(4.5f);
                float dashH = scaled(1.05f);
                float dashX = rightPad - dashW;
                float dashY = getY() + (headerH - dashH) / 2f;
                Color dashCol = ColorUtil.lerp(
                        new Color(160, 165, 180, (int) (fullAlpha * 0.80f)),
                        new Color(248, 250, 255, fullAlpha),
                        Math.max(enabled * 0.7f, openAnim)
                );
                RenderUtil.RECT.draw(ms, dashX, dashY, dashW, dashH, dashH * 0.5f, dashCol);
                if (openAnim < 0.5f) {
                    // Subtle second vertical stroke morphing '+' -> '-' when expanded
                    float vH = dashW * (1f - openAnim);
                    if (vH > 0.6f) {
                        RenderUtil.RECT.draw(ms, dashX + (dashW - dashH) / 2f, getY() + (headerH - vH) / 2f,
                                dashH, vH, dashH * 0.5f, dashCol);
                    }
                }
                rightPad = dashX - scaled(4.0f);
            }
            if (module.hasBind()) {
                drawBindBadge(ms, KeyStorage.getBind(module.getBind()), rightPad, getY(), headerH, fullAlpha);
            }
        }
    }

    /**
     * CS:GO GroupBox card with toggle switch, bind chip, and inset settings.
     */
    private void renderCsCard(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack ms = RenderUtil.matrices();
        float headerH = getCsHeaderHeight();
        updateCommonAnimations(mouseX, mouseY, headerH);

        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        float enabled = (float) enableAnimation.getValue();
        float hovered = (float) hoverAnimation.getValue();
        float openAnim = getAnim();

        float cardRound = scaled(5f);
        float totalH = Math.max(headerH, getHeight());

        Color offBorder = new Color(36, 39, 54, (int) (fullAlpha * (0.78f + hovered * 0.22f)));
        Color onBorder = UIColors.primary((int) (fullAlpha * 0.78f));
        Color borderCol = ColorUtil.lerp(offBorder, onBorder, enabled);
        RenderUtil.RECT.draw(ms, getX(), getY(), getWidth(), totalH, cardRound, borderCol);

        Color offBody = new Color(16, 17, 25, (int) (fullAlpha * 0.94f));
        Color onBody = ColorUtil.lerp(new Color(18, 20, 30), UIColors.primary(), 0.14f);
        Color cardBg = ColorUtil.setAlpha(ColorUtil.lerp(offBody, onBody, enabled), (int) (fullAlpha * 0.95f));
        RenderUtil.RECT.draw(ms, getX() + 0.7f, getY() + 0.7f, getWidth() - 1.4f, totalH - 1.4f, cardRound - 0.5f, cardBg);

        if (enabled > 0.04f) {
            int topA = (int) (fullAlpha * enabled * 0.90f);
            RenderUtil.GRADIENT_RECT.draw(ms, getX() + scaled(8f), getY() + 0.7f, getWidth() - scaled(16f), scaled(1.2f),
                    scaled(0.5f), UIColors.primary(topA), UIColors.secondary(topA),
                    UIColors.primary(topA), UIColors.secondary(topA));
        }

        if (openAnim > 0.0f) {
            RenderUtil.RECT.draw(ms, getX() + scaled(4f), getY() + headerH, getWidth() - scaled(8f), scaled(0.7f), 0f,
                    new Color(45, 48, 66, (int) (fullAlpha * openAnim * 0.55f)));
            float drawerH = Math.max(0f, getHeight() - headerH);
            if (drawerH > 0.5f) {
                float drawerRound = (cardRound - 0.8f) * openAnim;
                RenderUtil.RECT.draw(ms, getX() + 0.7f, getY() + headerH, getWidth() - 1.4f, drawerH - 0.7f,
                        new Vector4f(0f, 0f, drawerRound, drawerRound),
                        new Color(12, 13, 20, (int) (getAlpha() * openAnim * 225f)));
            }
            renderSettingsContent(context, mouseX, mouseY, delta, headerH, openAnim, scaled(6.0f));
        }

        float nameAnim = 1f - (float) bindAnimation.getValue();
        float bindAnim = (float) bindAnimation.getValue();
        float fontSize = scaled(7.5f);
        float textY = getY() + (headerH - fontSize) / 2f;
        float textLeft = getX() + scaled(7.5f);

        renderTitleOrBind(ms, nameAnim, bindAnim, fontSize, textLeft, textY, headerH, fullAlpha, enabled);

        csGearW = 0f;
        if (bindAnim <= 0.02f) {
            float rightX = getX() + getWidth() - scaled(7f);

            float swW = scaled(17f);
            float swH = scaled(8.8f);
            float swX = rightX - swW;
            float swY = getY() + (headerH - swH) / 2f;
            Color trackOff = new Color(34, 37, 50, fullAlpha);
            Color trackOn1 = UIColors.primary(fullAlpha);
            Color trackOn2 = UIColors.secondary(fullAlpha);
            Color tr1 = ColorUtil.lerp(trackOff, trackOn1, enabled);
            Color tr2 = ColorUtil.lerp(trackOff, trackOn2, enabled);
            RenderUtil.GRADIENT_RECT.draw(ms, swX, swY, swW, swH, swH * 0.5f, tr1, tr2, tr1, tr2);

            float knobD = swH - scaled(2.4f);
            float knobX = swX + scaled(1.2f) + (swW - knobD - scaled(2.4f)) * enabled;
            float knobY = swY + (swH - knobD) / 2f;
            Color knobCol = ColorUtil.lerp(new Color(155, 160, 180, fullAlpha), new Color(255, 255, 255, fullAlpha), enabled);
            RenderUtil.RECT.draw(ms, knobX, knobY, knobD, knobD, knobD * 0.5f, knobCol);

            rightX = swX - scaled(4.5f);

            if (!settings.isEmpty()) {
                csGearW = scaled(11f);
                csGearH = scaled(10f);
                csGearX = rightX - csGearW;
                csGearY = getY() + (headerH - csGearH) / 2f;
                boolean gearHover = MouseUtil.isHovered(mouseX, mouseY, csGearX, csGearY, csGearW, csGearH);
                Color gearBg = openAnim > 0.5f
                        ? UIColors.primary((int) (fullAlpha * 0.45f))
                        : new Color(28, 30, 44, (int) (fullAlpha * (gearHover ? 0.95f : 0.72f)));
                RenderUtil.RECT.draw(ms, csGearX, csGearY, csGearW, csGearH, scaled(2.5f), gearBg);

                String glyph = openAnim > 0.5f ? "−" : "+";
                float gSize = scaled(6.6f);
                Fonts.SF_BOLD.drawCenteredText(ms, glyph, csGearX + csGearW / 2f, csGearY + (csGearH - gSize) / 2f,
                        gSize, openAnim > 0.5f ? UIColors.textColor(fullAlpha) : UIColors.inactiveTextColor(fullAlpha));

                rightX = csGearX - scaled(4f);
            }

            if (module.hasBind()) {
                drawBindBadge(ms, KeyStorage.getBind(module.getBind()), rightX, getY(), headerH, fullAlpha);
            }
        }
    }

    private void renderTitleOrBind(
            MatrixStack ms,
            float nameAnim,
            float bindAnim,
            float fontSize,
            float textLeft,
            float textY,
            float headerH,
            int fullAlpha,
            float enabled
    ) {
        int bindAlpha1 = (int) (nameAnim * fullAlpha);
        int bindAlpha2 = (int) (bindAnim * fullAlpha);
        Color textColor1 = ColorUtil.lerp(
                new Color(188, 192, 206, bindAlpha1),
                new Color(252, 253, 255, bindAlpha1),
                enabled
        );
        Color textColor2 = UIColors.primary(bindAlpha2);
        String bindText = bind ? "Press key..." : "Bind: " + KeyStorage.getBind(module.getBind());

        boolean showBindSlide = bindAnim > 0.01f;
        if (showBindSlide) ScissorUtil.start(ms, getX(), getY(), getWidth(), headerH);
        if (nameAnim > 0.01f) {
            (enabled > 0.5f ? Fonts.SF_SEMIBOLD : Fonts.SF_MEDIUM)
                    .drawText(ms, module.getName(), textLeft, textY, fontSize, textColor1);
        }
        if (bindAnim > 0.01f) {
            Fonts.SF_SEMIBOLD.drawCenteredText(ms, bindText, getX() + getWidth() / 2f, textY, fontSize, textColor2);
        }
        if (showBindSlide) ScissorUtil.stop(ms);
    }

    private void drawBindBadge(MatrixStack ms, String key, float rightEdgeX, float rowY, float headerH, int fullAlpha) {
        float keySize = scaled(5.2f);
        float keyW = Fonts.SF_MEDIUM.getWidth(key, keySize) + scaled(4.0f);
        float keyH = keySize + scaled(2.4f);
        float keyX = rightEdgeX - keyW;
        float keyY = rowY + (headerH - keyH) / 2f;
        ClickGuiStyleUtil.drawBorderedBox(ms, keyX, keyY, keyW, keyH, scaled(2f), 0.6f,
                new Color(28, 30, 40, (int) (fullAlpha * 0.88f)),
                new Color(255, 255, 255, (int) (fullAlpha * 0.14f)));
        Fonts.SF_MEDIUM.drawCenteredText(ms, key, keyX + keyW / 2f, rowY + (headerH - keySize) / 2f,
                keySize, new Color(178, 182, 196, fullAlpha));
    }

    private void renderSettingsContent(
            DrawContext context,
            int mouseX,
            int mouseY,
            float delta,
            float headerH,
            float openAnim,
            float padX
    ) {
        float innerW = Math.max(20f, getWidth() - padX * 2f);
        float settingGap = scaled(2.4f);
        float componentY = getY() + headerH + scaled(3.0f) * openAnim;

        ScissorUtil.start(RenderUtil.matrices(), getX() + 0.7f, getY() + headerH,
                Math.max(1f, getWidth() - 1.4f), Math.max(0f, getHeight() - headerH));
        renderSettingsList(context, getX() + padX, componentY, innerW, settingGap, openAnim * getAlpha(), openAnim, mouseX, mouseY, delta);
        ScissorUtil.stop(RenderUtil.matrices());
    }

    public float renderSettingsList(
            DrawContext context,
            float startX,
            float startY,
            float innerW,
            float settingGap,
            float alphaMul,
            float yScale,
            int mouseX,
            int mouseY,
            float delta
    ) {
        float cursorY = startY;
        for (SettingComponent setting : settings) {
            setting.getVisibleAnimation().update();
            setting.getVisibleAnimation().run(setting.getSetting().isVisible() ? 1.0 : 0.0, 120, Easing.SINE_OUT);
            float visibleAnim = (float) setting.getVisibleAnimation().getValue();
            if (visibleAnim > 0.0f) {
                setting.setX(startX);
                setting.setY(cursorY);
                setting.setWidth(innerW);
                setting.setAlpha(visibleAnim * alphaMul);

                setting.render(context, mouseX, mouseY, delta);
                cursorY += ((setting.getHeight() + settingGap) * visibleAnim) * yScale;
            }
        }
        return cursorY - startY;
    }

    public float measureSettingsHeight(float innerW, float settingGap) {
        float settingOffset = 0f;
        for (SettingComponent setting : settings) {
            setting.getVisibleAnimation().update();
            setting.getVisibleAnimation().run(setting.getSetting().isVisible() ? 1.0 : 0.0, 120, Easing.SINE_OUT);
            float visibleAnim = (float) setting.getVisibleAnimation().getValue();
            if (visibleAnim > 0f) {
                float h = setting.computeHeight(innerW);
                settingOffset += (h + settingGap) * visibleAnim;
            }
        }
        return settingOffset;
    }

    public float computeCardHeight() {
        float headerH = getActiveHeaderHeight();
        float openAnim = getAnim();
        if (openAnim <= 0f) return headerH;

        float padX = ClickGUIModule.getInstance().isCsStyle() ? scaled(6.0f) : scaled(5.0f);
        float innerW = Math.max(20f, getWidth() - padX * 2f);
        float settingOffset = measureSettingsHeight(innerW, scaled(2.4f));
        return headerH + (settingOffset + scaled(3.5f)) * openAnim;
    }

    public float getActiveHeaderHeight() {
        return ClickGUIModule.getInstance().isCsStyle() ? getCsHeaderHeight() : getPanelHeaderHeight();
    }

    public float getPanelHeaderHeight() {
        return scaled(17.5f);
    }

    public float getCsHeaderHeight() {
        return scaled(21f);
    }

    public float getDefaultHeight() {
        return getActiveHeaderHeight();
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        if (bind) {
            boolean deleteButton = keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE;
            module.setBind(deleteButton ? -999 : keyCode);
            bind = false;
            return;
        }

        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9f) continue;
            setting.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        float headerH = getActiveHeaderHeight();
        boolean hoveredHeader = MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), headerH);

        if (bind && button != 1 && button != 2 && button != 0) {
            module.setBind(-100 + button);
            bind = false;
            return;
        }

        if (hoveredHeader) {
            if (ClickGUIModule.getInstance().isCsStyle() && button == 0 && csGearW > 0f
                    && MouseUtil.isHovered(mouseX, mouseY, csGearX, csGearY, csGearW, csGearH)) {
                toggleSettingsDrawer();
                return;
            }

            switch (button) {
                case 0 -> module.toggle();
                case 1 -> toggleSettingsDrawer();
                case 2 -> bind = !bind;
            }
            return;
        }

        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9f) continue;
            setting.mouseClicked(mouseX, mouseY, button);
        }
    }

    public void toggleBind() {
        bind = !bind;
    }

    private void toggleSettingsDrawer() {
        if (!settings.isEmpty()) {
            toggleOpen();
        }
        if (!isOpen()) {
            for (SettingComponent setting : settings) {
                if (setting instanceof ExpandableSettingComponent e) {
                    e.setOpen(false);
                }
            }
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9f) continue;
            setting.mouseReleased(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
    }
}
