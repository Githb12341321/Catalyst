package sweetie.evaware.client.features.modules.combat.elytratarget;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Flight helpers for chasing a gliding target.
 *
 * Two things separate a real chase from pointing the camera at someone:
 *
 * 1. Where to aim. Pure homing always sits behind a target that is already
 *    flying, because it aims at where they are, not where they will be. The
 *    intercept solver leads the target by our own closing time, so the nose is
 *    already on the line they are about to cross.
 *
 * 2. What attitude to hold. Elytra speed comes from spending altitude: a level
 *    pitch gives the best glide ratio but a mediocre top speed. When the gap is
 *    growing the nose goes down and speed builds; when the target is close the
 *    nose comes back up, otherwise the pass is overshot and the turn costs more
 *    speed than the dive gained.
 *
 * All speeds here are blocks per tick, matching vanilla velocity units.
 */
public final class ElytraChase {
    private ElytraChase() {
    }

    public static double horizontalSpeed(Vec3d velocity) {
        return Math.hypot(velocity.x, velocity.z) * 20.0;
    }

    public static double speed(Vec3d velocity) {
        return velocity.length() * 20.0;
    }

    /**
     * Iterated lead: each pass re-estimates the arrival time from the distance to
     * the previous guess, which converges in three or four rounds for any sane
     * closing speed. Ticks are converted from seconds at the fixed 20 Hz tick.
     */
    public static Vec3d intercept(LivingEntity target, Vec3d from, double ourSpeedPerTick, double maxLeadTicks) {
        Vec3d targetPos = target.getEntityPos();
        Vec3d targetVel = TargetMovementPrediction.resolveVelocity(target);

        double closing = Math.max(ourSpeedPerTick, 0.35);
        Vec3d point = targetPos;

        for (int i = 0; i < 4; i++) {
            double dist = from.distanceTo(point);
            double leadTicks = Math.min(maxLeadTicks, dist / closing);
            point = targetPos.add(targetVel.multiply(leadTicks));
        }

        return point;
    }

    /**
     * Desired nose attitude. Climb when the target is above us, otherwise dive
     * while the gap is open and level out as we close. The dive depth scales with
     * the speed deficit so a small gap gets a nudge, not a nosedive.
     */
    public static float flightPitch(Vec3d eye, Vec3d point, double ourSpeedPerTick,
                                    double targetSpeedPerTick, float divePitch, float cruisePitch) {
        double dx = point.x - eye.x;
        double dz = point.z - eye.z;
        double horizontal = Math.hypot(dx, dz);
        double dy = point.y - eye.y;

        float toPoint = (float) Math.toDegrees(Math.atan2(-dy, Math.max(horizontal, 0.05)));

        // Too close to the target's altitude line: climbing wins over speed.
        if (dy > 3.0 || horizontal < 6.0) {
            return MathHelper.clamp(toPoint, -60f, 35f);
        }

        double deficit = targetSpeedPerTick - ourSpeedPerTick;
        float attitude;
        if (deficit > 0.015) {
            float depth = (float) Math.min(divePitch, 5.0 + deficit * 260.0);
            attitude = -depth;
        } else {
            attitude = -cruisePitch;
        }

        // Never dive past the point we are flying to by a wide margin.
        float floor = Math.min(toPoint - 22f, 0f);
        return MathHelper.clamp(Math.min(attitude, toPoint), floor, 30f);
    }

    /**
     * True when a firework is worth a slot: the target is pulling away, we are
     * slower than them, or the gap is simply long.
     */
    public static boolean shouldBoost(Vec3d ourVelocity, LivingEntity target, double distance, double gapDistance) {
        if (distance > gapDistance) return true;

        Vec3d targetVel = TargetMovementPrediction.resolveVelocity(target);
        if (speed(targetVel) > speed(ourVelocity) + 2.0) return true;

        return horizontalSpeed(ourVelocity) < 18.0;
    }
}
