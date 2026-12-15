package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;

/**
 * Compact HvH-style list: separate rounded rows, no card header, no count chip.
 * Every row is the same height, so both hotkeys and potions share one rhythm.
 */
public abstract class HvHListWidget extends Widget {
    private static final float ROW_HEIGHT = 12f;
    private static final float ROW_GAP = 2f;
    private static final float PAD = 3f;

    protected HvHListWidget(float x, float y) {
        super(x, y);
        setEnabled(false);
    }

    /** Rows currently visible. */
    protected abstract int rowCount();

    /** Width each row needs at the current HUD scale. */
    protected abstract float rowWidth(int index);

    /** Draws row content in the rect; the background is already painted. */
    protected abstract void drawRow(MatrixStack matrixStack, DrawContext context, int index,
                                    float x, float y, float width, float height, int alpha);

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        MatrixStack matrixStack = event.matrixStack();
        DrawContext context = event.context();

        int rows = rowCount();
        if (rows <= 0) {
            getDraggable().setWidth(scaled(1f));
            getDraggable().setHeight(scaled(1f));
            return;
        }

        float rowH = scaled(ROW_HEIGHT);
        float gap = scaled(ROW_GAP);
        float pad = scaled(PAD);
        float round = scaled(3.4f);

        float contentW = 0f;
        for (int i = 0; i < rows; i++) {
            contentW = Math.max(contentW, rowWidth(i));
        }
        float width = contentW + pad * 2f;
        float height = rows * rowH + (rows - 1) * gap;

        float x = getDraggable().getX();
        float y = getDraggable().getY();
        int alpha = 255;

        Color rowFill = new Color(12, 14, 20, (int) (alpha * 0.78f));
        Color rowEdge = ColorUtil.setAlpha(UIColors.blur(), (int) (alpha * 0.55f));

        for (int i = 0; i < rows; i++) {
            float rowY = y + i * (rowH + gap);
            RenderUtil.RECT.draw(matrixStack, x, rowY, width, rowH, round, rowEdge);
            RenderUtil.RECT.draw(matrixStack, x + scaled(0.6f), rowY + scaled(0.6f),
                    width - scaled(1.2f), rowH - scaled(1.2f), Math.max(0f, round - scaled(0.4f)), rowFill);

            drawRow(matrixStack, context, i, x + pad, rowY, width - pad * 2f, rowH, alpha);
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    @Override
    public void render(MatrixStack matrixStack) {
    }
}
