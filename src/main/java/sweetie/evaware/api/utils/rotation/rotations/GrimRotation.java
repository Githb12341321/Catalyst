package sweetie.evaware.api.utils.rotation.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;
import sweetie.evaware.client.features.modules.combat.AuraModule;

import java.util.Random;

/**
 * GrimAC-safe rotation mode:
 * - Bounded per-frame/per-tick angular velocity to avoid AimModulo360 / snap flags
 * - Non-linear exponential tracking with subtle speed modulation (avoids constant-step detection)
 * - Guarantees non-zero pitch micro-motion during horizontal turns and smooth non-snapping reset
 */
public class GrimRotation extends RotationMode {
    private static final long IDLE_RESET_NS = 160_000_000L;

    private final Random random = new Random();

    private boolean initialized;
    private long lastProcessNs;
    private int lastTargetId = -1;

    private float virtualYaw;
    private float virtualPitch;

    private float speedScaleYaw = 1f;
    private float speedScalePitch = 1f;
    private float targetScaleYaw = 1f;
    private float targetScalePitch = 1f;
    private long nextModulationNs;
    private float curveSign = 1f;
    private float curvePhase;

    public GrimRotation() {
        super("Grim");
    }

    public void reset() {
        initialized = false;
        lastProcessNs = 0L;
        lastTargetId = -1;
        speedScaleYaw = 1f;
        speedScalePitch = 1f;
        targetScaleYaw = 1f;
        targetScalePitch = 1f;
        nextModulationNs = 0L;
        curvePhase = 0f;
    }

    @Override
    public Rotation process(Rotation currentRotation, Rotation targetRotation, Vec3d vec3d, Entity entity) {
        if (mc.player == null || mc.world == null) {
            return targetRotation;
        }

        long nowNs = System.nanoTime();
        float gcd = Math.max(MouseUtil.getGCD(), 0.0096f);
        float dt = syncState(currentRotation, gcd, nowNs);

        if (entity == null) {
            lastTargetId = -1;
            return processReset(targetRotation, gcd, dt);
        }

        if (entity.getId() != lastTargetId) {
            lastTargetId = entity.getId();
            curveSign = random.nextBoolean() ? 1f : -1f;
        }

        updateModulation(nowNs, dt);

        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - virtualYaw);
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - virtualPitch;
        float absYaw = Math.abs(yawDelta);
        float absPitch = Math.abs(pitchDelta);

        AuraModule aura = AuraModule.getInstance();
        EntityHitResult hit = RaytracingUtil.raytraceEntity(
                aura.getAttackDistance(),
                currentRotation,
                aura.options.isEnabled("Ignore walls")
        );
        boolean onTarget = hit != null && hit.getEntity() == entity;

        // Avoid micro-jitter on dead-center lock
        if (onTarget && absYaw < 0.65f && absPitch < 0.55f) {
            return new Rotation(virtualYaw, virtualPitch);
        }

        float envBoost = (mc.player.isGliding() || mc.player.isSwimming()) ? 1.2f : 1.0f;
        float maxYawVel = (onTarget ? 660f : 840f) * speedScaleYaw * envBoost;
        float maxPitchVel = (onTarget ? 430f : 560f) * speedScalePitch * envBoost;

        float yawAlpha = 1f - (float) Math.exp(-26.0f * dt);
        float pitchAlpha = 1f - (float) Math.exp(-22.0f * dt);

        float yawStep = yawDelta * yawAlpha;
        float pitchStep = pitchDelta * pitchAlpha;

        // Prevent flat zero-pitch sweeps during fast horizontal turns
        curvePhase += dt * 5.8f;
        if (absYaw > 2.5f && absPitch < gcd * 2.0f) {
            pitchStep += curveSign * (gcd * 1.25f + 0.08f * MathHelper.sin(curvePhase));
        }

        float maxYawStep = maxYawVel * dt;
        float maxPitchStep = maxPitchVel * dt;

        virtualYaw += MathHelper.clamp(yawStep, -maxYawStep, maxYawStep);
        virtualPitch = MathHelper.clamp(virtualPitch + MathHelper.clamp(pitchStep, -maxPitchStep, maxPitchStep), -90f, 90f);

        return new Rotation(virtualYaw, virtualPitch);
    }

    private Rotation processReset(Rotation targetRotation, float gcd, float dt) {
        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - virtualYaw);
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - virtualPitch;

        float settle = Math.max(0.85f, gcd * 1.1f);
        if (Math.abs(yawDelta) < settle && Math.abs(pitchDelta) < settle) {
            virtualYaw += yawDelta;
            virtualPitch = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f);
            return new Rotation(virtualYaw, virtualPitch);
        }

        float alpha = 1f - (float) Math.exp(-24.0f * dt);
        float maxYawStep = 760f * dt;
        float maxPitchStep = 500f * dt;

        virtualYaw += MathHelper.clamp(yawDelta * alpha, -maxYawStep, maxYawStep);
        virtualPitch = MathHelper.clamp(virtualPitch + MathHelper.clamp(pitchDelta * alpha, -maxPitchStep, maxPitchStep), -90f, 90f);

        return new Rotation(virtualYaw, virtualPitch);
    }

    private float syncState(Rotation currentRotation, float gcd, long nowNs) {
        float syncThreshold = Math.max(4f, gcd * 4f);
        float dt;

        if (!initialized || (nowNs - lastProcessNs > IDLE_RESET_NS)) {
            initialized = true;
            virtualYaw = currentRotation.getYaw();
            virtualPitch = MathHelper.clamp(currentRotation.getPitch(), -90f, 90f);
            speedScaleYaw = 1f;
            speedScalePitch = 1f;
            targetScaleYaw = 1f;
            targetScalePitch = 1f;
            nextModulationNs = nowNs + 300_000_000L;
            curveSign = random.nextBoolean() ? 1f : -1f;
            dt = 1f / 60f;
        } else {
            virtualYaw = currentRotation.getYaw() + MathHelper.wrapDegrees(virtualYaw - currentRotation.getYaw());
            if (Math.abs(virtualYaw - currentRotation.getYaw()) > syncThreshold
                    || Math.abs(virtualPitch - currentRotation.getPitch()) > syncThreshold) {
                virtualYaw = currentRotation.getYaw();
                virtualPitch = MathHelper.clamp(currentRotation.getPitch(), -90f, 90f);
            }
            dt = MathHelper.clamp((nowNs - lastProcessNs) * 1e-9f, 0.001f, 0.045f);
        }

        lastProcessNs = nowNs;
        return dt;
    }

    private void updateModulation(long nowNs, float dt) {
        if (nowNs >= nextModulationNs) {
            targetScaleYaw = 0.90f + random.nextFloat() * 0.20f;
            targetScalePitch = 0.90f + random.nextFloat() * 0.20f;
            nextModulationNs = nowNs + (220L + random.nextInt(220)) * 1_000_000L;
        }
        float alpha = 1f - (float) Math.exp(-6.0f * dt);
        speedScaleYaw = MathHelper.lerp(alpha, speedScaleYaw, targetScaleYaw);
        speedScalePitch = MathHelper.lerp(alpha, speedScalePitch, targetScalePitch);
    }
}
