package sweetie.evaware.client.ui;

import lombok.Getter;
import lombok.Setter;
import sweetie.evaware.api.system.interfaces.UIApi;
import sweetie.evaware.client.features.modules.render.ClickGUIModule;
import sweetie.evaware.client.services.RenderService;

@Getter
@Setter
public abstract class UIComponent implements UIApi {
    private float x, y, width, height, alpha;

    public float gap() {
        return scaled(2f);
    }

    public float offset() {
        return gap() * 1.5f;
    }

    public float scaled(float value) {
        return value * getScale();
    }

    protected boolean usesPanelScale() {
        return false;
    }

    public float getScale() {
        float base = RenderService.getInstance().getScale();
        if (usesPanelScale() && ClickGUIModule.getInstance().isPanelStyle()) {
            return base * ClickGUIModule.getInstance().getPanelScaleValue();
        }
        return base;
    }
}
