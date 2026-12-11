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
 * Sloth rotation mode (Sloth and Shard are the same anticheat, one profile).
 *
 * Sloth measures the path the crosshair travels between packets, then builds a
 * profile from it: angular velocity, acceleration shape, step-size distribution,
 * overshoot behaviour and whether the aim point ever moves off one coordinate.
 * The mode has to look boring in all of those at once, so the stack is:
 *
 * - hard velocity ceiling in deg/s scaled by real dt, so no frame spike can turn
 *   into a packet-sized snap
 * - second-order spring/damper for the actual approach, which gives a real
 *   acceleration profile, a small overshoot on wide corrections and a
 *   deceleration tail instead of a constant-step chase
 * - aim point drift inside the hitbox via a slow random walk, so the crosshair
 *   is never parked on one relative coordinate
 * - stiffness and damping re-rolled every few hundred milliseconds, tremor
 *   multiplied into velocity, occasional half-step for a noisy histogram
 * - once the ray is on target the speed collapses to a micro band and only
 *   breathes; wide yaw turns always drag pitch with them
 */
public class SlothRotation extends RotationMode {
    private static final long IDLE_RESET_NS = 200_000_000L;

    private static final float YAW_ACCEL = 9000f;
    private static final float PITCH_ACCEL = 6200f;
    private static final float YAW_SPEED = 1040f;
    private static final float PITCH_SPEED = 620f;
    private static final float LOCKED_YAW_SPEED = 240f;
    private static final float LOCKED_PITCH_SPEED = 170f;

    private static final float BASE_STIFFNESS = 420f;
    private static final float BASE_DAMPING = 31f;

    private static final float SETTLE = 0.55f;

    private final Random random = new Random();

    private boolean initialized;
    private long lastProcessNs;
    private long nextRerollNs;
    private long nextDriftNs;
    private int lastTargetId = -1;

    private float virtualYaw;
    private float virtualPitch;

    private float yawVelocity;
    private float pitchVelocity;

    private float stiffness = BASE_STIFFNESS;
    private float damping = BASE_DAMPING;
    private float stiffnessTarget = BASE_STIFFNESS;
    private float dampingTarget = BASE_DAMPING;

    private float driftYaw;
    private float driftPitch;
    private float driftYawTarget;
    private float driftPitchTarget;

    private float pitchSign = 1f;
    private float pitchPhase;

    public SlothRotation() {
        super("Sloth");
    }

    public void reset() {
        initialized = false;
        lastProcessNs = 0L;
        nextRerollNs = 0L;
        nextDriftNs = 0L;
        lastTargetId = -1;
        yawVelocity = 0f;
        pitchVelocity = 0f;
        stiffness = BASE_STIFFNESS;
        damping = BASE_DAMPING;
        stiffnessTarget = BASE_STIFFNESS;
        dampingTarget = BASE_DAMPING;
        driftYaw = 0f;
        driftPitch = 0f;
        driftYawTarget = 0f;
        driftPitchTarget = 0f;
        pitchSign = 1f;
        pitchPhase = 0f;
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
            yawVelocity *= 0.4f;
            pitchVelocity *= 0.4f;
            pitchSign = random.nextBoolean() ? 1f : -1f;
        }

        reroll(nowNs, dt);

        AuraModule aura = AuraModule.getInstance();
        EntityHitResult hit = RaytracingUtil.raytraceEntity(
                aura.getAttackDistance(),
                currentRotation,
                aura.options.isEnabled("Ignore walls")
        );
        boolean onTarget = hit != null && hit.getEntity() == entity;

        float aimYaw = targetRotation.getYaw() + driftYaw;
        float aimPitch = MathHelper.clamp(targetRotation.getPitch() + driftPitch, -90f, 90f);

        float yawDelta = MathHelper.wrapDegrees(aimYaw - virtualYaw);
        float pitchDelta = aimPitch - virtualPitch;
        float absYaw = Math.abs(yawDelta);
        float absPitch = Math.abs(pitchDelta);

        if (onTarget && absYaw < SETTLE && absPitch < SETTLE) {
            float breatheYaw = (random.nextFloat() - 0.5f) * gcd * 0.8f;
            float breathePitch = (random.nextFloat() - 0.5f) * gcd * 0.6f;
            return new Rotation(virtualYaw + breatheYaw, clampPitch(virtualPitch + breathePitch));
        }

        float yawCap = onTarget ? LOCKED_YAW_SPEED : YAW_SPEED;
        float pitchCap = onTarget ? LOCKED_PITCH_SPEED : PITCH_SPEED;

        yawVelocity = integrate(yawVelocity, yawDelta, YAW_ACCEL, yawCap, dt);
        pitchVelocity = integrate(pitchVelocity, pitchDelta, PITCH_ACCEL, pitchCap, dt);

        // Wide horizontal turn: never let pitch stay frozen at the GCD floor.
        pitchPhase += dt * 4.7f;
        if (absYaw > 3.0f && absPitch < gcd * 2.0f) {
            pitchVelocity += pitchSign * (gcd * 12f + 0.6f * MathHelper.sin(pitchPhase));
        }

        // The last few degrees never arrive at the same speed as the first ones.
        if (absYaw < 1.4f) yawVelocity *= 0.55f;
        if (absPitch < 1.0f) pitchVelocity *= 0.55f;

        virtualYaw += yawVelocity * dt;
        virtualPitch = clampPitch(virtualPitch + pitchVelocity * dt);

        if (absYaw < 0.18f && Math.abs(yawVelocity) < 4f) {
            virtualYaw += MathHelper.wrapDegrees(aimYaw - virtualYaw);
            yawVelocity = 0f;
        }
        if (absPitch < 0.15f && Math.abs(pitchVelocity) < 4f) {
            virtualPitch = aimPitch;
            pitchVelocity = 0f;
        }

        return new Rotation(virtualYaw, virtualPitch);
    }

    private float integrate(float velocity, float error, float accel, float cap, float dt) {
        float acceleration = error * stiffness - velocity * damping;
        velocity += MathHelper.clamp(acceleration * dt, -accel * dt, accel * dt);

        // Hand tremor: multiplicative, so it scales with the speed of the movement.
        velocity *= 0.965f + random.nextFloat() * 0.07f;

        if (random.nextFloat() < 0.018f) {
            velocity *= 0.25f;
        }

        return MathHelper.clamp(velocity, -cap, cap);
    }

    private void reroll(long nowNs, float dt) {
        if (nowNs >= nextRerollNs) {
            stiffnessTarget = BASE_STIFFNESS * (0.88f + random.nextFloat() * 0.26f);
            dampingTarget = BASE_DAMPING * (0.88f + random.nextFloat() * 0.26f);
            nextRerollNs = nowNs + (220L + random.nextInt(260)) * 1_000_000L;
        }

        float alpha = 1f - (float) Math.exp(-7f * dt);
        stiffness = MathHelper.lerp(alpha, stiffness, stiffnessTarget);
        damping = MathHelper.lerp(alpha, damping, dampingTarget);

        if (nowNs >= nextDriftNs) {
            driftYawTarget = (random.nextFloat() - 0.5f) * 1.05f;
            driftPitchTarget = (random.nextFloat() - 0.5f) * 0.7f;
            nextDriftNs = nowNs + (140L + random.nextInt(260)) * 1_000_000L;
        }

        float driftAlpha = 1f - (float) Math.exp(-6f * dt);
        driftYaw = MathHelper.lerp(driftAlpha, driftYaw, driftYawTarget);
        driftPitch = MathHelper.lerp(driftAlpha, driftPitch, driftPitchTarget);
    }

    private Rotation processReset(Rotation targetRotation, float gcd, float dt) {
        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - virtualYaw);
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - virtualPitch;

        float settle = Math.max(0.9f, gcd * 1.2f);
        if (Math.abs(yawDelta) < settle && Math.abs(pitchDelta) < settle) {
            virtualYaw += yawDelta;
            virtualPitch = clampPitch(targetRotation.getPitch());
            yawVelocity = 0f;
            pitchVelocity = 0f;
            return new Rotation(virtualYaw, virtualPitch);
        }

        float alpha = 1f - (float) Math.exp(-20f * dt);
        float maxYawStep = YAW_SPEED * dt;
        float maxPitchStep = PITCH_SPEED * dt;

        virtualYaw += MathHelper.clamp(yawDelta * alpha, -maxYawStep, maxYawStep);
        virtualPitch = clampPitch(virtualPitch + MathHelper.clamp(pitchDelta * alpha, -maxPitchStep, maxPitchStep));
        yawVelocity = 0f;
        pitchVelocity = 0f;

        return new Rotation(virtualYaw, virtualPitch);
    }

    private float syncState(Rotation currentRotation, float gcd, long nowNs) {
        float syncThreshold = Math.max(3.5f, gcd * 4f);
        float dt;

        if (!initialized || (nowNs - lastProcessNs > IDLE_RESET_NS)) {
            initialized = true;
            virtualYaw = currentRotation.getYaw();
            virtualPitch = clampPitch(currentRotation.getPitch());
            yawVelocity = 0f;
            pitchVelocity = 0f;
            pitchSign = random.nextBoolean() ? 1f : -1f;
            dt = 1f / 60f;
        } else {
            virtualYaw = currentRotation.getYaw() + MathHelper.wrapDegrees(virtualYaw - currentRotation.getYaw());
            if (Math.abs(virtualYaw - currentRotation.getYaw()) > syncThreshold
                    || Math.abs(virtualPitch - currentRotation.getPitch()) > syncThreshold) {
                virtualYaw = currentRotation.getYaw();
                virtualPitch = clampPitch(currentRotation.getPitch());
                yawVelocity = 0f;
                pitchVelocity = 0f;
            }
            dt = MathHelper.clamp((nowNs - lastProcessNs) * 1e-9f, 0.001f, 0.05f);
        }

        lastProcessNs = nowNs;
        return dt;
    }

    private float clampPitch(float pitch) {
        return MathHelper.clamp(pitch, -90f, 90f);
    }
}
