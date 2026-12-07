package sweetie.evaware.client.ui.clickgui.module.settings;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.module.setting.BindSetting;
import sweetie.evaware.api.system.backend.KeyStorage;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.ui.clickgui.ClickGuiStyleUtil;
import sweetie.evaware.client.ui.clickgui.module.SettingComponent;

import java.awt.*;

public class BindComponent extends SettingComponent {
    private final BindSetting setting;
    private final AnimationUtil animation = new AnimationUtil();
    private boolean bind;

    public boolean isBinding() {
        return bind;
    }

    public BindComponent(BindSetting setting) {
        super(setting);
        this.setting = setting;
        setHeight(computeHeight(scaled(80f)));
    }

    @Override
    public float computeHeight(float availableWidth) {
        return scaled(12.5f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float h = computeHeight(getWidth());
        setHeight(h);

        MatrixStack ms = RenderUtil.matrices();
        animation.update();
        animation.run(bind ? 1.0 : 0.0, 220, Easing.EXPO_OUT);

        int fullAlpha = MathHelper.clamp((int) (getAlpha() * 255f), 0, 255);
        if (fullAlpha <= 2) return;

        float fontSize = scaled(6.0f);
        float pillFont = scaled(5.4f);

        String valueText = bind ? "..." : (setting.getValue() == -999 ? "None" : KeyStorage.getBind(setting.getValue()));
        float pillW = Math.max(scaled(16f), Fonts.SF_MEDIUM.getWidth(valueText, pillFont) + scaled(6.0f));
        float pillH = scaled(9.5f);
        float pillX = getX() + getWidth() - pillW;
        float pillY = getY() + (h - pillH) / 2f;

        Fonts.SF_MEDIUM.drawText(ms, setting.getName(), getX(), getY() + (h - fontSize) / 2f,
                fontSize, new Color(214, 218, 230, fullAlpha));

        Color border = bind
                ? UIColors.primary((int) (fullAlpha * 0.78f))
                : new Color(255, 255, 255, (int) (fullAlpha * 0.14f));
        ClickGuiStyleUtil.drawBorderedBox(ms, pillX, pillY, pillW, pillH, scaled(2.4f), 0.6f,
                new Color(30, 32, 40, (int) (fullAlpha * 0.92f)), border);
        Fonts.SF_MEDIUM.drawCenteredText(ms, valueText, pillX + pillW / 2f, pillY + (pillH - pillFont) / 2f,
                pillFont, bind ? UIColors.primary(fullAlpha) : new Color(235, 238, 248, fullAlpha));
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        if (bind) {
            boolean clear = keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_ESCAPE;
            setting.setValue(clear ? -999 : keyCode);
            bind = false;
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (bind && button != 1 && button != 0) {
            setting.setValue(-100 + button);
            bind = false;
            return;
        }

        if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            bind = !bind;
        }
    }

    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
