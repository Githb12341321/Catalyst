package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.module.setting.RunSetting;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.SettingComponent;

import java.awt.*;

public class ButtonComponent extends SettingComponent {
    private final RunSetting setting;
    private final AnimationUtil hoverAnimation = new AnimationUtil();

    public ButtonComponent(RunSetting setting) {
        super(setting);
        this.setting = setting;
        setHeight(computeHeight(scaled(80f)));
    }

    @Override
    public float computeHeight(float availableWidth) {
        return scaled(13.5f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float h = computeHeight(getWidth());
        setHeight(h);

        MatrixStack ms = RenderUtil.matrices();
        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        boolean hovered = MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), h);
        hoverAnimation.update();
        hoverAnimation.run(hovered ? 1.0 : 0.0, 220, Easing.EXPO_OUT);
        float hover = (float) hoverAnimation.getValue();

        Color fill = ColorUtil.lerp(
                new Color(28, 30, 38, (int) (fullAlpha * 0.90f)),
                new Color(44, 47, 60, (int) (fullAlpha * 0.96f)),
                hover
        );
        Color border = new Color(255, 255, 255, (int) (fullAlpha * (0.14f + hover * 0.16f)));
        ClickGuiStyleUtil.drawBorderedBox(ms, getX(), getY(), getWidth(), h, scaled(3.0f), 0.7f, fill, border);

        float fontSize = scaled(5.9f);
        Fonts.SF_MEDIUM.drawCenteredText(ms, setting.getName(), getX() + getWidth() / 2f,
                getY() + (h - fontSize) / 2f, fontSize, new Color(242, 244, 252, fullAlpha));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            if (setting.getValue() != null) {
                setting.getValue().run();
            }
        }
    }

    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
