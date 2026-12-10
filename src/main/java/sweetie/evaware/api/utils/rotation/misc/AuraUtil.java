package sweetie.evaware.api.utils.rotation.misc;

import lombok.experimental.UtilityClass;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.TimerUtil;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.client.features.modules.combat.AuraModule;

@UtilityClass
public class AuraUtil implements QuickImports {
    private Vec3d dvdPoint = Vec3d.ZERO;
    private Vec3d dvdMotion = Vec3d.ZERO;

    private float hitCount = 0;
    private TimerUtil attackTimer = new TimerUtil();

    private int spookyLastEntityId = -1;
    private long spookyLastUpdateNs = 0L;
    private float spookyRelX = 0.5f;
    private float spookyRelY = 0.68f;
    private float spookyRelZ = 0.5f;
    private float spookyHitNudgeX = 0f;
    private float spookyHitNudgeY = 0f;
    private float spookyHitNudgeZ = 0f;

    private static final float[] SPOOKY_CORE_Y_LAYERS = {0.68f, 0.56f, 0.76f};
    private static final float[] SPOOKY_FALLBACK_Y_LAYERS = {0.84f, 0.36f, 0.20f};
    private static final float[][] SPOOKY_CORE_XZ_OFFSETS = {
            {0.50f, 0.50f},
            {0.38f, 0.50f},
            {0.62f, 0.50f},
            {0.50f, 0.38f},
            {0.50f, 0.62f}
    };
    private static final float[][] SPOOKY_EDGE_XZ_OFFSETS = {
            {0.24f, 0.50f},
            {0.76f, 0.50f},
            {0.50f, 0.24f},
            {0.50f, 0.76f},
            {0.26f, 0.26f},
            {0.74f, 0.26f},
            {0.26f, 0.74f},
            {0.74f, 0.74f}
    };

    public void onAttack(String mode) {
        switch (mode) {
            case "Spooky Time", "Grim" -> {
                spookyHitNudgeX = MathUtil.randomInRange(-0.025f, 0.025f);
                spookyHitNudgeY = MathUtil.randomInRange(-0.025f, 0.025f);
                spookyHitNudgeZ = MathUtil.randomInRange(-0.025f, 0.025f);
            }

            case "Lony Grief" -> {
                attackTimer.reset();
            }

            default -> {
                hitCount += 1;
                if (hitCount >= 3) {
                    hitCount = 0;
                }
            }
        }
    }

    public Vec3d getAimpoint(LivingEntity entity, String mode) {
        switch (mode) {
            case "Holy World" -> {
                return getDvDPoint(entity);
            }

            case "Spooky Time", "Grim" -> {
                return getSpookyTimePoint(entity);
                //return getBestVector(entity, 0f);
            }

            case "Lony Grief" -> {
                return getDistanceBasedPoint(entity);
                //return getBestVector(entity, 0f);
            }

            case "Fun Time" -> {
                return getDistanceBasedPoint(entity);
            }

            default -> {
                return RotationUtil.getSpot(entity);
            }
        }
    }

    public Vec3d getBestVector(Entity entity, float jitterOnBoxValue) {
        double yExpand = MathHelper.clamp(mc.player.getEyeHeight(mc.player.getPose()) - entity.getEyeHeight(entity.getPose()), entity.getHeight() / 2, entity.getHeight())
                / (mc.player.isGliding() ? 10 : !mc.options.jumpKey.isPressed() && mc.player.isOnGround() ?
                entity.isSneaking() ? 0.8F : 0.6f : 1F);

        Vec3d finalVector = entity.getEntityPos().add(0, yExpand, 0);
        return finalVector.add(jitterOnBoxValue, jitterOnBoxValue / 2, jitterOnBoxValue);
    }

    public Vec3d getSpookyTimePoint(Entity entity) {
        if (entity == null || mc.player == null || mc.world == null) {
            return entity != null ? entity.getEntityPos() : Vec3d.ZERO;
        }

        long nowNs = System.nanoTime();
        float dt = spookyLastUpdateNs > 0L
                ? MathHelper.clamp((nowNs - spookyLastUpdateNs) * 1e-9f, 0.001f, 0.05f)
                : 1f / 60f;
        spookyLastUpdateNs = nowNs;

        Vec3d eye = mc.player.getEyePos();
        Box box = entity.getBoundingBox();
        AuraModule aura = AuraModule.getInstance();
        double attackDist = aura.getAttackDistance();
        boolean ignoreWalls = aura.options.isEnabled("Ignore walls");
        Rotation currentRot = RotationManager.getInstance().getRotation();

        double lenX = Math.max(box.getLengthX(), 1e-4);
        double lenY = Math.max(box.getLengthY(), 1e-4);
        double lenZ = Math.max(box.getLengthZ(), 1e-4);

        float nearestRelX = MathHelper.clamp((float) ((eye.x - box.minX) / lenX), 0.32f, 0.68f);
        float nearestRelZ = MathHelper.clamp((float) ((eye.z - box.minZ) / lenZ), 0.32f, 0.68f);
        float coreRelX = MathHelper.lerp(0.30f, 0.50f, nearestRelX);
        float coreRelZ = MathHelper.lerp(0.30f, 0.50f, nearestRelZ);

        float eyeMatchRelY = MathHelper.clamp((float) ((eye.y - box.minY) / lenY), 0.42f, 0.78f);
        float idealRelY = MathHelper.lerp(0.45f, 0.68f, eyeMatchRelY);

        boolean sameEntity = entity.getId() == spookyLastEntityId;
        SpookyPick best = new SpookyPick(coreRelX, idealRelY, coreRelZ, Double.POSITIVE_INFINITY, false);

        // Evaluate current tracked relative point first with strong hysteresis so aim stays stable while circling.
        if (sameEntity) {
            Vec3d prevPt = boxPointFromRel(box, spookyRelX, spookyRelY, spookyRelZ);
            double prevScore = scoreSpookyCandidate(eye, prevPt, spookyRelX, spookyRelY, spookyRelZ, idealRelY, currentRot, attackDist, -3.5);
            boolean prevVisible = ignoreWalls || isSpookyPointVisible(eye, prevPt);
            if (!prevVisible) {
                prevScore += 1000.0;
            }
            best = new SpookyPick(spookyRelX, spookyRelY, spookyRelZ, prevScore, prevVisible);
        }

        float[][] coreXz = concatXz(new float[][]{{coreRelX, coreRelZ}, {nearestRelX, nearestRelZ}}, SPOOKY_CORE_XZ_OFFSETS);
        float[] coreY = concatY(new float[]{eyeMatchRelY}, SPOOKY_CORE_Y_LAYERS);

        // Phase 1: Search compact center/chest core multipoints so hits stay solidly inside the hitbox.
        best = searchSpookyGrid(eye, box, coreY, coreXz, idealRelY, currentRot, attackDist, ignoreWalls, 0.0, best);

        if (aura.getAimMode().is("Spooky Time")) {
            best = searchSpookyGrid(eye, box, coreY, SPOOKY_EDGE_XZ_OFFSETS,
                    idealRelY, currentRot, attackDist, ignoreWalls, 3.0, best);
        }
        boolean bestInReach = best.visible() && eye.distanceTo(boxPointFromRel(box, best.rx(), best.ry(), best.rz())) <= attackDist;
        if (!bestInReach) {
            float[] allY = concatY(coreY, SPOOKY_FALLBACK_Y_LAYERS);
            float[][] allXz = concatXz(coreXz, SPOOKY_EDGE_XZ_OFFSETS);
            best = searchSpookyGrid(eye, box, allY, allXz, idealRelY, currentRot, attackDist, ignoreWalls, 12.0, best);
        }

        if (!sameEntity) {
            spookyLastEntityId = entity.getId();
            spookyRelX = best.rx();
            spookyRelY = best.ry();
            spookyRelZ = best.rz();
            spookyHitNudgeX = 0f;
            spookyHitNudgeY = 0f;
            spookyHitNudgeZ = 0f;
        } else {
            Vec3d curPt = boxPointFromRel(box, spookyRelX, spookyRelY, spookyRelZ);
            boolean curBlocked = !ignoreWalls && best.visible() && !isSpookyPointVisible(eye, curPt);
            boolean curOutOfReach = eye.distanceTo(curPt) > attackDist;
            // Shift quickly only when blocked or out of reach; otherwise glide slowly so multipoints stay calm.
            float blendRate = (curBlocked || curOutOfReach) ? 24.0f : 6.5f;
            float alpha = 1.0f - (float) Math.exp(-blendRate * dt);

            spookyRelX = MathHelper.lerp(alpha, spookyRelX, best.rx());
            spookyRelY = MathHelper.lerp(alpha, spookyRelY, best.ry());
            spookyRelZ = MathHelper.lerp(alpha, spookyRelZ, best.rz());

            float nudgeDecay = (float) Math.exp(-9.0 * dt);
            spookyHitNudgeX *= nudgeDecay;
            spookyHitNudgeY *= nudgeDecay;
            spookyHitNudgeZ *= nudgeDecay;
        }

        float finalRelX = MathHelper.clamp(spookyRelX + spookyHitNudgeX, 0.22f, 0.78f);
        float finalRelY = MathHelper.clamp(spookyRelY + spookyHitNudgeY, 0.20f, 0.86f);
        float finalRelZ = MathHelper.clamp(spookyRelZ + spookyHitNudgeZ, 0.22f, 0.78f);
        Vec3d result = boxPointFromRel(box, finalRelX, finalRelY, finalRelZ);

        if (!ignoreWalls && best.visible() && !isSpookyPointVisible(eye, result)) {
            return boxPointFromRel(box, best.rx(), best.ry(), best.rz());
        }

        return result;
    }

    private record SpookyPick(float rx, float ry, float rz, double score, boolean visible) {}

    private SpookyPick searchSpookyGrid(
            Vec3d eye,
            Box box,
            float[] yLayers,
            float[][] xzOffsets,
            float idealRelY,
            Rotation currentRot,
            double attackDist,
            boolean ignoreWalls,
            double layerPenalty,
            SpookyPick currentBest
    ) {
        SpookyPick best = currentBest;
        for (float ry : yLayers) {
            for (float[] xz : xzOffsets) {
                float rx = xz[0];
                float rz = xz[1];
                Vec3d candidate = boxPointFromRel(box, rx, ry, rz);
                double geomScore = scoreSpookyCandidate(eye, candidate, rx, ry, rz, idealRelY, currentRot, attackDist, layerPenalty);

                if (best.visible() && geomScore >= best.score()) {
                    continue;
                }

                boolean visible = ignoreWalls || isSpookyPointVisible(eye, candidate);
                double totalScore = visible ? geomScore : geomScore + 1000.0;

                if (visible == best.visible() ? totalScore < best.score() : visible) {
                    best = new SpookyPick(rx, ry, rz, totalScore, visible);
                }
            }
        }
        return best;
    }

    private float[] concatY(float[] a, float[] b) {
        float[] out = new float[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private float[][] concatXz(float[][] a, float[][] b) {
        float[][] out = new float[a.length + b.length][];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private Vec3d boxPointFromRel(Box box, float rx, float ry, float rz) {
        return new Vec3d(
                MathHelper.lerp(rx, box.minX, box.maxX),
                MathHelper.lerp(ry, box.minY, box.maxY),
                MathHelper.lerp(rz, box.minZ, box.maxZ)
        );
    }

    private double scoreSpookyCandidate(
            Vec3d eye,
            Vec3d point,
            float rx,
            float ry,
            float rz,
            float idealRelY,
            Rotation currentRot,
            double attackDist,
            double bonus
    ) {
        double dist = eye.distanceTo(point);
        double reachCost = dist <= attackDist
                ? dist * 0.65
                : 250.0 + (dist - attackDist) * 20.0;

        Rotation targetRot = RotationUtil.fromVec3d(point.subtract(eye));
        double yawDiff = Math.abs(MathHelper.wrapDegrees(targetRot.getYaw() - currentRot.getYaw()));
        double pitchDiff = Math.abs(targetRot.getPitch() - currentRot.getPitch());
        double angleCost = Math.hypot(yawDiff, pitchDiff * 1.15) * 0.35;

        double chestBias = Math.abs(ry - idealRelY) * 20.0;
        double edgeBias = Math.hypot(rx - 0.5, rz - 0.5) * 16.0;

        return reachCost + angleCost + chestBias + edgeBias + bonus;
    }

    private boolean isSpookyPointVisible(Vec3d eye, Vec3d point) {
        if (mc.world == null || mc.player == null) return true;
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eye,
                point,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        return hit.getType() == HitResult.Type.MISS
                || hit.getPos().squaredDistanceTo(eye) >= point.squaredDistanceTo(eye) - 1e-3;
    }

    public Vec3d getDistanceBasedPoint(Entity entity) {
        Vec3d eye = mc.player.getEyePos();
        Box box = entity.getBoundingBox();

        float attackDistance = AuraModule.getInstance().getAttackDistance() + AuraModule.getInstance().getPreDistance();
        float distanceFactor = (float) (mc.player.getEntityPos().distanceTo(entity.getEntityPos()) / attackDistance);

        float minY = (float) (box.maxY - box.minY);
        float clampedY = (float) Math.max(box.minY + minY * distanceFactor, box.minY + minY * 0.3f);

        float safePoint = entity.getWidth() * 0.4f;

        Vec3d basePoint = new Vec3d(
                MathHelper.clamp(eye.x, box.minX + safePoint, box.maxX - safePoint),
                MathHelper.clamp(eye.y, box.minY, clampedY),
                MathHelper.clamp(eye.z, box.minZ + safePoint, box.maxZ - safePoint)
        );

        return basePoint;
    }

    public Vec3d getDvDPoint(Entity entity) {
        float minMotionXZ = 0.003f;
        float maxMotionXZ = 0.04f;

        float minMotionY = 0.001f;
        float maxMotionY = 0.03f;

        double lengthX = entity.getBoundingBox().getLengthX();
        double lengthY = entity.getBoundingBox().getLengthY() * 0.8f;
        double lengthZ = entity.getBoundingBox().getLengthZ();

        if (dvdMotion.equals(Vec3d.ZERO))
            dvdMotion = new Vec3d(MathUtil.randomInRange(-0.05f, 0.05f), MathUtil.randomInRange(-0.05f, 0.05f), MathUtil.randomInRange(-0.05f, 0.05f));

        dvdPoint = dvdPoint.add(dvdMotion);

        if (dvdPoint.x >= (lengthX - 0.05) / 2.0)
            dvdMotion = new Vec3d(-MathUtil.randomInRange(minMotionXZ, maxMotionXZ), dvdMotion.getY(), dvdMotion.getZ());

        if (dvdPoint.y >= lengthY)
            dvdMotion = new Vec3d(dvdMotion.getX(), -MathUtil.randomInRange(minMotionY, maxMotionY), dvdMotion.getZ());

        if (dvdPoint.z >= (lengthZ - 0.05) / 2.0)
            dvdMotion = new Vec3d(dvdMotion.getX(), dvdMotion.getY(), -MathUtil.randomInRange(minMotionXZ, maxMotionXZ));

        if (dvdPoint.x <= -(lengthX - 0.05) / 2.0)
            dvdMotion = new Vec3d(MathUtil.randomInRange(minMotionXZ, 0.03f), dvdMotion.getY(), dvdMotion.getZ());

        if (dvdPoint.y <= 0.05)
            dvdMotion = new Vec3d(dvdMotion.getX(), MathUtil.randomInRange(minMotionY, maxMotionY), dvdMotion.getZ());

        if (dvdPoint.z <= -(lengthZ - 0.05) / 2.0)
            dvdMotion = new Vec3d(dvdMotion.getX(), dvdMotion.getY(), MathUtil.randomInRange(minMotionXZ, maxMotionXZ));

        dvdPoint.add(MathUtil.randomInRange(-0.03f, 0.03f), 0f, MathUtil.randomInRange(-0.03f, 0.03f));

        Vec3d dvdPointed = entity.getEntityPos().add(dvdPoint);
        Box box = entity.getBoundingBox();
        return new Vec3d(
                MathHelper.clamp(dvdPointed.x, box.minX, box.maxX),
                MathHelper.clamp(dvdPointed.y, box.minY, box.maxY),
                MathHelper.clamp(dvdPointed.z, box.minZ, box.maxZ)
        );
    }
}