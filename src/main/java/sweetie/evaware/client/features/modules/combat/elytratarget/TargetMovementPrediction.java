package sweetie.evaware.client.features.modules.combat.elytratarget;

import lombok.Getter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.Setting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.backend.Choice;
import sweetie.evaware.api.system.backend.Configurable;

import java.util.function.Supplier;

public class TargetMovementPrediction extends Configurable {
    private PredictMode predictMode = PredictMode.PHYSICS;

    public final BooleanSetting prediction = new BooleanSetting("Prediction").value(true);
    private final Supplier<Boolean> isPredict = prediction::getValue;

    @Getter private final ModeSetting mode = new ModeSetting("Predict mode").value(PredictMode.PHYSICS).values(
            PredictMode.values()
    ).onAction(() -> {
        predictMode = Choice.getChoiceByName(getMode().getValue(), PredictMode.values());
    });

    private final BooleanSetting glidingOnly = new BooleanSetting("Gliding only").value(false);

    public final SliderSetting multiplier = new SliderSetting("Predict ticks").value(2.0f).range(0.5f, 6.0f).step(0.1f);

    public TargetMovementPrediction() {
        addSettings(prediction, mode, glidingOnly, multiplier);

        for (Setting<?> setting : getSettings()) {
            if (setting == prediction) continue;
            setting.setVisible(isPredict);
        }
    }

    /**
     * Resolves real per-tick velocity for remote players whose getVelocity() may not be synced by the server.
     */
    public static Vec3d resolveVelocity(LivingEntity target) {
        if (target == null) return Vec3d.ZERO;
        Vec3d delta = new Vec3d(
                target.getX() - target.lastX,
                target.getY() - target.lastY,
                target.getZ() - target.lastZ
        );
        Vec3d rawVel = target.getVelocity();
        return delta.lengthSquared() > rawVel.lengthSquared() ? delta : rawVel;
    }

    public Vec3d predictPosition(LivingEntity target, Vec3d targetPosition) {
        return predictPosition(target, targetPosition, multiplier.getValue());
    }

    public Vec3d predictPosition(LivingEntity target, Vec3d targetPosition, double ticks) {
        if (!prediction.getValue() || target == null) {
            return targetPosition;
        }
        if (glidingOnly.getValue() && !target.isGliding()) {
            return targetPosition;
        }

        Vec3d velocity = resolveVelocity(target);
        if (velocity.lengthSquared() < 0.004 && !target.isGliding()) {
            return targetPosition;
        }

        return predictMode.predict(velocity, targetPosition, ticks, target.isGliding());
    }

    private enum PredictMode implements ModeSetting.NamedChoice {
        SIMPLE("Simple", (velocity, targetPosition, ticks, gliding) ->
                targetPosition.add(velocity.multiply(ticks))
        ),

        PHYSICS("Physics", (velocity, targetPosition, ticks, gliding) -> {
            Vec3d pos = targetPosition;
            Vec3d vel = velocity;
            int fullTicks = (int) Math.floor(ticks);
            double frac = ticks - fullTicks;
            double drag = gliding ? 0.99 : 0.96;
            double grav = gliding ? 0.025 : 0.05;

            for (int i = 0; i < fullTicks; i++) {
                pos = pos.add(vel);
                vel = new Vec3d(vel.x * drag, (vel.y - grav) * drag, vel.z * drag);
            }
            if (frac > 1e-4) {
                pos = pos.add(vel.multiply(frac));
            }
            return pos;
        });

        private final String name;
        private final PredictFunction predict;

        @Override
        public String getName() {
            return name;
        }

        PredictMode(String name, PredictFunction predict) {
            this.name = name;
            this.predict = predict;
        }

        public Vec3d predict(Vec3d velocity, Vec3d targetPosition, double ticks, boolean gliding) {
            return predict.apply(velocity, targetPosition, ticks, gliding);
        }

        @FunctionalInterface
        interface PredictFunction {
            Vec3d apply(Vec3d velocity, Vec3d targetPosition, double ticks, boolean gliding);
        }
    }
}
