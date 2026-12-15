package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.client.ui.clickgui.ScreenClickGUI;
import sweetie.evaware.client.ui.theme.ThemeEditor;

@ModuleRegister(name = "Click GUI", category = Category.RENDER, bind = GLFW.GLFW_KEY_RIGHT_SHIFT)
public class ClickGUIModule extends Module {
    @Getter private static final ClickGUIModule instance = new ClickGUIModule();

    public static final String STYLE_PANEL = "Panel";
    public static final String STYLE_CS = "CS";

    public static final float DEFAULT_PANEL_SCALE = 0.85f;
    public static final float DEFAULT_PANEL_WIDTH = 82f;
    public static final float DEFAULT_PANEL_HEIGHT = 190f;

    public final ModeSetting guiStyle = new ModeSetting("Style")
            .value(STYLE_PANEL)
            .values(STYLE_PANEL, STYLE_CS)
            .onAction(() -> {
                if (mc != null && mc.currentScreen instanceof ScreenClickGUI) {
                    ThemeEditor.getInstance().setOpen(isPanelStyle());
                }
            });

    public final SliderSetting panelScale = new SliderSetting("Panel Scale")
            .value(DEFAULT_PANEL_SCALE)
            .range(0.60f, 1.25f)
            .step(0.05f)
            .setVisible(this::isPanelStyle);

    public final SliderSetting panelWidth = new SliderSetting("Panel Width")
            .value(DEFAULT_PANEL_WIDTH)
            .range(60f, 110f)
            .step(2f)
            .setVisible(this::isPanelStyle);

    public final SliderSetting panelHeight = new SliderSetting("Panel Height")
            .value(DEFAULT_PANEL_HEIGHT)
            .range(130f, 255f)
            .step(5f)
            .setVisible(this::isPanelStyle);

    public ClickGUIModule() {
        addSettings(guiStyle, panelScale, panelWidth, panelHeight);
    }

    public boolean isCsStyle() {
        return guiStyle.is(STYLE_CS);
    }

    public boolean isPanelStyle() {
        return !isCsStyle();
    }

    public float getPanelScaleValue() {
        return panelScale.getValue();
    }

    public float getPanelWidthValue() {
        return panelWidth.getValue();
    }

    public float getPanelHeightValue() {
        return panelHeight.getValue();
    }

    public void resetPanelSize() {
        panelScale.setValue(DEFAULT_PANEL_SCALE);
        panelWidth.setValue(DEFAULT_PANEL_WIDTH);
        panelHeight.setValue(DEFAULT_PANEL_HEIGHT);
    }

    public void setStyle(String style) {
        if (STYLE_PANEL.equals(style) || STYLE_CS.equals(style)) {
            guiStyle.setValue(style);
        }
    }

    @Override
    public void onEnable() {
        if (mc.currentScreen != null) return;

        mc.setScreen(ScreenClickGUI.getInstance());
    }

    @Override
    public void onEvent() {
        toggle();
    }
}
