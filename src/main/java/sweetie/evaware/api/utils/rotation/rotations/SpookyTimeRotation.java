package sweetie.evaware.api.utils.rotation.rotations;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.utils.combat.ClickScheduler;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;
import sweetie.evaware.client.features.modules.combat.AuraModule;

import java.util.Random;

public class SpookyTimeRotation extends RotationMode {
    private static final long IDLE_RESET_NS = 160_000_000L;

    private final ClickScheduler clickScheduler;
    private final Random random = new Random();

    private boolean initialized;
    private long lastProcessNs;
    private int lastTargetId = -1;

    private float virtualYaw;
    private float virtualPitch;

    private float slowYawFactor = 1f;
    private float slowPitchFactor = 1f;
    private float targetYawFactor = 1f;
    private float targetPitchFactor = 1f;
    private long nextVariationNs;
    private float arcDirection = 1f;
    private float driftPhase;

    public SpookyTimeRotation(ClickScheduler clickScheduler) {
        super("Spooky Time");
        this.clickScheduler = clickScheduler;
    }

    public void reset() {
        initialized = false;
        lastProcessNs = 0L;
        lastTargetId = -1;
        slowYawFactor = 1f;
        slowPitchFactor = 1f;
        targetYawFactor = 1f;
        targetPitchFactor = 1f;
        nextVariationNs = 0L;
        driftPhase = 0f;
    }

    @Override
    public Rotation process(Rotation currentRotation, Rotation targetRotation, Vec3d vec3d, Entity entity) {
        if (mc.player == null || mc.world == null) {
            return targetRotation;
        }

        long nowNs = System.nanoTime();
        float gcd = Math.max(MouseUtil.getGCD(), 0.0096f);
        float dt = syncInternalState(currentRotation, gcd, nowNs);

        if (entity == null) {
            lastTargetId = -1;
            return processReset(targetRotation, gcd, dt);
        }

        if (entity.getId() != lastTargetId) {
            lastTargetId = entity.getId();
            arcDirection = random.nextBoolean() ? 1f : -1f;
        }

        updateSlowVariation(nowNs, dt);

        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - virtualYaw);
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - virtualPitch;
        float absYaw = Math.abs(yawDelta);
        float absPitch = Math.abs(pitchDelta);

        AuraModule aura = AuraModule.getInstance();
        float auraDistance = aura.getAttackDistance();
        boolean ignoreWalls = aura.options.isEnabled("Ignore walls");
        EntityHitResult hitResult = RaytracingUtil.raytraceEntity(auraDistance, currentRotation, ignoreWalls);
        boolean hasTrace = hitResult != null && hitResult.getEntity() == entity;

        // Avoid micro-jitter only when already resting dead-center on the hitbox.
        if (hasTrace && absYaw < 0.45f && absPitch < 0.40f) {
            return new Rotation(virtualYaw, virtualPitch);
        }

        float envScale = (mc.player.isGliding() || mc.player.isSwimming()) ? 1.25f : 1.0f;

        // Responsive direct angular step (deg/s) without sluggish velocity wind-up so circle-strafing keeps lock.
        float maxYawVel = (hasTrace ? 1050f : 1380f) * slowYawFactor * envScale;
        float maxPitchVel = (hasTrace ? 620f : 820f) * slowPitchFactor * envScale;

        float yawStepAlpha = 1f - (float) Math.exp(-38.0f * dt);
        float pitchStepAlpha = 1f - (float) Math.exp(-34.0f * dt);

        float desiredYawStep = yawDelta * yawStepAlpha;
        float desiredPitchStep = pitchDelta * pitchStepAlpha;

        // Add slight curve on wide turns and avoid zero-pitch deltas on fast horizontal circles.
        driftPhase += dt * (6.0f + slowYawFactor * 1.5f);
        if (absYaw > 5.0f && absPitch < gcd * 3.0f) {
            desiredPitchStep += arcDirection * (gcd * 1.15f + 0.12f * MathHelper.sin(driftPhase));
        }

        float maxYawStep = maxYawVel * dt;
        float maxPitchStep = maxPitchVel * dt;

        float finalYawStep = MathHelper.clamp(desiredYawStep, -maxYawStep, maxYawStep);
        float finalPitchStep = MathHelper.clamp(desiredPitchStep, -maxPitchStep, maxPitchStep);

        virtualYaw += finalYawStep;
        virtualPitch = MathHelper.clamp(virtualPitch + finalPitchStep, -90f, 90f);

        return new Rotation(virtualYaw, virtualPitch);
    }

    private float syncInternalState(Rotation currentRotation, float gcd, long nowNs) {
        float syncThreshold = Math.max(4f, gcd * 4f);
        float dt;

        if (!initialized || (nowNs - lastProcessNs > IDLE_RESET_NS)) {
            initialized = true;
            virtualYaw = currentRotation.getYaw();
            virtualPitch = MathHelper.clamp(currentRotation.getPitch(), -90f, 90f);
            slowYawFactor = 1f;
            slowPitchFactor = 1f;
            targetYawFactor = 1f;
            targetPitchFactor = 1f;
            nextVariationNs = nowNs + 350_000_000L;
            arcDirection = random.nextBoolean() ? 1f : -1f;
            dt = 1f / 60f;
        } else {
            virtualYaw = currentRotation.getYaw() + MathHelper.wrapDegrees(virtualYaw - currentRotation.getYaw());
            float yawDrift = Math.abs(virtualYaw - currentRotation.getYaw());
            float pitchDrift = Math.abs(virtualPitch - currentRotation.getPitch());
            if (yawDrift > syncThreshold || pitchDrift > syncThreshold) {
                virtualYaw = currentRotation.getYaw();
                virtualPitch = MathHelper.clamp(currentRotation.getPitch(), -90f, 90f);
            }
            dt = MathHelper.clamp((nowNs - lastProcessNs) * 1e-9f, 0.001f, 0.045f);
        }

        lastProcessNs = nowNs;
        return dt;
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

        float alpha = 1f - (float) Math.exp(-36.0f * dt);
        float maxYawStep = 1150f * dt;
        float maxPitchStep = 720f * dt;

        virtualYaw += MathHelper.clamp(yawDelta * alpha, -maxYawStep, maxYawStep);
        virtualPitch = MathHelper.clamp(virtualPitch + MathHelper.clamp(pitchDelta * alpha, -maxPitchStep, maxPitchStep), -90f, 90f);

        return new Rotation(virtualYaw, virtualPitch);
    }

    private void updateSlowVariation(long nowNs, float dt) {
        if (nowNs >= nextVariationNs) {
            targetYawFactor = 0.93f + random.nextFloat() * 0.14f;
            targetPitchFactor = 0.93f + random.nextFloat() * 0.14f;
            nextVariationNs = nowNs + (260L + random.nextInt(240)) * 1_000_000L;
        }
        float alpha = 1f - (float) Math.exp(-5.0f * dt);
        slowYawFactor = MathHelper.lerp(alpha, slowYawFactor, targetYawFactor);
        slowPitchFactor = MathHelper.lerp(alpha, slowPitchFactor, targetPitchFactor);
    }

    public static boolean stalin(Entity target) {
        if (target == null || mc.world == null) return false;
        Vec3d pos = target.getEntityPos();
        Box hitbox = target.getBoundingBox();

        float off = 0.05f;

        return !isAir(hitbox.minX - off, pos.y, hitbox.minZ - off)
                || !isAir(hitbox.maxX + off, pos.y, hitbox.minZ - off)
                || !isAir(hitbox.minX - off, pos.y, hitbox.maxZ + off)
                || !isAir(hitbox.maxX + off, pos.y, hitbox.maxZ + off);
    }

    public static boolean isAir(double x, double y, double z) {
        if (mc.world == null) return true;
        return mc.world.getBlockState(new BlockPos(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z))).getBlock() == Blocks.AIR;
    }
}
