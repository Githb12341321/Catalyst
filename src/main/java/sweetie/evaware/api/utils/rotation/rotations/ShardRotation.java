package sweetie.evaware.api.utils.rotation.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;
import sweetie.evaware.client.features.modules.combat.AuraModule;

import java.util.Random;

/**
 * Shard - the new generation profile of the same anticheat family as Sloth.
 *
 * The newer build tightened three things the older one did not measure closely:
 * packet-step granularity against the sensitivity grid, rotation motion across a
 * click, and the dwell time on one aim coordinate. So on top of the Sloth stack
 * (velocity ceiling, spring approach, drift, tremor) this mode adds:
 *
 * - step quantisation: short frames snap to whole GCD increments, which is what
 *   a mouse produces and what a raw float chase does not
 * - click damping: when the scheduler is one tick from an attack the angular
 *   velocity is pulled down, so the hit lands on a settling crosshair
 * - faster drift reroll and a lower ceiling overall, because the new build reads
 *   sustained speed, not just peak speed
 */
public class ShardRotation extends RotationMode {
    private static final long IDLE_RESET_NS = 200_000_000L;

    private static final float YAW_ACCEL = 7600f;
    private static final float PITCH_ACCEL = 5200f;
    private static final float YAW_SPEED = 820f;
    private static final float PITCH_SPEED = 500f;
    private static final float LOCKED_YAW_SPEED = 190f;
    private static final float LOCKED_PITCH_SPEED = 130f;
    private static final float CLICK_YAW_CAP = 140f;
    private static final float CLICK_PITCH_CAP = 95f;

    private static final float BASE_STIFFNESS = 380f;
    private static final float BASE_DAMPING = 30f;

    private static final float SETTLE = 0.45f;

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

    public ShardRotation() {
        super("Shard");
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
            yawVelocity *= 0.35f;
            pitchVelocity *= 0.35f;
            pitchSign = random.nextBoolean() ? 1f : -1f;
        }

        reroll(nowNs, dt);

        boolean clickWindow = isClickWindow();

        float aimYaw = targetRotation.getYaw() + driftYaw;
        float aimPitch = MathHelper.clamp(targetRotation.getPitch() + driftPitch, -90f, 90f);

        float yawDelta = MathHelper.wrapDegrees(aimYaw - virtualYaw);
        float pitchDelta = aimPitch - virtualPitch;
        float absYaw = Math.abs(yawDelta);
        float absPitch = Math.abs(pitchDelta);

        if (absYaw < SETTLE && absPitch < SETTLE) {
            float breatheYaw = (random.nextFloat() - 0.5f) * gcd * 0.7f;
            float breathePitch = (random.nextFloat() - 0.5f) * gcd * 0.5f;
            yawVelocity = 0f;
            pitchVelocity = 0f;
            return new Rotation(virtualYaw + breatheYaw, clampPitch(virtualPitch + breathePitch));
        }

        float yawCap = clickWindow ? CLICK_YAW_CAP : YAW_SPEED;
        float pitchCap = clickWindow ? CLICK_PITCH_CAP : PITCH_SPEED;

        yawVelocity = integrate(yawVelocity, yawDelta, YAW_ACCEL, yawCap, dt);
        pitchVelocity = integrate(pitchVelocity, pitchDelta, PITCH_ACCEL, pitchCap, dt);

        pitchPhase += dt * 5.3f;
        if (absYaw > 2.5f && absPitch < gcd * 2.0f) {
            pitchVelocity += pitchSign * (gcd * 11f + 0.5f * MathHelper.sin(pitchPhase));
        }

        if (absYaw < 1.2f) yawVelocity *= 0.5f;
        if (absPitch < 0.9f) pitchVelocity *= 0.5f;

        float yawStep = quantize(yawVelocity * dt, gcd);
        float pitchStep = quantize(pitchVelocity * dt, gcd);

        virtualYaw += yawStep;
        virtualPitch = clampPitch(virtualPitch + pitchStep);

        if (absYaw < 0.16f && Math.abs(yawVelocity) < 3f) {
            virtualYaw += MathHelper.wrapDegrees(aimYaw - virtualYaw);
            yawVelocity = 0f;
        }
        if (absPitch < 0.14f && Math.abs(pitchVelocity) < 3f) {
            virtualPitch = aimPitch;
            pitchVelocity = 0f;
        }

        return new Rotation(virtualYaw, virtualPitch);
    }

    private float integrate(float velocity, float error, float accel, float cap, float dt) {
        float acceleration = error * stiffness - velocity * damping;
        velocity += MathHelper.clamp(acceleration * dt, -accel * dt, accel * dt);

        velocity *= 0.955f + random.nextFloat() * 0.07f;

        if (random.nextFloat() < 0.012f) {
            velocity *= 0.2f;
        }

        return MathHelper.clamp(velocity, -cap, cap);
    }

    /**
     * A real mouse moves in whole sensitivity increments. Short frames below the
     * visible threshold are the ones a statistical check can measure, so those
     * are the ones that get snapped to the grid.
     */
    private float quantize(float step, float gcd) {
        if (Math.abs(step) < gcd * 4f) {
            return Math.round(step / gcd) * gcd;
        }
        return step;
    }

    private boolean isClickWindow() {
        AuraModule aura = AuraModule.getInstance();
        if (!aura.isEnabled() || aura.target == null) return false;
        return aura.combatExecutor.combatManager().clickScheduler().isOneTickBeforeAttack();
    }

    private void reroll(long nowNs, float dt) {
        if (nowNs >= nextRerollNs) {
            stiffnessTarget = BASE_STIFFNESS * (0.90f + random.nextFloat() * 0.22f);
            dampingTarget = BASE_DAMPING * (0.90f + random.nextFloat() * 0.22f);
            nextRerollNs = nowNs + (180L + random.nextInt(220)) * 1_000_000L;
        }

        float alpha = 1f - (float) Math.exp(-7f * dt);
        stiffness = MathHelper.lerp(alpha, stiffness, stiffnessTarget);
        damping = MathHelper.lerp(alpha, damping, dampingTarget);

        if (nowNs >= nextDriftNs) {
            driftYawTarget = (random.nextFloat() - 0.5f) * 0.7f;
            driftPitchTarget = (random.nextFloat() - 0.5f) * 0.45f;
            nextDriftNs = nowNs + (110L + random.nextInt(200)) * 1_000_000L;
        }

        float driftAlpha = 1f - (float) Math.exp(-6.5f * dt);
        driftYaw = MathHelper.lerp(driftAlpha, driftYaw, driftYawTarget);
        driftPitch = MathHelper.lerp(driftAlpha, driftPitch, driftPitchTarget);
    }

    private Rotation processReset(Rotation targetRotation, float gcd, float dt) {
        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - virtualYaw);
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - virtualPitch;

        float settle = Math.max(0.85f, gcd * 1.1f);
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
