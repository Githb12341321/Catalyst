package sweetie.evaware.client.ui.widget;

import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.api.utils.render.fonts.Icons;

public abstract class InformationWidget extends Widget {
    public InformationWidget(float x, float y) {
        super(x, y);
        setEnabled(true);
    }

    @Override
    public void render(MatrixStack matrixStack) {
        float x = getDraggable().getX();
        float y = getDraggable().getY();

        String valueText = " " + getValue();

        float fontSize = scaled(7.3f);
        Icons icon = getIcon();
        float iconSize = fontSize + scaled(1.2f);
        float iconGap = icon != null ? iconSize + scaled(2.5f) : 0f;

        float nameWidth = getSemiBoldFont().getWidth(getName(), fontSize);
        float valueWidth = getMediumFont().getWidth(valueText, fontSize);

        float padX = scaled(4.5f);
        float padY = scaled(3.2f);
        float backgroundWidth = padX * 2f + iconGap + nameWidth + valueWidth;
        float backgroundHeight = fontSize + padY * 2f;
        float round = backgroundHeight * 0.36f;

        float contentX = x + padX;
        float textY = y + padY;

        drawGlassCard(matrixStack, x, y, backgroundWidth, backgroundHeight, round, 255, false);

        if (icon != null) {
            Fonts.ICONS.drawGradientText(matrixStack, icon.getLetter(), contentX, y + (backgroundHeight - iconSize) / 2f,
                    iconSize, UIColors.primary(), UIColors.secondary(), iconSize);
        }

        getSemiBoldFont().drawGradientText(matrixStack, getName(), contentX + iconGap, textY, fontSize, UIColors.primary(), UIColors.secondary(), Math.max(scaled(6f), nameWidth / 3f));
        getMediumFont().drawText(matrixStack, valueText, contentX + iconGap + nameWidth, textY, fontSize, UIColors.textColor());

        getDraggable().setWidth(backgroundWidth);
        getDraggable().setHeight(backgroundHeight);
    }

    public abstract String getValue();
    public abstract Icons getIcon();
}