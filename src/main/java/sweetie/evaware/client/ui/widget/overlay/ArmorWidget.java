package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class ArmorWidget extends Widget {
    private static final EquipmentSlot[] ARMOR_SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    public ArmorWidget() {
        super(350f, 340f);
        setEnabled(true);
    }

    @Override
    public String getName() {
        return "Armor";
    }

    private final List<ItemStack> ITEMS = new ArrayList<>();

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        MatrixStack matrixStack = event.matrixStack();
        DrawContext context = event.context();

        updateItems();
        if (ITEMS.isEmpty()) return;

        float x = getDraggable().getX();
        float y = getDraggable().getY();

        float pad = scaled(5f);
        float headerH = scaled(13.5f);
        float cell = scaled(16f);
        float gap = scaled(3f);
        float round = scaled(5.5f);

        int count = ITEMS.size();
        float longSide = pad * 2f + count * cell + (count - 1) * gap;
        float shortSide = pad * 2f + cell;

        int screenWidth = mc.getWindow().getScaledWidth();
        float threshold = longSide + gap;
        boolean isVertical = x < threshold || x > screenWidth - threshold;

        float currentWidth;
        float currentHeight;
        if (isVertical) {
            currentWidth = shortSide;
            currentHeight = shortSide + headerH + (count - 1) * (cell + gap);
        } else {
            currentWidth = longSide;
            currentHeight = shortSide + headerH;
        }

        updateDraggable(currentHeight, currentWidth);
        drawHudCard(matrixStack, x, y, currentWidth, currentHeight, round, 255);

        // Header: gradient tick, label and item count.
        float tickW = scaled(2.2f);
        float tickH = scaled(7.4f);
        float tickX = x + pad;
        float tickY = y + pad + (headerH - tickH) * 0.5f - scaled(1f);
        RenderUtil.GRADIENT_RECT.draw(matrixStack, tickX, tickY, tickW, tickH, tickW * 0.5f,
                UIColors.primary(255), UIColors.secondary(255), UIColors.primary(255), UIColors.secondary(255));

        float labelSize = scaled(6.4f);
        getSemiBoldFont().drawText(matrixStack, "GEAR", tickX + tickW + scaled(4.5f),
                y + pad + (headerH - labelSize) * 0.5f - scaled(1f), labelSize, UIColors.textColor(255));

        String countText = String.valueOf(count);
        float countFont = scaled(5.6f);
        float countW = Math.max(scaled(12f), getSemiBoldFont().getWidth(countText, countFont) + scaled(7f));
        float countH = scaled(9.5f);
        float countX = x + currentWidth - pad - countW;
        float countY = y + pad + (headerH - countH) * 0.5f - scaled(1f);
        drawHudChip(matrixStack, countX, countY, countW, countH, countH * 0.5f, countText, countFont,
                UIColors.primary(255),
                ColorUtil.setAlpha(UIColors.primary(), 36),
                ColorUtil.setAlpha(UIColors.primary(), 88));

        float startX = x + pad;
        float startY = y + pad + headerH;
        float iconInset = scaled(1.4f);

        // Slot plates go into the Eva queue and must be flushed before item drawing,
        // because DrawContext renders items after the card but before the queue flush.
        for (int i = 0; i < count; i++) {
            if (ITEMS.get(i).isEmpty()) continue;
            float cellX = isVertical ? startX : startX + i * (cell + gap);
            float cellY = isVertical ? startY + i * (cell + gap) : startY;
            RenderUtil.RECT.draw(matrixStack, cellX, cellY, cell, cell, scaled(3.2f),
                    new Color(16, 18, 26, 235));
            RenderUtil.RECT.draw(matrixStack, cellX, cellY, cell, cell, scaled(3.2f),
                    ColorUtil.setAlpha(UIColors.primary(), 22));
        }

        EvaRenderer.getInstance().flush();

        for (int i = 0; i < count; i++) {
            ItemStack item = ITEMS.get(i);
            if (item.isEmpty()) continue;

            float cellX = isVertical ? startX : startX + i * (cell + gap);
            float cellY = isVertical ? startY + i * (cell + gap) : startY;

            float iconX = cellX + iconInset;
            float iconY = cellY + iconInset;
            float iconScale = (cell - iconInset * 2f) / 16f;

            context.getMatrices().pushMatrix();
            context.getMatrices().translate(iconX, iconY);
            context.getMatrices().scale(iconScale, iconScale);

            context.drawItem(item, 0, 0);
            context.drawStackOverlay(mc.textRenderer, item, 0, 0);

            context.getMatrices().popMatrix();

            float barH = Math.max(1.2f, scaled(1.6f));
            float barX = cellX + scaled(2.4f);
            float barW = cell - scaled(4.8f);
            float barY = cellY + cell - barH - scaled(1.6f);
            drawBar(matrixStack, item, barX, barY, barW, barH);
        }
    }

    private void drawBar(MatrixStack matrixStack, ItemStack item, float x, float y, float width, float height) {
        RenderUtil.RECT.draw(matrixStack, x, y, width, height, height * 0.5f,
                ColorUtil.setAlpha(new Color(8, 9, 13), 210));
        if (!item.isDamageable()) return;

        float maxDamage = Math.max(1f, item.getMaxDamage());
        float currentDamage = item.getDamage();
        float progress = Math.max(0f, Math.min(1f, (maxDamage - currentDamage) / maxDamage));

        Color color = ColorUtil.lerp(UIColors.negativeColor(), UIColors.positiveColor(), progress);
        float fill = Math.max(height, (width - scaled(1.2f)) * progress);
        RenderUtil.RECT.draw(matrixStack, x + scaled(0.6f), y, fill, height, height * 0.5f, color);
    }

    private void updateDraggable(float height, float width) {
        getDraggable().setHeight(height);
        getDraggable().setWidth(width);
    }

    private void updateItems() {
        ITEMS.clear();
        if (mc.player == null) return;
        PlayerEntity player = mc.player;

        ITEMS.add(player.getMainHandStack());
        ITEMS.add(player.getOffHandStack());

        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ITEMS.add(player.getEquippedStack(slot));
        }
    }

    @Override
    public void render(MatrixStack matrixStack) {}
}
