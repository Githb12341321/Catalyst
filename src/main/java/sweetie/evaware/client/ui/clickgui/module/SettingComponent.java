package sweetie.evaware.client.ui.clickgui.module;

import lombok.Getter;
import lombok.Setter;
import sweetie.evaware.api.module.setting.Setting;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.client.ui.UIComponent;

@Getter
public abstract class SettingComponent extends UIComponent {
    private final Setting<?> setting;
    private final AnimationUtil visibleAnimation = new AnimationUtil();
    @Setter private boolean ignorePanelScale = false;

    public SettingComponent(Setting<?> setting) {
        this.setting = setting;
        this.visibleAnimation.setValue(setting == null || setting.isVisible() ? 1.0 : 0.0);
    }

    @Override
    protected boolean usesPanelScale() {
        return !ignorePanelScale && setting != null;
    }

    public void updateHeight(float value) {
        setHeight(scaled(value));
    }

    public float computeHeight(float availableWidth) {
        return getHeight();
    }
}
