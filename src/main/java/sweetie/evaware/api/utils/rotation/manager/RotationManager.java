package sweetie.evaware.api.utils.rotation.manager;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.*;
import sweetie.evaware.api.event.events.other.RotationUpdateEvent;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.other.PostRotationMovementInputEvent;
import sweetie.evaware.api.event.events.player.move.VelocityEvent;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.task.TaskPriority;
import sweetie.evaware.api.utils.task.TaskProcessor;

@Getter
@Setter
public class RotationManager implements QuickImports {
    @Getter private final static RotationManager instance = new RotationManager();

    private RotationPlan lastRotationPlan;
    private final TaskProcessor<RotationPlan> rotationPlanRequestProcessor = new TaskProcessor<>();
    private Rotation currentRotation;
    private Rotation previousRotation;
    private Rotation serverRotation = Rotation.DEFAULT;

    public void load() {
        VelocityEvent.getInstance().subscribe(new Listener<>(event -> {
            if (getCurrentRotationPlan() != null && getCurrentRotationPlan().moveCorrection()) {
                event.setVelocity(Entity.movementInputToVelocity(event.getMovementInput(), event.getSpeed(), getRotation().getYaw()));
            }
        }));

        PacketEvent.getInstance().subscribe(new Listener<>(event -> {
            Rotation rotation = null;

            if (event.isSend() && event.packet() instanceof PlayerMoveC2SPacket packet) {
                if (packet.changesLook()) {
                    rotation = new Rotation(packet.getYaw(1f), packet.getPitch(1f));
                }
            } else if (event.isReceive() && event.packet() instanceof PlayerPositionLookS2CPacket packet) {
                float yaw = packet.relatives().contains(PositionFlag.Y_ROT)
                        ? serverRotation.getYaw() + packet.change().yaw()
                        : packet.change().yaw();
                float pitch = packet.relatives().contains(PositionFlag.X_ROT)
                        ? serverRotation.getPitch() + packet.change().pitch()
                        : packet.change().pitch();
                rotation = new Rotation(yaw, MathHelper.clamp(pitch, -90f, 90f));
            }

            if (rotation != null && !PacketEvent.getInstance().isCancel()) {
                serverRotation = rotation;
            }
        }));

        MovementInputEvent.getInstance().subscribe(new Listener<>(event -> {
            PostRotationMovementInputEvent.getInstance().call();
        }));

        GameLoopEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null) return;
            RotationUpdateEvent.getInstance().call();
            update();
        }));
    }

    private void setRotation(Rotation value) {
        previousRotation = (value == null) ? (currentRotation != null ? currentRotation : mc.player != null ? new Rotation(mc.player.getYaw(), mc.player.getPitch()) : Rotation.DEFAULT) : currentRotation;
        currentRotation = value;
    }

    public Rotation getRotation() {
        if (mc.player == null) return Rotation.DEFAULT;
        return currentRotation != null ? currentRotation : RotationUtil.fromVec2f(mc.player.getRotationClient());
    }

    public Rotation getPreviousRotation() {
        if (mc.player == null) return Rotation.DEFAULT;
        return previousRotation != null ? previousRotation : RotationUtil.fromVec2f(mc.player.getRotationClient());
    }

    public RotationPlan getCurrentRotationPlan() {
        return rotationPlanRequestProcessor.fetchActiveTaskValue() != null ? rotationPlanRequestProcessor.fetchActiveTaskValue() : lastRotationPlan;
    }

    public void addRotation(Rotation.VecRotation vecRotation, LivingEntity entity, RotationStrategy configurable, TaskPriority requestPriority, Module provider) {
        addRotation(configurable.createRotationPlan(vecRotation.rotation(), vecRotation.vec(), entity, provider), requestPriority, provider);
    }

    public void addRotation(Rotation rotation, RotationStrategy configurable, TaskPriority requestPriority, Module provider) {
        addRotation(configurable.createRotationPlan(rotation, provider), requestPriority, provider);
    }

    private void addRotation(RotationPlan plan, TaskPriority requestPriority, Module provider) {
        rotationPlanRequestProcessor.addTask(new TaskProcessor.Task<>(plan.ticksUntilReset(), requestPriority.getPriority(), provider, plan));
    }

    public void snapAndReset(Module provider) {
        rotationPlanRequestProcessor.removeTasksFor(provider);
        if (mc.player != null && currentRotation != null && (lastRotationPlan == null || lastRotationPlan.provider() == provider)) {
            snapPlayerToRotation(currentRotation);
            setRotation(null);
            lastRotationPlan = null;
        } else if (lastRotationPlan != null && lastRotationPlan.provider() == provider) {
            lastRotationPlan = null;
        }
    }

    private void snapPlayerToRotation(Rotation rot) {
        if (mc.player == null || rot == null) return;
        float snappedYaw = mc.player.getYaw() + computeAngleDifference(rot.getYaw(), mc.player.getYaw());
        float snappedPitch = MathHelper.clamp(rot.getPitch(), -90f, 90f);
        mc.player.setYaw(snappedYaw);
        mc.player.setPitch(snappedPitch);
        mc.player.lastYaw = snappedYaw;
        mc.player.lastPitch = snappedPitch;
    }

    private void update() {
        RotationPlan activePlan = getCurrentRotationPlan();
        if (activePlan == null) {
            return;
        }

        Rotation playerRotation = RotationUtil.fromVec2f(mc.player.getRotationClient());

        if (rotationPlanRequestProcessor.fetchActiveTaskValue() == null) {
            if (currentRotation != null && activePlan.snapOnStop()) {
                snapPlayerToRotation(currentRotation);
                setRotation(null);
                lastRotationPlan = null;
                return;
            }
            double differenceFromCurrentToPlayer = computeRotationDifference(serverRotation, playerRotation);
            if (differenceFromCurrentToPlayer < activePlan.resetThreshold()) {
                if (currentRotation != null) {
                    snapPlayerToRotation(currentRotation);
                }
                setRotation(null);
                lastRotationPlan = null;
                return;
            }
        }
        Rotation newRotation = activePlan.nextRotation(currentRotation != null ? currentRotation : playerRotation, rotationPlanRequestProcessor.fetchActiveTaskValue() == null).adjustSensitivity();
        setRotation(newRotation);
        
        if (activePlan.clientLook()) {
            snapPlayerToRotation(newRotation);
        }

        lastRotationPlan = activePlan;

        rotationPlanRequestProcessor.tick(1);
    }

    private double computeRotationDifference(Rotation a, Rotation b) {
        return Math.hypot(MathHelper.abs(computeAngleDifference(a.getYaw(), b.getYaw())), MathHelper.abs(computeAngleDifference(a.getPitch(), b.getPitch())));
    }

    private float computeAngleDifference(float a, float b) {
        return MathHelper.wrapDegrees(a - b);
    }
}
