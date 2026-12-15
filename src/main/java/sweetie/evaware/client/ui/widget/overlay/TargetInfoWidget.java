package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.Color;
import java.util.Locale;

public class TargetInfoWidget extends Widget {
    private final AnimationUtil showAnimation = new AnimationUtil();
    private float healthAnimation;
    private float trailAnimation;
    private LivingEntity target;
    private static final EquipmentSlot[] EQUIPMENT = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public TargetInfoWidget() {
        this(260f, 195f);
        setDefaultAnchor(.38f, .50f);
    }
    protected TargetInfoWidget(float x, float y) {
        super(x, y);
        setEnabled(true);
    }

    @Override public String getName() { return "Target info"; }

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        showAnimation.update();
        LivingEntity current = resolveTarget();
        if (current != null) {
            if (target != current) {
                healthAnimation = current.getHealth() / Math.max(1f, current.getMaxHealth());
                trailAnimation = healthAnimation;
            }
            target = current;
        }
        showAnimation.run(current != null ? 1.0 : 0.0, getDuration(), getEasing());
        float animation = (float) showAnimation.getValue();
        if (animation <= .02f || target == null || mc.player == null) return;
        int alpha = MathHelper.clamp((int) (animation * 255f), 0, 255);
        float maxHealth = Math.max(1f, target.getMaxHealth());
        float health = MathHelper.clamp(target.getHealth(), 0f, maxHealth);
        float ratio = health / maxHealth;
        healthAnimation = MathHelper.clamp(MathUtil.interpolate(healthAnimation, ratio, .25f), 0f, 1f);
        trailAnimation = MathHelper.clamp(MathUtil.interpolate(trailAnimation, Math.max(ratio, trailAnimation - .008f), .12f), 0f, 1f);

        MatrixStack matrices = event.matrixStack();
        float x = getDraggable().getX();
        float top = getDraggable().getY();
        float equipmentH = scaled(8f);
        float y = top + equipmentH;
        float width = scaled(78f);
        float height = scaled(26f);
        float portrait = scaled(18f);
        float pad = scaled(4f);
        drawHudCard(matrices, x, y, width, height, scaled(5f), alpha, false);
        float headY = y + (height - portrait) / 2f;
        if (target instanceof PlayerEntity player) {
            RenderUtil.TEXTURE_RECT.drawHead(matrices, player, x + pad, headY, portrait, portrait,
                    0f, scaled(2.5f), ColorUtil.setAlpha(Color.WHITE, alpha));
        } else {
            RenderUtil.RECT.draw(matrices, x + pad, headY, portrait, portrait, scaled(3f), hudAccent(alpha / 4));
            getSemiBoldFont().drawCenteredText(matrices, "?", x + pad + portrait / 2f, headY + scaled(4f), scaled(10f), hudText(alpha));
        }
        float textX = x + pad + portrait + scaled(4f);
        float textWidth = width - (textX - x) - pad;
        float font = scaled(5.3f);
        ScissorUtil.start(matrices, textX, y, textWidth, scaled(14f));
        getSemiBoldFont().drawText(matrices, target.getName().getString(), textX, y + scaled(6f), font, hudText(alpha));
        ScissorUtil.stop(matrices);
        String healthText = String.format(Locale.ROOT, "%.0f", health + target.getAbsorptionAmount());
        float numberSize = scaled(5f);
        float numberWidth = getMediumFont().getWidth(healthText, numberSize);
        float barY = y + scaled(16f);
        float barH = scaled(3.5f);
        float barW = Math.max(scaled(10f), textWidth - numberWidth - scaled(3f));
        RenderUtil.RECT.draw(matrices, textX, barY, barW, barH, scaled(1.2f), new Color(34, 41, 66, alpha));
        if (trailAnimation > .001f) RenderUtil.RECT.draw(matrices, textX, barY, barW * trailAnimation, barH,
                scaled(1.2f), new Color(123, 146, 230, alpha / 3));
        if (healthAnimation > .001f) RenderUtil.GRADIENT_RECT.draw(matrices, textX, barY, barW * healthAnimation, barH,
                scaled(1.2f), new Color(73, 108, 222, alpha), hudAccent(alpha), new Color(73, 108, 222, alpha), hudAccent(alpha));
        getMediumFont().drawText(matrices, healthText, textX + barW + scaled(3f), barY - scaled(.6f), numberSize, hudAccent(alpha));
        getDraggable().setWidth(width);
        getDraggable().setHeight(height + equipmentH);
        if (animation > .7f) drawEquipment(event, target, x + pad, top, scaled(6.5f));
    }

    protected void drawEquipment(Render2DEvent.Render2DEventData event, LivingEntity entity, float x, float y, float size) {
        EvaRenderer.getInstance().flush();
        int index = 0;
        for (EquipmentSlot slot : EQUIPMENT) {
            ItemStack item = entity.getEquippedStack(slot);
            if (item.isEmpty()) continue;
            var matrices = event.context().getMatrices();
            matrices.pushMatrix();
            matrices.translate(x + index * (size + scaled(1f)), y);
            matrices.scale(size / 16f, size / 16f);
            event.context().drawItem(item, 0, 0);
            matrices.popMatrix();
            index++;
        }
    }

    protected LivingEntity resolveTarget() {
        AuraModule aura = AuraModule.getInstance();
        if (aura.isEnabled() && aura.target != null) return aura.target;
        return mc.currentScreen instanceof ChatScreen ? mc.player : null;
    }

    @Override public void render(MatrixStack matrices) {}
}
