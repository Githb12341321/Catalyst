package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.MultiBooleanSetting;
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

public class MultiBooleanComponent extends ExpandableComponent.ExpandableSettingComponent {
    private final MultiBooleanSetting setting;
    private final List<ClickGuiStyleUtil.ChipBound> bounds = new ArrayList<>();
    private final Map<String, AnimationUtil> optionAnimations = new HashMap<>();

    public MultiBooleanComponent(MultiBooleanSetting setting) {
        super(setting);
        this.setting = setting;
        for (BooleanSetting bool : setting.getValue()) {
            AnimationUtil anim = new AnimationUtil();
            anim.setValue(bool.getValue() ? 1.0 : 0.0);
            optionAnimations.put(bool.getName(), anim);
        }
        setHeight(computeHeight(scaled(80f)));
    }

    private List<String> getVisibleLabels() {
        List<String> labels = new ArrayList<>();
        for (BooleanSetting bool : setting.getValue()) {
            if (bool.isVisible()) {
                labels.add(bool.getName());
            }
        }
        return labels;
    }

    private String buildSummaryText() {
        StringBuilder sb = new StringBuilder();
        for (BooleanSetting bool : setting.getValue()) {
            if (bool.isVisible() && bool.getValue()) {
                if (!sb.isEmpty()) sb.append(", ");
                sb.append(bool.getName());
            }
        }
        return sb.isEmpty() ? "None" : sb.toString();
    }

    private BooleanSetting findOption(String name) {
        for (BooleanSetting bool : setting.getValue()) {
            if (bool.getName().equals(name)) return bool;
        }
        return null;
    }

    @Override
    public float computeHeight(float availableWidth) {
        boolean csStyle = ClickGUIModule.getInstance().isCsStyle();
        if (csStyle) {
            updateOpen();
            float rowH = scaled(16.0f);
            float anim = getValue();
            if (anim <= 0.01f) return rowH;
            float chipsH = ClickGuiStyleUtil.layoutChips(getVisibleLabels(), 0f, 0f,
                    Math.max(20f, availableWidth - scaled(4f)), getScale(), null);
            return rowH + (chipsH + scaled(3.5f)) * anim;
        }

        float headerH = scaled(9.5f);
        float chipsH = ClickGuiStyleUtil.layoutChips(getVisibleLabels(), 0f, 0f, Math.max(20f, availableWidth), getScale(), null);
        return headerH + (chipsH > 0f ? scaled(1.5f) + chipsH : 0f) + scaled(1.5f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack ms = RenderUtil.matrices();
        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        List<String> labels = getVisibleLabels();
        int enabledCount = 0;
        for (BooleanSetting bool : setting.getValue()) {
            if (bool.isVisible() && bool.getValue()) enabledCount++;
        }

        if (ClickGUIModule.getInstance().isCsStyle()) {
            updateOpen();
            float rowH = scaled(16.0f);
            float anim = getValue();

            ClickGuiStyleUtil.drawInspectorDropdownRow(ms, getX(), getY(), getWidth(), rowH,
                    setting.getName(), buildSummaryText(), isOpen(), mouseX, mouseY, getScale(), fullAlpha);

            float chipsW = Math.max(20f, getWidth() - scaled(4f));
            float chipsH = ClickGuiStyleUtil.layoutChips(labels, getX() + scaled(2f),
                    getY() + rowH + scaled(1.5f), chipsW, getScale(), bounds);
            float totalH = rowH + (chipsH > 0f ? (chipsH + scaled(3.5f)) * anim : 0f);
            setHeight(totalH);

            if (anim > 0.02f && !bounds.isEmpty()) {
                int chipAlpha = (int) (fullAlpha * anim);
                ScissorUtil.start(ms, getX(), getY() + rowH, getWidth(), Math.max(1f, totalH - rowH));
                ClickGuiStyleUtil.drawChips(ms, bounds, name -> {
                    BooleanSetting opt = findOption(name);
                    return opt != null && opt.getValue();
                }, optionAnimations, mouseX, mouseY, getScale(), chipAlpha);
                ScissorUtil.stop(ms);
            }
            return;
        }

        float labelFont = scaled(6.0f);
        float countFont = scaled(5.5f);
        float headerH = scaled(9.5f);

        String countText = enabledCount + "/" + labels.size();
        float countW = Fonts.SF_MEDIUM.getWidth(countText, countFont);

        Fonts.SF_MEDIUM.drawWrap(ms, setting.getName(), getX(), getY() + (headerH - labelFont) / 2f,
                Math.max(10f, getWidth() - countW - scaled(4f)), labelFont,
                new Color(214, 218, 230, fullAlpha), scaled(14f),
                Duration.ofMillis(2600), Duration.ofMillis(450));
        Fonts.SF_MEDIUM.drawText(ms, countText, getX() + getWidth() - countW,
                getY() + (headerH - countFont) / 2f, countFont,
                new Color(145, 150, 166, fullAlpha));

        float chipsY = getY() + headerH + scaled(1.5f);
        float chipsH = ClickGuiStyleUtil.layoutChips(labels, getX(), chipsY, getWidth(), getScale(), bounds);
        ClickGuiStyleUtil.drawChips(ms, bounds, name -> {
            BooleanSetting opt = findOption(name);
            return opt != null && opt.getValue();
        }, optionAnimations, mouseX, mouseY, getScale(), fullAlpha);

        setHeight(headerH + (chipsH > 0f ? scaled(1.5f) + chipsH : 0f) + scaled(1.5f));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (ClickGUIModule.getInstance().isCsStyle()) {
            float rowH = scaled(16.0f);
            if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), rowH)) {
                if (button == 0) toggleOpen();
                return;
            }
            if (isNotOver()) return;
        }

        if (button != 0) return;
        for (ClickGuiStyleUtil.ChipBound bound : bounds) {
            if (MouseUtil.isHovered(mouseX, mouseY, bound.x(), bound.y(), bound.w(), bound.h())) {
                BooleanSetting opt = findOption(bound.label());
                if (opt != null) opt.toggle();
                return;
            }
        }
    }

    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
