package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleManager;
import sweetie.evaware.api.system.backend.KeyStorage;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Hotkey list in the HvH language: key badge on the left, feature name next to
 * it, one rounded row per active bind, right-side friendly.
 */
public class HvHHotkeysWidget extends HvHListWidget {
    private static final float KEY_SIZE = 9f;

    private final List<Module> rows = new ArrayList<>();

    public HvHHotkeysWidget() {
        super(8f, 300f);
    }

    @Override
    public String getName() {
        return "HvH Hotkeys";
    }

    private void refresh() {
        rows.clear();
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module.isEnabled() && module.hasBind()) {
                rows.add(module);
            }
        }
    }

    @Override
    protected int rowCount() {
        refresh();
        return rows.size();
    }

    @Override
    protected float rowWidth(int index) {
        Module module = rows.get(index);
        float key = scaled(KEY_SIZE);
        float nameSize = scaled(6.2f);
        float keyLabelW = getSemiBoldFont().getWidth(KeyStorage.getBind(module.getBind()), scaled(4.8f));
        return key + scaled(4f) + Math.max(keyLabelW, nameSize)
                + getMediumFont().getWidth(module.getName(), nameSize) + scaled(6f);
    }

    @Override
    protected void drawRow(MatrixStack matrixStack, DrawContext context, int index,
                           float x, float y, float width, float height, int alpha) {
        Module module = rows.get(index);

        float key = scaled(KEY_SIZE);
        float keyX = x;
        float keyY = y + (height - key) * 0.5f;

        RenderUtil.RECT.draw(matrixStack, keyX, keyY, key, key, scaled(2.4f),
                ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.16f)));
        RenderUtil.RECT.draw(matrixStack, keyX, keyY, key, key, scaled(2.4f),
                ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.55f)));

        String keyLabel = KeyStorage.getBind(module.getBind());
        float keyFont = scaled(4.8f);
        getSemiBoldFont().drawCenteredText(matrixStack, keyLabel, keyX + key * 0.5f,
                keyY + (key - keyFont) * 0.5f + scaled(0.4f), keyFont, UIColors.textColor(alpha));

        float nameSize = scaled(6.2f);
        getMediumFont().drawText(matrixStack, module.getName(), keyX + key + scaled(4f),
                y + (height - nameSize) * 0.5f, nameSize, UIColors.textColor(alpha));
    }
}
