package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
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
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class TargetInfoWidget extends Widget {
    private static final EquipmentSlot[] TARGET_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND
    };

    private final AnimationUtil showAnimation = new AnimationUtil();
    private float healthAnimation = 0f;
    private float trailAnimation = 0f;
    private float absorptionAnimation = 0f;
    private LivingEntity target;

    public TargetInfoWidget() {
        super(210f, 180f);
        setEnabled(true);
    }

    @Override
    public String getName() {
        return "Target info";
    }

    @Override
    public void render(Render2DEvent.Render2DEventData event) {
        MatrixStack matrixStack = event.matrixStack();
        DrawContext context = event.context();

        showAnimation.update();
        LivingEntity current = resolveTarget();
        if (current != null) target = current;
        showAnimation.run(current != null ? 1.0 : 0.0, getDuration(), getEasing());

        float anim = (float) showAnimation.getValue();
        if (anim <= 0.02f || target == null || mc.player == null) return;

        float maxHp = Math.max(1f, target.getMaxHealth());
        float hp = MathHelper.clamp(target.getHealth(), 0f, maxHp);
        float hpRatio = hp / maxHp;
        float absRatio = MathHelper.clamp(target.getAbsorptionAmount() / 20f, 0f, 1f);

        healthAnimation = MathHelper.clamp(MathUtil.interpolate(healthAnimation, hpRatio, 0.28f), 0f, 1f);
        trailAnimation = MathHelper.clamp(MathUtil.interpolate(trailAnimation, Math.max(hpRatio, trailAnimation - 0.008f), 0.12f), 0f, 1f);
        absorptionAnimation = MathHelper.clamp(MathUtil.interpolate(absorptionAnimation, absRatio, 0.25f), 0f, 1f);

        int alpha = MathHelper.clamp((int) (anim * 255f), 0, 255);
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float pad = scaled(5.5f);
        float headSize = scaled(30f);
        float width = scaled(148f);
        float height = headSize + pad * 2f;
        float round = scaled(3.5f);

        drawGlassCard(matrixStack, x, y, width, height, round, alpha, false);

        float hurtFactor = target.hurtTime > 0 ? Math.min(1f, target.hurtTime / 10f) : 0f;
        Color headTint = ColorUtil.interpolate(
                new Color(255, 255, 255, alpha),
                new Color(255, 110, 120, alpha),
                hurtFactor * 0.7f
        );

        float headX = x + pad;
        float headY = y + pad;
        float headScale = 1f - hurtFactor * 0.07f;

        RenderUtil.OTHER.scaleStart(matrixStack, headX + headSize / 2f, headY + headSize / 2f, headScale);
        if (target instanceof PlayerEntity player) {
            RenderUtil.TEXTURE_RECT.drawHead(matrixStack, player, headX, headY, headSize, headSize, scaled(1.2f), scaled(2f), headTint);
        } else {
            RenderUtil.RECT.draw(matrixStack, headX, headY, headSize, headSize, scaled(2f), ColorUtil.setAlpha(new Color(20, 22, 30), alpha));
            float qSize = headSize * 0.6f;
            getSemiBoldFont().drawCenteredText(matrixStack, "?", headX + headSize / 2f, headY + headSize / 2f - qSize / 2f, qSize, UIColors.textColor(alpha));
        }
        RenderUtil.OTHER.scaleStop(matrixStack);

        float contentX = headX + headSize + scaled(6f);
        float contentW = x + width - pad - contentX;

        // Win / Lose tag
        float myTotal = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        float enemyTotal = target.getHealth() + target.getAbsorptionAmount();
        String statusText = myTotal > enemyTotal + 1f ? "WIN" : (enemyTotal > myTotal + 1f ? "LOSE" : "EVEN");
        Color statusColor = myTotal > enemyTotal + 1f ? UIColors.positiveColor(alpha)
                : (enemyTotal > myTotal + 1f ? UIColors.negativeColor(alpha) : UIColors.middleColor(alpha));

        float badgeFontSize = scaled(5.8f);
        float badgeTextW = getSemiBoldFont().getWidth(statusText, badgeFontSize);
        float badgeW = badgeTextW + scaled(5.5f);
        float badgeH = badgeFontSize + scaled(2.8f);
        float badgeX = x + width - pad - badgeW;
        float badgeY = y + pad;

        RenderUtil.RECT.draw(matrixStack, badgeX, badgeY, badgeW, badgeH, scaled(2f),
                ColorUtil.setAlpha(new Color(22, 24, 34), alpha));
        RenderUtil.RECT.draw(matrixStack, badgeX, badgeY, scaled(1.2f), badgeH, 0f, statusColor);
        getSemiBoldFont().drawCenteredText(matrixStack, statusText, badgeX + badgeW / 2f + scaled(0.4f), badgeY + (badgeH - badgeFontSize) / 2f,
                badgeFontSize, statusColor);

        // Name
        float nameSize = scaled(8.2f);
        String name = target.getName().getString();
        getSemiBoldFont().drawWrap(matrixStack, name, contentX, badgeY + scaled(0.5f),
                Math.max(scaled(20f), badgeX - contentX - scaled(4f)), nameSize, UIColors.textColor(alpha),
                scaled(8f), Duration.ofMillis(2400), Duration.ofMillis(1400));

        // Health bar at bottom of content
        float barH = scaled(3.6f);
        float barR = scaled(1.2f);
        float barY = y + height - pad - barH;
        String hpText = String.format("%.1f", enemyTotal);
        float hpTextSize = scaled(6.6f);
        float hpTextW = getSemiBoldFont().getWidth(hpText, hpTextSize);
        float barW = Math.max(scaled(25f), contentW - hpTextW - scaled(4.5f));

        getSemiBoldFont().drawText(matrixStack, hpText, x + width - pad - hpTextW, barY - (hpTextSize - barH) / 2f,
                hpTextSize, UIColors.textColor(alpha));

        RenderUtil.RECT.draw(matrixStack, contentX, barY, barW, barH, barR, ColorUtil.setAlpha(new Color(24, 26, 36), alpha));

        // Easing damage trail bar
        if (trailAnimation > healthAnimation) {
            RenderUtil.RECT.draw(matrixStack, contentX, barY, barW * trailAnimation, barH, barR,
                    ColorUtil.setAlpha(new Color(225, 228, 240), (int) (alpha * 0.45f)));
        }

        // Crisp solid HP fill
        Color hpFill = ColorUtil.interpolate(UIColors.primary(alpha), UIColors.secondary(alpha), 0.25f);
        RenderUtil.RECT.draw(matrixStack, contentX, barY, Math.max(barH * 0.5f, barW * healthAnimation), barH, barR, hpFill);

        // Absorption overlay
        if (absorptionAnimation > 0.02f) {
            float absH = scaled(1.4f);
            RenderUtil.RECT.draw(matrixStack, contentX, barY - absH - scaled(1f), barW * absorptionAnimation, absH, 0f,
                    ColorUtil.setAlpha(new Color(235, 195, 70), alpha));
        }

        // Equipped armor icons row (middle strip)
        List<ItemStack> gear = new ArrayList<>();
        ItemStack main = target.getMainHandStack();
        if (!main.isEmpty()) gear.add(main);
        for (EquipmentSlot slot : TARGET_SLOTS) {
            ItemStack st = target.getEquippedStack(slot);
            if (!st.isEmpty()) gear.add(st);
        }

        if (!gear.isEmpty() && context != null) {
            EvaRenderer.getInstance().flush();
            float itemDraw = scaled(9.5f);
            float scaleFactor = itemDraw / 16f;
            float itemX = contentX;
            float itemY = y + pad + nameSize + scaled(2.5f);
            for (ItemStack st : gear) {
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(itemX, itemY);
                context.getMatrices().scale(scaleFactor, scaleFactor);
                context.drawItem(st, 0, 0);
                context.getMatrices().popMatrix();
                itemX += itemDraw + scaled(2f);
            }
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    @Override
    public void render(MatrixStack matrixStack) {
    }

    private LivingEntity resolveTarget() {
        AuraModule aura = AuraModule.getInstance();
        if (aura.isEnabled() && aura.target != null) {
            return aura.target;
        }
        if (mc.currentScreen instanceof ChatScreen) {
            return mc.player;
        }
        return null;
    }
}
