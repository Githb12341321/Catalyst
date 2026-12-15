package sweetie.evaware.api.utils.pve;

import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.system.interfaces.QuickImports;

public final class RouteFollower implements QuickImports {
    public enum Result { ACTIVE, FINISHED, BLOCKED, TOO_FAR }
    private final PveMovement movement;
    private MovementRoute route;
    private int index, blocked;
    private boolean loop;
    public RouteFollower(PveMovement movement) { this.movement = movement; }

    public boolean start(MovementRoute route, boolean loop) {
        this.route = route; this.loop = loop; index = blocked = 0;
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < route.samples().size(); i++) {
            double distance = route.samples().get(i).distanceSquared(mc.player.getX(), mc.player.getY(), mc.player.getZ());
            if (distance < nearest) { nearest = distance; index = i; }
        }
        return nearest <= 36;
    }

    public Result tick(boolean forceSneak) {
        if (route == null) return Result.FINISHED;
        var samples = route.samples();
        Vec3d position = mc.player.getEntityPos();
        while (index < samples.size() - 1 && samples.get(index).distanceSquared(position.x, position.y, position.z) < .30) index++;
        if (index == samples.size() - 1 && samples.get(index).distanceSquared(position.x, position.y, position.z) < .40) {
            movement.stop(forceSneak);
            if (loop && samples.getFirst().distanceSquared(position.x, position.y, position.z) < 4) { index = 0; return Result.ACTIVE; }
            return Result.FINISHED;
        }
        var sample = samples.get(index);
        if (sample.distanceSquared(position.x, position.y, position.z) > 64) { movement.stop(forceSneak); return Result.TOO_FAR; }
        var target = samples.get(Math.min(samples.size() - 1, index + 8));
        var current = new MovementRoute.Sample(position.x, position.y, position.z, mc.player.getYaw(), mc.player.getPitch(),
                false, false, false, false, false, false, false, mc.player.isOnGround(), mc.player.horizontalCollision);
        var velocity = mc.player.getVelocity();
        double[] prediction = route.model().predict(MovementRoute.features(current, target, velocity.x, velocity.z));
        float yaw = sample.yaw() + (float) prediction[4] * 5f;
        float pitch = sample.pitch() + (float) prediction[5] * 3f;
        PveMovement.turn(yaw, pitch, 15f);
        double angle = Math.toRadians(mc.player.getYaw());
        double dx = target.x() - position.x, dz = target.z() - position.z;
        double length = Math.max(.001, Math.hypot(dx, dz));
        double correctiveForward = (-dx * Math.sin(angle) + dz * Math.cos(angle)) / length;
        double correctiveLeft = (dx * Math.cos(angle) + dz * Math.sin(angle)) / length;
        double forward = prediction[0] * .7 + correctiveForward * .7;
        double strafe = prediction[1] * .7 + correctiveLeft * .7;
        boolean jump = prediction[2] > .2 || sample.jump() || target.y() > position.y + .6;
        boolean sneak = forceSneak || prediction[3] > .2 || sample.sneak();
        if (!WalkingNavigator.safeStep(dx / length * .5, dz / length * .5, jump)) {
            movement.stop(sneak);
            return ++blocked > 40 ? Result.BLOCKED : Result.ACTIVE;
        }
        if (mc.player.horizontalCollision) blocked++; else blocked = 0;
        if (blocked > 120) { movement.stop(sneak); return Result.BLOCKED; }
        movement.command(forward > .25, forward < -.25, strafe > .35, strafe < -.35, jump, sneak, sample.sprint() && !sneak);
        return Result.ACTIVE;
    }
}
