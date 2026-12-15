package sweetie.evaware.api.utils.rotation.rotations;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.utils.combat.ClickScheduler;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;

public class SpookyTimeRotation extends RotationMode {
    private static final long IDLE_RESET_NS = 160_000_000L;

    private long lastProcessNs;
    private int lastTargetId = -1;
    private float yawVelocity;
    private float pitchVelocity;

    public SpookyTimeRotation(ClickScheduler clickScheduler) {
        super("Spooky Time");
    }

    public void reset() {
        lastProcessNs = 0L;
        lastTargetId = -1;
        yawVelocity = 0f;
        pitchVelocity = 0f;
    }

    @Override
    public Rotation process(Rotation currentRotation, Rotation targetRotation, Vec3d vec3d, Entity entity) {
        long now = System.nanoTime();
        long elapsed = now - lastProcessNs;
        if (lastProcessNs == 0L || elapsed > IDLE_RESET_NS || elapsed < 0L
                || (entity != null && entity.getId() != lastTargetId)) {
            yawVelocity = 0f;
            pitchVelocity = 0f;
            elapsed = 16_666_667L;
        }
        lastProcessNs = now;
        lastTargetId = entity == null ? -1 : entity.getId();

        float dt = MathHelper.clamp(elapsed * 1e-9f, 0.001f, 0.05f);
        float yawDelta = MathHelper.wrapDegrees(targetRotation.getYaw() - currentRotation.getYaw());
        float pitchDelta = MathHelper.clamp(targetRotation.getPitch(), -90f, 90f) - currentRotation.getPitch();

        float targetYawVelocity = MathHelper.clamp(yawDelta * 14f, -520f, 520f);
        float targetPitchVelocity = MathHelper.clamp(pitchDelta * 12f, -340f, 340f);
        float acceleration = 1f - (float) Math.exp(-22f * dt);
        if (yawVelocity * yawDelta < 0f) yawVelocity = 0f;
        if (pitchVelocity * pitchDelta < 0f) pitchVelocity = 0f;
        yawVelocity = MathHelper.lerp(acceleration, yawVelocity, targetYawVelocity);
        pitchVelocity = MathHelper.lerp(acceleration, pitchVelocity, targetPitchVelocity);

        float yawStep = boundedStep(yawVelocity * dt, yawDelta);
        float pitchStep = boundedStep(pitchVelocity * dt, pitchDelta);
        return new Rotation(currentRotation.getYaw() + yawStep,
                MathHelper.clamp(currentRotation.getPitch() + pitchStep, -90f, 90f));
    }

    private float boundedStep(float step, float delta) {
        if (step * delta <= 0f) return 0f;
        return Math.copySign(Math.min(Math.abs(step), Math.abs(delta)), delta);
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
