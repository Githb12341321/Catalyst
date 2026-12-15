package sweetie.evaware.client.features.modules.movement.nitrofirework.modes;

import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.backend.Pair;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.features.modules.movement.nitrofirework.NitroFireworkMode;

import java.util.function.Supplier;

/**
 * BravoHvH nitro profile.
 *
 * The firework tick integrates velocity toward {@code rotation * multiplier}:
 *
 *   v' = v + r * 0.1 + (r * m - v) * 0.5
 *
 * which settles at {@code v = (m + 0.2) * r} blocks per tick. Working backwards
 * from a target speed is therefore exact instead of guessed: 40 b/s is 2.0 b/t,
 * so the multiplier is 1.8 and the vertical component has to match or a steep
 * pitch bleeds speed into altitude.
 */
public class NitroFireworkBravo extends NitroFireworkMode {
    private final SliderSetting bps = new SliderSetting("Target BPS").value(40f).range(20f, 60f).step(1f);
    private final BooleanSetting vertical = new BooleanSetting("Vertical match").value(true);
    private final BooleanSetting compensate = new BooleanSetting("Drag compensate").value(true);
    private final BooleanSetting slowOnApproach = new BooleanSetting("Slow on approach").value(true);
    private final SliderSetting approachDistance = new SliderSetting("Approach dist").value(4f).range(2f, 10f).step(0.5f)
            .setVisible(slowOnApproach::getValue);

    public NitroFireworkBravo(Supplier<Boolean> condition) {
        addSettings(bps, vertical, compensate, slowOnApproach, approachDistance);
        getSettings().forEach(setting -> setting.setVisible(condition));
    }

    @Override
    public String getName() {
        return "BravoHvH";
    }

    @Override
    public Pair<Float, Float> velocityValues() {
        float perTick = Math.max(1.0f, bps.getValue() / 20f);
        float multiplier = perTick;

        if (compensate.getValue()) {
            // Steady state of the rocket integrator is (m + 0.2) b/t; invert it and
            // add a hair for the glide drag applied after the boost.
            multiplier = Math.max(0.2f, perTick - 0.2f) * 1.006f;
        }

        if (slowOnApproach.getValue()) {
            AuraModule aura = AuraModule.getInstance();
            if (aura.target != null) {
                double distance = mc.player.getEyePos().distanceTo(aura.target.getEntityPos());
                if (distance < approachDistance.getValue()) {
                    float scale = (float) Math.max(0.35, distance / approachDistance.getValue());
                    multiplier *= scale;
                }
            }
        }

        float verticalMultiplier = vertical.getValue() ? multiplier : 1.5f;
        return new Pair<>(multiplier, verticalMultiplier);
    }
}
