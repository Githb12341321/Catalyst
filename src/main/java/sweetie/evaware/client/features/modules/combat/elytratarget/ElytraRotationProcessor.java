package sweetie.evaware.client.features.modules.combat.elytratarget;

import lombok.Getter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.backend.Choice;
import sweetie.evaware.api.system.backend.Configurable;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.api.utils.rotation.manager.RotationStrategy;
import sweetie.evaware.api.utils.rotation.rotations.InstantRotation;
import sweetie.evaware.api.utils.task.TaskPriority;
import sweetie.evaware.client.features.modules.combat.AuraModule;

public class ElytraRotationProcessor extends Configurable implements QuickImports {
    private final ElytraTargetModule elytraTargetModule;
    private TargetPosition targetPositionMode = TargetPosition.CENTER;

    private final TargetMovementPrediction predict = new TargetMovementPrediction();

    public final BooleanSetting customRotations = new BooleanSetting("Custom rotations").value(true);
    private final BooleanSetting sharpRotations = new BooleanSetting("Sharp").value(false).setVisible(customRotations::getValue);
    public final BooleanSetting overtake = new BooleanSetting("Overtake").value(true);

    private final BooleanSetting intercept = new BooleanSetting("Intercept").value(true)
            .setVisible(customRotations::getValue);
    private final SliderSetting chaseRange = new SliderSetting("Chase dist").value(16f).range(6f, 40f).step(1f)
            .setVisible(() -> customRotations.getValue() && intercept.getValue());
    private final SliderSetting leadTicks = new SliderSetting("Lead ticks").value(20f).range(4f, 60f).step(1f)
            .setVisible(() -> customRotations.getValue() && intercept.getValue());
    private final SliderSetting divePitch = new SliderSetting("Dive pitch").value(14f).range(3f, 35f).step(1f)
            .setVisible(() -> customRotations.getValue() && intercept.getValue());
    private final SliderSetting cruisePitch = new SliderSetting("Cruise pitch").value(4f).range(1f, 10f).step(0.5f)
            .setVisible(() -> customRotations.getValue() && intercept.getValue());

    private final SliderSetting yawRate = new SliderSetting("Yaw speed").value(420f).range(120f, 900f).step(10f)
            .setVisible(customRotations::getValue);
    private final SliderSetting pitchRate = new SliderSetting("Pitch speed").value(300f).range(90f, 600f).step(10f)
            .setVisible(customRotations::getValue);

    private final BooleanSetting hitboxPredict = new BooleanSetting("Hitbox predict").value(true);
    private final SliderSetting hitboxLead = new SliderSetting("Hitbox lead").value(3f).range(1f, 10f).step(0.5f)
            .setVisible(hitboxPredict::getValue);

    public final SliderSetting overtakeDistance = new SliderSetting("Overtake dist").value(3.2f).range(0.5f, 8.0f).step(0.1f)
            .setVisible(overtake::getValue);
    private final SliderSetting hitSnapRange = new SliderSetting("Hit snap range").value(4.2f).range(2.5f, 7.0f).step(0.1f)
            .setVisible(overtake::getValue);
    private final BooleanSetting freeLook = new BooleanSetting("Free look").value(true)
            .setVisible(customRotations::getValue);

    @Getter private final ModeSetting rotateAt = new ModeSetting("Rotate at")
            .value(targetPositionMode)
            .values(TargetPosition.values())
            .onAction(() -> {
                targetPositionMode = Choice.getChoiceByName(getRotateAt().getValue(), TargetPosition.values());
            });

    private long lastProcessNs;
    private float flightYaw;
    private float flightPitch;
    private boolean flightInitialized;

    public ElytraRotationProcessor(ElytraTargetModule elytraTargetModule) {
        this.elytraTargetModule = elytraTargetModule;
        addSettings(customRotations, sharpRotations, intercept, chaseRange, leadTicks, divePitch, cruisePitch,
                yawRate, pitchRate, hitboxPredict, hitboxLead, overtake, overtakeDistance, hitSnapRange, freeLook, rotateAt);
        addSettings(predict.getSettings());
    }

    public boolean using() {
        return elytraTargetModule.isEnabled() && AuraModule.getInstance().target != null && mc.player != null && mc.player.isGliding();
    }

    public void reset() {
        flightInitialized = false;
        lastProcessNs = 0L;
    }

    public void processRotation() {
        LivingEntity target = AuraModule.getInstance().target;
        if (!using() || !customRotations.getValue() || target == null) {
            flightInitialized = false;
            return;
        }

        long nowNs = System.nanoTime();
        float dt = lastProcessNs == 0L
                ? 1f / 60f
                : MathHelper.clamp((nowNs - lastProcessNs) * 1e-9f, 0.001f, 0.05f);
        lastProcessNs = nowNs;

        Vec3d eye = mc.player.getEyePos();
        Vec3d ourVelocity = mc.player.getVelocity();
        Vec3d targetBase = targetPositionMode.getPosition(target);
        double distance = eye.distanceTo(targetBase);
        boolean snapping = shouldSnapToHitbox(target);

        float desiredYaw;
        float desiredPitch;
        Vec3d aimPoint;

        if (intercept.getValue() && !snapping && distance > chaseRange.getValue()) {
            aimPoint = ElytraChase.intercept(target, eye, Math.max(ourVelocity.length(), 0.35), leadTicks.getValue());
            desiredYaw = RotationUtil.rotationAt(aimPoint).getYaw();

            Vec3d targetVelocity = TargetMovementPrediction.resolveVelocity(target);
            desiredPitch = ElytraChase.flightPitch(eye, aimPoint, ourVelocity.length(),
                    targetVelocity.length(), divePitch.getValue(), cruisePitch.getValue());
        } else {
            aimPoint = getFlightPos(target);
            Rotation toAim = RotationUtil.rotationAt(aimPoint);
            desiredYaw = toAim.getYaw();
            desiredPitch = toAim.getPitch();
        }

        if (!flightInitialized) {
            flightYaw = mc.player.getYaw();
            flightPitch = mc.player.getPitch();
            flightInitialized = true;
        }

        float speedBoost = sharpRotations.getValue() ? 1.8f : 1.0f;

        // Turning costs altitude and speed on an elytra, so the rate is bounded per
        // second rather than per frame: a low-fps spike cannot become a hairpin.
        float maxYawStep = yawRate.getValue() * speedBoost * dt;
        float maxPitchStep = pitchRate.getValue() * speedBoost * dt;

        float yawDelta = MathHelper.wrapDegrees(desiredYaw - flightYaw);
        float pitchDelta = MathHelper.clamp(desiredPitch, -90f, 90f) - flightPitch;

        flightYaw += MathHelper.clamp(yawDelta, -maxYawStep, maxYawStep);
        flightPitch = MathHelper.clamp(flightPitch + MathHelper.clamp(pitchDelta, -maxPitchStep, maxPitchStep), -90f, 90f);

        Rotation processed = new Rotation(flightYaw, flightPitch);

        RotationStrategy strategy = new RotationStrategy(new InstantRotation(), true, false)
                .clientLook(!freeLook.getValue());

        RotationManager.getInstance().addRotation(
                new Rotation.VecRotation(processed, aimPoint),
                target,
                strategy,
                TaskPriority.HIGH,
                elytraTargetModule
        );
    }

    /**
     * Attack point. With hitbox prediction on, the target box is first moved by
     * the predicted displacement over the lead time, then inflated slightly for
     * uncertainty, and the point is taken inside that box toward its centre so a
     * hit lands even when the target keeps drifting between prediction and swing.
     */
    public Vec3d getAttackPos(LivingEntity target) {
        Vec3d basePos = targetPositionMode.getPosition(target);
        double hitLead = Math.min(predict.multiplier.getValue(), 1.6);
        Vec3d predicted = predict.predictPosition(target, basePos, hitLead);

        if (!hitboxPredict.getValue() || mc.player == null) {
            return predicted;
        }

        Vec3d shift = predicted.subtract(basePos);
        Box box = target.getBoundingBox().offset(shift).expand(hitboxLead.getValue() * 0.06);

        Vec3d eye = mc.player.getEyePos();
        Vec3d nearest = new Vec3d(
                MathHelper.clamp(eye.x, box.minX + 0.02, box.maxX - 0.02),
                MathHelper.clamp(eye.y, box.minY + 0.02, box.maxY - 0.02),
                MathHelper.clamp(eye.z, box.minZ + 0.02, box.maxZ - 0.02)
        );

        return nearest.lerp(box.getCenter(), 0.35);
    }

    /**
     * Smart overtake point: leads in front of a moving target while chasing or on
     * cooldown, then snaps cleanly onto the predicted hitbox when ready to hit.
     */
    public Vec3d getFlightPos(LivingEntity target) {
        Vec3d predicted = predict.predictPosition(target, targetPositionMode.getPosition(target));
        if (!overtake.getValue() || mc.player == null) {
            return predicted;
        }

        Vec3d vel = TargetMovementPrediction.resolveVelocity(target);
        double speed = vel.length();
        if (speed < 0.14) {
            return predicted;
        }

        Vec3d overtakePos = predicted.add(vel.normalize().multiply(overtakeDistance.getValue()));
        double dist = mc.player.getEyePos().distanceTo(targetPositionMode.getPosition(target));

        if (shouldSnapToHitbox(target)) {
            return getAttackPos(target);
        }

        float snapRange = hitSnapRange.getValue();
        if (dist <= snapRange + 2.0) {
            double t = MathHelper.clamp((dist - snapRange) / 2.0, 0.0, 1.0);
            return getAttackPos(target).lerp(overtakePos, t);
        }

        return overtakePos;
    }

    public Vec3d getPredictedPos(LivingEntity target) {
        return shouldSnapToHitbox(target) ? getAttackPos(target) : getFlightPos(target);
    }

    private boolean shouldSnapToHitbox(LivingEntity target) {
        if (mc.player == null || target == null) return false;
        double dist = mc.player.getEyePos().distanceTo(targetPositionMode.getPosition(target));
        boolean cooldownReady = AuraModule.getInstance().combatExecutor.combatManager().clickScheduler().isCooldownComplete()
                || AuraModule.getInstance().combatExecutor.combatManager().clickScheduler().isOneTickBeforeAttack();
        return dist <= hitSnapRange.getValue() && cooldownReady;
    }
}
