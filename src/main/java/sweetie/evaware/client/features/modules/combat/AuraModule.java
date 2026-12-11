package sweetie.evaware.client.features.modules.combat;

import lombok.Getter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.events.other.RotationUpdateEvent;
import sweetie.evaware.api.event.events.player.world.AttackEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.MultiBooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.combat.CombatExecutor;
import sweetie.evaware.api.utils.combat.TargetManager;
import sweetie.evaware.api.utils.neuro.AIPredictor;
import sweetie.evaware.api.utils.rotation.misc.AuraUtil;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;
import sweetie.evaware.api.utils.rotation.manager.RotationStrategy;
import sweetie.evaware.api.utils.rotation.rotations.*;
import sweetie.evaware.api.utils.task.TaskPriority;
import sweetie.evaware.client.features.modules.combat.elytratarget.ElytraTargetModule;
import sweetie.evaware.client.features.modules.movement.AirStuckModule;

@ModuleRegister(name = "Aura", category = Category.COMBAT)
public class AuraModule extends Module {
    @Getter private static final AuraModule instance = new AuraModule();

    private final AIPredictor predictor = new AIPredictor();
    private final TargetManager targetManager = new TargetManager();
    public final CombatExecutor combatExecutor = new CombatExecutor();
    private final SpookyTimeRotation spookyTimeRotation = new SpookyTimeRotation(combatExecutor.combatManager().clickScheduler());
    private final GrimRotation grimRotation = new GrimRotation();
    private final SlothRotation slothRotation = new SlothRotation();
    private final ShardRotation shardRotation = new ShardRotation();

    // aiming
    @Getter private final ModeSetting aimMode = new ModeSetting("Aim mode").value("Smooth").values(
            "Smooth", "Snap", "HvH",
            "Matrix", "Vulcan",
            "Grim", "Sloth", "Shard", "Neuro", "Spooky Time"
    ).onAction(() -> {
        spookyTimeRotation.reset();
        grimRotation.reset();
        slothRotation.reset();
        shardRotation.reset();
        if (getAimMode().is("Neuro")) {
            if (predictor.isLoaded()) {
                predictor.close();
            }
            loadModel();
        } else {
            predictor.close();
        }
    });

    // targeting and distance
    private final SliderSetting distance = new SliderSetting("Distance").value(3f).range(2.5f, 6f).step(0.1f);
    private final SliderSetting preDistance = new SliderSetting("Pre distance").value(0.3f).range(0f, 3f).step(0.1f);
    private final MultiBooleanSetting targets = new MultiBooleanSetting("Targets").value(
            new BooleanSetting("Players").value(true),
            new BooleanSetting("Mobs").value(true),
            new BooleanSetting("Animals").value(true)
    );

    // options
    public final MultiBooleanSetting options = combatExecutor.options();

    @Getter private final ModeSetting moveFix = new ModeSetting("Move fix").value("Free").values("Free", "Focus", "Target");
    private final BooleanSetting clientLook = new BooleanSetting("Client look").value(false);
    private final BooleanSetting snapOnStop = new BooleanSetting("Snap on stop").value(false)
            .setVisible(() -> aimMode.is("Spooky Time"));

    private boolean isSpookySnapActive() {
        return aimMode.is("Spooky Time") && snapOnStop.getValue();
    }
    private final BooleanSetting elytraOverride = new BooleanSetting("Elytra override").value(false);
    private final SliderSetting elytraDistance = new SliderSetting("Elytra distance").value(4f).range(2.5f, 6f).step(0.1f).setVisible(elytraOverride::getValue);
    private final SliderSetting elytraPreDistance = new SliderSetting("Elytra pre distance").value(16f).range(0f, 32f).step(0.1f).setVisible(elytraOverride::getValue);

    public LivingEntity target;

    public AuraModule() {
        addSettings(aimMode, distance, preDistance, targets, options, moveFix, clientLook, snapOnStop,
                elytraOverride, elytraDistance, elytraPreDistance
        );
    }

    public boolean isFreeMoveFix() {
        return moveFix.is("Free");
    }

    public boolean isTargetingMoveFix() {
        return isEnabled() && moveFix.is("Target");
    }

    public float getPreDistance() {
        return (mc.player.isGliding() && elytraOverride.getValue()) ? elytraPreDistance.getValue() : preDistance.getValue();
    }

    public float getAttackDistance() {
        float base = (mc.player.isGliding() && elytraOverride.getValue())
                ? elytraDistance.getValue()
                : distance.getValue();
        AirStuckModule airStuck = AirStuckModule.getInstance();
        if (airStuck.isBravoHvHActive()) {
            base = Math.max(base, airStuck.getBravoAttackRange());
        }
        return base;
    }

    @Override
    public void onDisable() {
        targetManager.releaseTarget();
        target = null;
        if (isSpookySnapActive()) {
            RotationManager.getInstance().snapAndReset(this);
        }
        spookyTimeRotation.reset();
        grimRotation.reset();
        slothRotation.reset();
        shardRotation.reset();
        predictor.close();
    }

    @Override
    public void onEnable() {
        targetManager.releaseTarget();
        target = null;
        spookyTimeRotation.reset();
        grimRotation.reset();
        slothRotation.reset();
        shardRotation.reset();

        if (aimMode.is("Neuro") && !predictor.isLoaded()) {
            loadModel();
        }
    }

    public void loadModel() {
        try {
            predictor.loadModel("Default");
        } catch (Throwable unavailable) {
            System.err.println("[Offline/Aura] Neuro predictor unavailable: " + unavailable);
            // Light builds omit the CatBoost native/models. Fall back instead of
            // letting the combat tick crash when Neuro was selected.
            if (aimMode.is("Neuro")) {
                aimMode.setValue("Smooth");
            }
        }
    }

    @Override
    public void onEvent() {
        predictor.onEvent();

        EventListener eventUpdate = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            updateEventHandler();
        }));

        EventListener rotationUpdateEvent = RotationUpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            postRotMoveEventHandler();
        }));

        EventListener attackEvent = AttackEvent.getInstance().subscribe(new Listener<>(event -> {
            AuraUtil.onAttack(aimMode.getValue());
        }));

        addEvents(predictor.getEventListeners());
        addEvents(eventUpdate, rotationUpdateEvent, attackEvent);
    }

    private void postRotMoveEventHandler() {
        if (target == null) return;

        Vec3d attackVector = getTargetVector(target);
        Rotation rotation = RotationUtil.fromVec3d(attackVector.subtract(mc.player.getEyePos()));

        rotateToTarget(target, attackVector, rotation);
    }

    private void updateEventHandler() {
        target = updateTarget();

        if (target == null) {
            if (isSpookySnapActive()) {
                RotationManager.getInstance().snapAndReset(this);
            }
            return;
        }

        if (RotationUtil.getSpot(target).distanceTo(mc.player.getEyePos()) > getAttackDistance() + getPreDistance()) {
            targetManager.releaseTarget();
            target = null;
            if (isSpookySnapActive()) {
                RotationManager.getInstance().snapAndReset(this);
            }
            return;
        }

        if (target != null) {
            attackTarget(target);
        }
    }

    private LivingEntity updateTarget() {
        TargetManager.EntityFilter filter = new TargetManager.EntityFilter(targets.getList());
        targetManager.searchTargets(mc.world.getEntities(), getAttackDistance() + getPreDistance());
        targetManager.validateTarget(filter::isValid);
        return targetManager.getCurrentTarget();
    }

    private void attackTarget(LivingEntity target) {
        combatExecutor.combatManager().configurable(
                new CombatExecutor.CombatConfigurable(
                        target,
                        RotationManager.getInstance().getRotation(),
                        getAttackDistance(),
                        options.getList()
                )
        );

        if (aimMode.is("Spooky Time")) {
            if (mc.player.isOnGround() || mc.player.fallDistance <= 0f
                    || mc.player.isSprinting() || combatExecutor.combatManager().shouldCancelCrit()) return;
            EntityHitResult trace = RaytracingUtil.raytraceEntity(
                    getAttackDistance(), RotationManager.getInstance().getRotation(), options.isEnabled("Ignore walls"));
            if (trace == null || trace.getEntity() != target) return;
        }

        Vec3d aimVec = getTargetVector(target);
        if (mc.player.getEyePos().distanceTo(
                RotationUtil.rayCastBox(target, aimVec)
        ) > getAttackDistance()) return;

        if ((aimMode.is("Spooky Time") || aimMode.is("Grim") || aimMode.is("Sloth") || aimMode.is("Shard")) && !mc.player.isGliding()) {
            Rotation activeRot = RotationManager.getInstance().getRotation();
            if (options.isEnabled("Raytrace")) {
                EntityHitResult trace = RaytracingUtil.raytraceEntity(
                        getAttackDistance(),
                        activeRot,
                        options.isEnabled("Ignore walls")
                );
                if (trace == null || trace.getEntity() != target) {
                    return;
                }
            } else {
                Rotation targetRot = RotationUtil.fromVec3d(aimVec.subtract(mc.player.getEyePos()));
                Rotation delta = RotationUtil.calculateDelta(activeRot, targetRot);
                if (Math.abs(delta.getYaw()) > 22f || Math.abs(delta.getPitch()) > 22f) {
                    return;
                }
            }
        }

        combatExecutor.performAttack();
    }

    private void rotateToTarget(LivingEntity target, Vec3d targetVec, Rotation rotation) {
        boolean spookySnap = isSpookySnapActive();
        // Keep Client look as Freelook / Silent Aim in Spooky Time instead of an Aim-Assist camera lock.
        boolean lockClientCamera = !aimMode.is("Spooky Time") && clientLook.getValue();
        boolean isFree = isFreeMoveFix();
        boolean isTargeting = moveFix.is("Target");
        RotationStrategy configurable = new RotationStrategy(getRotationMode(),
                true, isFree)
                .clientLook(lockClientCamera)
                .snapOnStop(spookySnap);

        boolean noHitRule = (!combatExecutor.combatManager().canAttack());

        if (usingElytraTarget() && ElytraTargetModule.getInstance().elytraRotationProcessor.customRotations.getValue()) return;

        if (noHitRule && aimMode.is("Snap")) {
            if (!isTargeting)
                return;
            else rotation = new Rotation(mc.player.getYaw(), mc.player.getPitch());
        }

        RotationManager.getInstance().addRotation(new Rotation.VecRotation(rotation, targetVec), target, configurable, TaskPriority.HIGH, this);
    }

    private RotationMode getRotationMode() {
        return switch (aimMode.getValue()) {
            case "HvH"  -> new InstantRotation();
            case "Spooky Time" -> spookyTimeRotation;
            case "Grim" -> grimRotation;
            case "Sloth" -> slothRotation;
            case "Shard" -> shardRotation;
            case "Holy World" -> new UniversalRotation(MathUtil.randomInRange(125, 155), MathUtil.randomInRange(30, 60), true, true);
            case "Vulcan" -> new UniversalRotation(120, 60, false, false);
            case "Lony Grief" -> new LonyGriefRotation();
            case "Fun Time" -> new FunTimeRotation();
            case "Matrix" -> new MatrixRotation();
            case "Neuro" -> new NeuroRotation(predictor, 70, 10);
            default -> new SmoothRotation();
        };
    }

    private Vec3d getTargetVector(LivingEntity target) {
        if (target == null) {
            return Vec3d.ZERO;
        }

        if (usingElytraTarget()) {
            return ElytraTargetModule.getInstance().elytraRotationProcessor.getAttackPos(target);
        }

        return AuraUtil.getAimpoint(target, aimMode.getValue());
    }

    private boolean usingElytraTarget() {
        return target != null && ElytraTargetModule.getInstance().elytraRotationProcessor.using();
    }
}
