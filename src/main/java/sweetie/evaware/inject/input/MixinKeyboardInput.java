package sweetie.evaware.inject.input;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.system.backend.SharedClass;
import sweetie.evaware.api.utils.combat.CombatManager;
import sweetie.evaware.api.utils.combat.SprintManager;
import sweetie.evaware.api.utils.player.DirectionalInput;
import sweetie.evaware.api.utils.player.MoveUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.api.utils.rotation.manager.RotationPlan;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.features.modules.movement.SprintModule;

@Mixin(KeyboardInput.class)
public class MixinKeyboardInput extends MixinInput {
    @ModifyExpressionValue(method = "tick", at = @At(value = "NEW", target = "(ZZZZZZZ)Lnet/minecraft/util/PlayerInput;"))
    private PlayerInput onTick(PlayerInput original) {
        MovementInputEvent.MovementInputEventData movementInputEvent = new MovementInputEvent.MovementInputEventData(original, original.jump(), original.sneak(), new DirectionalInput(original));
        MovementInputEvent.getInstance().call(movementInputEvent);

        DirectionalInput untransformedDirectionalInput = movementInputEvent.getDirectionalInput();
        DirectionalInput directionalInput = transformDirection(untransformedDirectionalInput);

        SprintEvent.SprintEventData sprintEvent = new SprintEvent.SprintEventData(directionalInput);
        SprintEvent.getInstance().call(sprintEvent);

        boolean sprint = sprintEvent.isOverrideSprint() || SprintModule.getInstance().isEnabled() ? sprintEvent.isSprint() : original.sprint();
        CombatManager combatManager = AuraModule.getInstance().combatExecutor.combatManager();
        // Vanilla 1.21.11 stops sprinting only when forward movement drops; tap W cleanly so PlayerInputC2SPacket & STOP_SPRINTING match GrimAC.
        if (combatManager.shouldResetSprint() && combatManager.sprintManager().sprintType == SprintManager.SprintType.LEGIT) {
            directionalInput = new DirectionalInput(false, directionalInput.isBackwards(), directionalInput.isLeft(), directionalInput.isRight());
            sprint = false;
        }

        this.untransformed = new PlayerInput(
                untransformedDirectionalInput.isForwards(),
                untransformedDirectionalInput.isBackwards(),
                untransformedDirectionalInput.isLeft(),
                untransformedDirectionalInput.isRight(),
                original.jump(),
                original.sneak(),
                sprint
        );

        return new PlayerInput(
                directionalInput.isForwards(),
                directionalInput.isBackwards(),
                directionalInput.isLeft(),
                directionalInput.isRight(),
                movementInputEvent.isJump(),
                movementInputEvent.isSneak(),
                sprint
        );
    }

    @Unique
    private DirectionalInput transformDirection(DirectionalInput input) {
        ClientPlayerEntity player = SharedClass.player();
        RotationManager rotationManager = RotationManager.getInstance();
        Rotation rotation = rotationManager.getCurrentRotation();
        RotationPlan rotationPlan = rotationManager.getCurrentRotationPlan();

        if (rotationPlan == null || rotation == null || player == null || !rotationPlan.moveCorrection()) {
            return input;
        }

        float z = KeyboardInput.getMovementMultiplier(input.isForwards(), input.isBackwards());
        float x = KeyboardInput.getMovementMultiplier(input.isLeft(), input.isRight());

        if (z == 0f && x == 0f) {
            return input;
        }

        float yaw = rotation.getYaw();
        float direction = player.getYaw();

        AuraModule auraModule = AuraModule.getInstance();
        if (!rotationPlan.freeMoveCorrection() && rotationPlan.provider() instanceof AuraModule && auraModule.isTargetingMoveFix() && z == 1f && x == 0f) {
            Vec3d position = auraModule.target != null ? auraModule.target.getEntityPos() : null;
            if (position == null) {
                return input;
            }
            double angleToTarget = MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(position.z - player.getZ(), position.x - player.getX())) - 90.0);
            return closestDirectionalInput(yaw, angleToTarget);
        }

        // Convert camera-relative movement vector to the closest discrete WASD input along server yaw.
        double desiredWorldAngle = MathHelper.wrapDegrees(Math.toDegrees(MoveUtil.direction(direction, z, x)));
        return closestDirectionalInput(yaw, desiredWorldAngle);
    }

    @Unique
    private static DirectionalInput closestDirectionalInput(float yaw, double desiredAngleDeg) {
        float bestForward = 0F;
        float bestStrafe = 0F;
        double minDifference = Double.MAX_VALUE;

        for (float forward = -1F; forward <= 1F; forward += 1F) {
            for (float strafe = -1F; strafe <= 1F; strafe += 1F) {
                if (forward == 0F && strafe == 0F) {
                    continue;
                }

                double moveAngle = MathHelper.wrapDegrees(Math.toDegrees(MoveUtil.direction(yaw, forward, strafe)));
                double difference = Math.abs(MathHelper.wrapDegrees(desiredAngleDeg - moveAngle));

                if (difference < minDifference) {
                    minDifference = difference;
                    bestForward = forward;
                    bestStrafe = strafe;
                }
            }
        }
        return new DirectionalInput(bestForward, bestStrafe);
    }
}
