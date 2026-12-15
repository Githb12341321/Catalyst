package sweetie.evaware.api.utils.pve;

import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.system.interfaces.QuickImports;

/** Movement is applied to an input event; it never leaves physical keys held down. */
public final class PveMovement implements QuickImports {
    private static Module owner;
    private final Module module;
    private boolean forward, back, left, right, jump, sneak, sprint, active;
    public PveMovement(Module module) { this.module = module; }
    public boolean claim() {
        if (owner != null && owner != module && owner.isEnabled()) return false;
        owner = module;
        return true;
    }
    public void clear() { active = false; }
    public void release() { clear(); if (owner == module) owner = null; }
    public void stop(boolean sneak) { command(false, false, false, false, false, sneak, false); }
    public void command(boolean forward, boolean back, boolean left, boolean right, boolean jump, boolean sneak, boolean sprint) {
        this.forward = forward; this.back = back; this.left = left; this.right = right;
        this.jump = jump; this.sneak = sneak; this.sprint = sprint; active = true;
    }
    public void input(MovementInputEvent.MovementInputEventData event) {
        if (!active || owner != module || mc.player == null || mc.currentScreen != null) return;
        var direction = event.getDirectionalInput();
        direction.setForwards(forward); direction.setBackwards(back); direction.setLeft(left); direction.setRight(right);
        event.setJump(jump); event.setSneak(sneak);
    }
    public void sprint(SprintEvent.SprintEventData event) {
        if (active && owner == module && mc.currentScreen == null) { event.setSprint(sprint); event.setOverrideSprint(true); }
    }
    public static void look(Vec3d point, float maxTurn) {
        Vec3d delta = point.subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        turn(yaw, pitch, maxTurn);
    }
    public static void turn(float yaw, float pitch, float maxTurn) {
        float delta = (float) MovementRoute.wrap(yaw - mc.player.getYaw());
        mc.player.setYaw(mc.player.getYaw() + Math.max(-maxTurn, Math.min(maxTurn, delta)));
        mc.player.setPitch(Math.max(-90, Math.min(90, mc.player.getPitch() + Math.max(-maxTurn, Math.min(maxTurn, pitch - mc.player.getPitch())))));
    }
}
