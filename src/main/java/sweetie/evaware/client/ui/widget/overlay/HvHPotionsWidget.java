package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.other.TextUtil;
import sweetie.evaware.api.utils.render.RenderUtil;

import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Potion list in the HvH language: coloured dot, effect with roman level, timer
 * on the right. Negative effects flash red, buffs flash with the theme accent.
 */
public class HvHPotionsWidget extends HvHListWidget {
    private static final float DOT = 4f;

    private static final Identifier[] BAD_EFFECTS = {
            Identifier.of("minecraft", "wither"),
            Identifier.of("minecraft", "poison"),
            Identifier.of("minecraft", "slowness"),
            Identifier.of("minecraft", "weakness"),
            Identifier.of("minecraft", "mining_fatigue"),
            Identifier.of("minecraft", "nausea"),
            Identifier.of("minecraft", "blindness"),
            Identifier.of("minecraft", "hunger"),
            Identifier.of("minecraft", "levitation"),
            Identifier.of("minecraft", "unluck")
    };

    private final List<StatusEffectInstance> effects = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();

    public HvHPotionsWidget() {
        super(8f, 225f);
    }

    @Override
    public String getName() {
        return "HvH Potions";
    }

    private void refresh() {
        effects.clear();
        labels.clear();
        if (mc.player == null) return;

        for (StatusEffectInstance effect : mc.player.getActiveStatusEffects().values()) {
            effects.add(effect);
        }

        // Strongest first, then longest: the order a player scans under pressure.
        effects.sort(Comparator
                .comparingInt(StatusEffectInstance::getAmplifier).reversed()
                .thenComparingInt(StatusEffectInstance::getDuration).reversed());

        for (StatusEffectInstance effect : effects) {
            String base = Language.getInstance().get(effect.getTranslationKey());
            int amplifier = effect.getAmplifier();
            labels.add(amplifier > 0 ? base + " " + roman(amplifier + 1) : base);
        }
    }

    @Override
    protected int rowCount() {
        refresh();
        return effects.size();
    }

    @Override
    protected float rowWidth(int index) {
        float nameSize = scaled(6.2f);
        float timerSize = scaled(5.2f);
        return scaled(DOT) + scaled(4f)
                + getMediumFont().getWidth(labels.get(index), nameSize)
                + scaled(8f)
                + getMediumFont().getWidth(TextUtil.getDurationText(effects.get(index).getDuration()), timerSize)
                + scaled(3f);
    }

    @Override
    protected void drawRow(MatrixStack matrixStack, DrawContext context, int index,
                           float x, float y, float width, float height, int alpha) {
        StatusEffectInstance effect = effects.get(index);
        Identifier id = effect.getEffectType().getKey().get().getValue();
        boolean bad = isBadEffect(id);

        Color textColor = bad
                ? ColorUtil.flashingColor(UIColors.negativeColor(), UIColors.textColor(), alpha)
                : UIColors.textColor(alpha);

        float dot = scaled(DOT);
        float dotX = x + scaled(0.5f);
        float dotY = y + (height - dot) * 0.5f;
        RenderUtil.RECT.draw(matrixStack, dotX, dotY, dot, dot, dot * 0.5f,
                bad ? ColorUtil.setAlpha(UIColors.negativeColor(), alpha)
                        : ColorUtil.setAlpha(UIColors.primary(), alpha));

        float nameSize = scaled(6.2f);
        getMediumFont().drawText(matrixStack, labels.get(index), dotX + dot + scaled(3.5f),
                y + (height - nameSize) * 0.5f, nameSize, textColor);

        float timerSize = scaled(5.2f);
        String timer = TextUtil.getDurationText(effect.getDuration());
        float timerW = getMediumFont().getWidth(timer, timerSize);
        getMediumFont().drawText(matrixStack, timer, x + width - timerW - scaled(1f),
                y + (height - timerSize) * 0.5f, timerSize, UIColors.inactiveTextColor(alpha));
    }

    private boolean isBadEffect(Identifier id) {
        for (Identifier bad : BAD_EFFECTS) {
            if (bad.equals(id)) return true;
        }
        return false;
    }

    private String roman(int value) {
        return switch (value) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(value);
        };
    }
}
