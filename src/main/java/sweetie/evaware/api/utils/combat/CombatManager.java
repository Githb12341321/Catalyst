package sweetie.evaware.api.utils.combat;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.player.PlayerUtil;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.rotation.rotations.FunTimeRotation;
import sweetie.evaware.client.features.modules.combat.AuraModule;
import sweetie.evaware.client.features.modules.combat.CriticalsModule;
import sweetie.evaware.client.features.modules.movement.AirStuckModule;
import sweetie.evaware.client.features.modules.movement.SprintModule;

@Getter
@Accessors(fluent = true, chain = true)
public class CombatManager implements QuickImports {
    private final ClickScheduler clickScheduler = new ClickScheduler();
    private final SprintManager sprintManager = new SprintManager(SprintManager.SprintType.LEGIT);
    private final ShieldBreakManager shieldBreakManager = new ShieldBreakManager();

    public CombatManager() {
        // Priority 0 runs after SprintModule (priority 1) so combat crit reset overrides auto-sprint.
        SprintEvent.getInstance().subscribe(new Listener<>(0, event -> {
            updateSprintType();
            sprintManager.legitSprint(event, shouldResetSprint());
        }));
    }

    @Getter @Setter
    private CombatExecutor.CombatConfigurable configurable;

    private void updateSprintType() {
        sprintManager.sprintType = switch (SprintModule.getInstance().mode.getValue()) {
            case "Packet" -> SprintManager.SprintType.PACKET;
            case "Legit" -> SprintManager.SprintType.LEGIT;
            default -> SprintManager.SprintType.NONE;
        };
    }

    public boolean shouldResetSprint() {
        if (mc.player == null) return false;
        if (AirStuckModule.getInstance().shouldStopSprint()) return true;
        if (CriticalsModule.getInstance().canCritHit()) return true;
        if (configurable == null) return false;
        AuraModule aura = AuraModule.getInstance();
        if (!aura.isEnabled() || aura.target == null) return false;
        if ((!configurable.onlyCrits && !aura.getAimMode().is("Spooky Time"))
                || mc.player.isOnGround() || shouldCancelCrit()) return false;

        if (mc.player.getEyePos().distanceTo(RotationUtil.getSpot(aura.target)) > configurable.distance + 0.65f) {
            return false;
        }

        return clickScheduler.isOneTickBeforeAttack()
                && (mc.player.fallDistance > 0.0f || mc.player.getVelocity().y <= 0.09);
    }

    public void handleAttack() {
        updateSprintType();

        FunTimeRotation.updateAttackState(canAttack());

        if (canAttack()) {
            if (isRaytraceFailed(getRaytraceEntity())) return;

            if (mc.player.isBlocking() && configurable.alwaysShield) {
                mc.interactionManager.stopUsingItem(mc.player);
            }

            boolean forceAirCrit = AirStuckModule.getInstance().shouldStopSprint()
                    || CriticalsModule.getInstance().canCritHit();
            if (forceAirCrit) {
                mc.player.setSprinting(false);
            } else {
                sprintManager.packetSprint(false);
            }
            mc.interactionManager.attackEntity(mc.player, configurable.target);
            mc.player.swingHand(Hand.MAIN_HAND);
            if (!forceAirCrit) {
                sprintManager.packetSprint(true);
            }
            AuraModule aura = AuraModule.getInstance();
            long delay = aura.isEnabled() && aura.getAimMode().is("Spooky Time")
                    ? java.util.concurrent.ThreadLocalRandom.current().nextLong(500L, 576L) : 500L;
            clickScheduler.recalculate(delay);

            FunTimeRotation.attackCount++;
        }
    }

    public boolean canAttack() {
        if (isCooldownNotComplete()) return false;
        if (configurable.noAttackIfEat && PlayerUtil.isEating()) return false;

        if (configurable.shieldBreak && configurable.target instanceof PlayerEntity player && shieldBreakManager.shouldBreakShield(player)) {
            return true;
        }

        if (!mc.options.jumpKey.isPressed() && mc.player.isOnGround() && configurable.onlyCrits && configurable.smartCrits)
            return true;

        if (!mc.options.jumpKey.isPressed() && PlayerUtil.isAboveWater())
            return true;

        if (!configurable.onlyCrits) {
            return true;
        }

        if (!shouldDoHit()) {
            return false;
        }

        // Wait 1 tick for STOP_SPRINTING to be sent if still sprinting at tick head in Legit mode.
        if (!mc.player.isOnGround() && !shouldCancelCrit()
                && !AirStuckModule.getInstance().isEnabled()
                && sprintManager.sprintType == SprintManager.SprintType.LEGIT
                && mc.player.isSprinting()) {
            return false;
        }

        return true;
    }

    private boolean isRaytraceFailed(Entity targetEntity) {
        return configurable.raytrace && targetEntity != configurable.target && !mc.player.isGliding();
    }

    private boolean isCooldownNotComplete() {
        return !clickScheduler.isCooldownComplete();
    }

    public boolean shouldCancelCrit() {
        return mc.player.hasStatusEffect(StatusEffects.BLINDNESS) ||
                mc.player.hasStatusEffect(StatusEffects.LEVITATION) ||
                mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING) ||
                PlayerUtil.isInWeb() ||
                mc.player.isInLava() ||
                mc.player.isClimbing() ||
                mc.player.isRiding() ||
                mc.player.hasVehicle() ||
                mc.player.isSubmergedInWater() ||
                mc.player.hasNoGravity() ||
                mc.player.getAbilities().flying;
    }

    private boolean shouldDoHit() {
        return (!mc.player.isOnGround() && mc.player.fallDistance > 0.0f)
                || CriticalsModule.getInstance().canCritHit()
                || AirStuckModule.getInstance().canAirCrit()
                || shouldCancelCrit();
    }

    private Entity getRaytraceEntity() {
        EntityHitResult entityHitResult = RaytracingUtil.raytraceEntity(
                configurable.distance,
                configurable.rotation,
                configurable.ignoreWalls
        );

        if (entityHitResult != null) {
            return entityHitResult.getEntity();
        }

        return null;
    }
}
