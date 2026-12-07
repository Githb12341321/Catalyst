package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.ExpandableComponent;

import java.awt.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModeComponent extends ExpandableComponent.ExpandableSettingComponent {
    private final ModeSetting setting;
    private final List<ClickGuiStyleUtil.ChipBound> bounds = new ArrayList<>();
    private final Map<String, AnimationUtil> modeAnimations = new HashMap<>();

    public ModeComponent(ModeSetting setting) {
        super(setting);
        this.setting = setting;
        for (String mode : setting.getModes()) {
            AnimationUtil anim = new AnimationUtil();
            anim.setValue(setting.is(mode) ? 1.0 : 0.0);
            modeAnimations.put(mode, anim);
        }
        setHeight(computeHeight(scaled(80f)));
    }

    @Override
    public float computeHeight(float availableWidth) {
        boolean csStyle = ClickGUIModule.getInstance().isCsStyle();
        if (csStyle) {
            updateOpen();
            float rowH = scaled(16.0f);
            float anim = getValue();
            if (anim <= 0.01f) return rowH;
            float chipsH = ClickGuiStyleUtil.layoutChips(setting.getModes(), 0f, 0f,
                    Math.max(20f, availableWidth - scaled(4f)), getScale(), null);
            return rowH + (chipsH + scaled(3.5f)) * anim;
        }

        float headerH = scaled(9.5f);
        float chipsH = ClickGuiStyleUtil.layoutChips(setting.getModes(), 0f, 0f, Math.max(20f, availableWidth), getScale(), null);
        return headerH + (chipsH > 0f ? scaled(1.5f) + chipsH : 0f) + scaled(1.5f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack ms = RenderUtil.matrices();
        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        if (ClickGUIModule.getInstance().isCsStyle()) {
            updateOpen();
            float rowH = scaled(16.0f);
            float anim = getValue();

            ClickGuiStyleUtil.drawInspectorDropdownRow(ms, getX(), getY(), getWidth(), rowH,
                    setting.getName(), setting.getValue(), isOpen(), mouseX, mouseY, getScale(), fullAlpha);

            float chipsW = Math.max(20f, getWidth() - scaled(4f));
            float chipsH = ClickGuiStyleUtil.layoutChips(setting.getModes(), getX() + scaled(2f),
                    getY() + rowH + scaled(1.5f), chipsW, getScale(), bounds);
            float totalH = rowH + (chipsH > 0f ? (chipsH + scaled(3.5f)) * anim : 0f);
            setHeight(totalH);

            if (anim > 0.02f && !bounds.isEmpty()) {
                int chipAlpha = (int) (fullAlpha * anim);
                ScissorUtil.start(ms, getX(), getY() + rowH, getWidth(), Math.max(1f, totalH - rowH));
                ClickGuiStyleUtil.drawChips(ms, bounds, setting::is, modeAnimations, mouseX, mouseY, getScale(), chipAlpha);
                ScissorUtil.stop(ms);
            }
            return;
        }

        float labelFont = scaled(6.0f);
        float headerH = scaled(9.5f);
        Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), getY() + (headerH - labelFont) / 2f,
                getWidth(), labelFont, new Color(214, 218, 230, fullAlpha), scaled(14f),
                Duration.ofMillis(2600), Duration.ofMillis(450));

        float chipsY = getY() + headerH + scaled(1.5f);
        float chipsH = ClickGuiStyleUtil.layoutChips(setting.getModes(), getX(), chipsY, getWidth(), getScale(), bounds);
        ClickGuiStyleUtil.drawChips(ms, bounds, setting::is, modeAnimations, mouseX, mouseY, getScale(), fullAlpha);

        setHeight(headerH + (chipsH > 0f ? scaled(1.5f) + chipsH : 0f) + scaled(1.5f));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (ClickGUIModule.getInstance().isCsStyle()) {
            float rowH = scaled(16.0f);
            if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), rowH)) {
                if (button == 0) {
                    toggleOpen();
                } else if (button == 1 && !setting.getModes().isEmpty()) {
                    int idx = setting.getModes().indexOf(setting.getValue());
                    setting.setValue(setting.getModes().get((idx + 1) % setting.getModes().size()));
                }
                return;
            }
            if (isNotOver()) return;
        }

        if (button != 0) return;
        for (ClickGuiStyleUtil.ChipBound bound : bounds) {
            if (MouseUtil.isHovered(mouseX, mouseY, bound.x(), bound.y(), bound.w(), bound.h())) {
                setting.setValue(bound.label());
                return;
            }
        }
    }

    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
