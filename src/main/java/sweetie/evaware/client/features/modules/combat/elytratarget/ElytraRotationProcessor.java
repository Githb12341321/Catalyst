package sweetie.evaware.client.features.modules.combat.elytratarget;

import lombok.Getter;
import net.minecraft.entity.LivingEntity;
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

    public ElytraRotationProcessor(ElytraTargetModule elytraTargetModule) {
        this.elytraTargetModule = elytraTargetModule;
        addSettings(customRotations, sharpRotations, overtake, overtakeDistance, hitSnapRange, freeLook, rotateAt);
        addSettings(predict.getSettings());
    }

    public boolean using() {
        return elytraTargetModule.isEnabled() && AuraModule.getInstance().target != null && mc.player != null && mc.player.isGliding();
    }

    public void processRotation() {
        LivingEntity target = AuraModule.getInstance().target;
        if (!using() || !customRotations.getValue() || target == null) return;

        Vec3d flightTarget = getFlightPos(target);
        Rotation targetRotation = RotationUtil.rotationAt(flightTarget);

        Rotation currentRotation = RotationManager.getInstance().getCurrentRotation();
        if (currentRotation == null) {
            currentRotation = new Rotation(mc.player.getYaw(), mc.player.getPitch());
        }

        Rotation processedRotation = process(currentRotation, targetRotation, shouldSnapToHitbox(target));

        RotationStrategy strategy = new RotationStrategy(new InstantRotation(), true, false)
                .clientLook(!freeLook.getValue());

        RotationManager.getInstance().addRotation(
                new Rotation.VecRotation(processedRotation, flightTarget),
                target,
                strategy,
                TaskPriority.HIGH,
                elytraTargetModule
        );
    }

    private Rotation process(Rotation currentRotation, Rotation targetRotation, boolean snappingToHit) {
        Rotation delta = currentRotation.rotationDeltaTo(targetRotation);

        float deltaYaw = delta.getYaw();
        float deltaPitch = delta.getPitch();
        float absYaw = Math.abs(deltaYaw);
        float absPitch = Math.abs(deltaPitch);

        float baseYaw = sharpRotations.getValue() ? 82f : (snappingToHit ? 65f : 42f);
        float basePitch = sharpRotations.getValue() ? 65f : (snappingToHit ? 52f : 32f);

        float turnBoost = absYaw > 75f ? 1.55f : (absYaw > 35f ? 1.25f : 1.0f);
        float yawSpeed = baseYaw * turnBoost;
        float pitchSpeed = basePitch * turnBoost;

        float moveYaw = MathHelper.clamp(deltaYaw, -yawSpeed, yawSpeed);
        float movePitch = MathHelper.clamp(deltaPitch, -pitchSpeed, pitchSpeed);

        return new Rotation(
                currentRotation.getYaw() + moveYaw,
                MathHelper.clamp(currentRotation.getPitch() + movePitch, -90.0f, 90.0f)
        );
    }

    /**
     * Hitbox-centered prediction point used by Aura when swinging so raytrace & hit distance connect cleanly.
     */
    public Vec3d getAttackPos(LivingEntity target) {
        Vec3d basePos = targetPositionMode.getPosition(target);
        double hitLead = Math.min(predict.multiplier.getValue(), 1.6);
        return predict.predictPosition(target, basePos, hitLead);
    }

    /**
     * Smart overtake (перегон) point: leads in front of a moving target while chasing or on cooldown,
     * then snaps cleanly onto the predicted hitbox when ready to land a hit.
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
