package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.Color;

public class ArmorWidget extends Widget {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public ArmorWidget() {
        super(410f, 360f);
        setDefaultAnchor(.60f, .94f);
        setEnabled(true);
    }

    @Override public String getName() { return "Armor"; }

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        if (mc.player == null) return;
        int count = 0;
        for (EquipmentSlot slot : SLOTS) if (!mc.player.getEquippedStack(slot).isEmpty()) count++;
        if (count == 0) {
            getDraggable().setWidth(0f);
            getDraggable().setHeight(0f);
            return;
        }
        MatrixStack matrices = event.matrixStack();
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float cell = scaled(17f);
        float height = scaled(18f);
        float gap = scaled(2f);
        float width = count * cell + (count - 1) * gap;
        int index = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack item = mc.player.getEquippedStack(slot);
            if (item.isEmpty()) continue;
            float cellX = x + index++ * (cell + gap);
            RenderUtil.RECT.draw(matrices, cellX, y, cell, height, scaled(1.5f), new Color(12, 16, 25, 165));
            float durability = item.isDamageable() ? Math.max(0f, (item.getMaxDamage() - item.getDamage()) / (float) Math.max(1, item.getMaxDamage())) : 1f;
            Color color = durability < .25f ? new Color(245, 105, 105) : new Color(137, 226, 130);
            getMediumFont().drawCenteredText(matrices, Math.round(durability * 100f) + "%", cellX + cell / 2f,
                    y + scaled(.5f), scaled(4f), color);
            RenderUtil.RECT.draw(matrices, cellX + scaled(1f), y + height - scaled(1.3f),
                    (cell - scaled(2f)) * durability, scaled(.8f), 0f, color);
        }
        EvaRenderer.getInstance().flush();
        index = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack item = mc.player.getEquippedStack(slot);
            if (item.isEmpty()) continue;
            var contextMatrices = event.context().getMatrices();
            contextMatrices.pushMatrix();
            contextMatrices.translate(x + index++ * (cell + gap) + scaled(2f), y + scaled(4f));
            contextMatrices.scale(scaled(13f) / 16f, scaled(13f) / 16f);
            event.context().drawItem(item, 0, 0);
            contextMatrices.popMatrix();
        }
        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    @Override public void render(MatrixStack matrices) {}
}