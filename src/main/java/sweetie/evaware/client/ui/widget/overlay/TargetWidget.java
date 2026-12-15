package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.entity.LivingEntity;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.render.ScissorUtil;

/** Compact target summary, separate from the portrait and health bar. */
public class TargetWidget extends TargetInfoWidget {
    public TargetWidget() {
        super(44f, 88f);
        setDefaultAnchor(.065f, .23f);
    }
    @Override public String getName() { return "Target"; }

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        LivingEntity target = resolveTarget();
        if (target == null || mc.player == null) return;
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float width = scaled(96f);
        float font = scaled(5.5f);
        drawHudHeader(event.matrixStack(), "Target", "target", x, y, width, 255);
        float rowY = y + scaled(16f);
        String hp = Math.round(target.getHealth() + target.getAbsorptionAmount()) + "HP";
        getMediumFont().drawText(event.matrixStack(), hp, x + scaled(4f), rowY, font, hudText(255));
        sweetie.evaware.api.utils.render.RenderUtil.RECT.draw(event.matrixStack(), x + scaled(23f), rowY,
                scaled(5f), scaled(5f), scaled(2.5f), new java.awt.Color(190, 218, 75));
        float nameX = x + scaled(30f);
        ScissorUtil.start(event.matrixStack(), nameX, rowY - scaled(1f), scaled(41f), scaled(9f));
        getMediumFont().drawText(event.matrixStack(), target.getName().getString(), nameX, rowY, font, hudText(255));
        ScissorUtil.stop(event.matrixStack());
        getDraggable().setWidth(width);
        getDraggable().setHeight(scaled(24f));
        drawEquipment(event, target, x + scaled(72f), rowY - scaled(.5f), scaled(3f));
    }
}
