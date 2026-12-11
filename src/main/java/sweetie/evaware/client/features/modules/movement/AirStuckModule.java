package sweetie.evaware.client.features.modules.movement;

import lombok.Getter;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.PacketEvent;
import sweetie.evaware.api.event.events.player.move.MotionEvent;
import sweetie.evaware.api.event.events.player.move.MoveEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.other.NetworkUtil;
import sweetie.evaware.api.utils.other.SlownessManager;
import sweetie.evaware.api.utils.player.InventoryUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.client.features.modules.combat.CriticalsModule;
import sweetie.evaware.client.features.modules.player.ElytraSwapModule;

@ModuleRegister(name = "Air Stuck", category = Category.MOVEMENT)
public class AirStuckModule extends Module {
    @Getter private static final AirStuckModule instance = new AirStuckModule();

    public final ModeSetting mode = new ModeSetting("Mode").value("BravoHvH").values("BravoHvH", "Grim", "Packet");
    public final BooleanSetting airCrits = new BooleanSetting("Air crits").value(true);
    private final BooleanSetting allowRotate = new BooleanSetting("Allow rotate").value(true)
            .setVisible(() -> mode.is("BravoHvH"));
    private final BooleanSetting alwaysHover = new BooleanSetting("Always hover").value(true)
            .setVisible(() -> mode.is("BravoHvH"));
    private final BooleanSetting alwaysCrits = new BooleanSetting("Always crits").value(true)
            .setVisible(() -> mode.is("BravoHvH"));
    private final SliderSetting bravoReach = new SliderSetting("Attack range").value(3.0f)
            .range(3.0f, 6.0f).step(0.1f)
            .setVisible(() -> mode.is("BravoHvH"));
    private final BooleanSetting swapChestplate = new BooleanSetting("Swap chestplate").value(false);
    private final ModeSetting swapMode = new ModeSetting("Swap mode").value("Elytra -> Chest").values("Elytra -> Chest", "Always")
            .setVisible(swapChestplate::getValue);
    private final BooleanSetting autoGlide = new BooleanSetting("Auto glide").value(true)
            .setVisible(swapChestplate::getValue);

    @Getter private double anchorX;
    @Getter private double anchorY;
    @Getter private double anchorZ;
    @Getter private boolean locked;
    // Grim BadPacketsE allows 19 flying packets without a position; BadPacketsV
    // skips its "too short move" check on the 19th. One legal movement tick at
    // that boundary resets both without ever sending a frozen anchor position.
    private static final int GRIM_POSITION_INTERVAL = 19;

    private Vec3d savedVelocity = Vec3d.ZERO;
    private double savedFallDistance;
    private int waitTicks;
    private int jitterSign = 1;
    private boolean swappedOnLock = false;
    private boolean swappedFromElytra = false;

    private int grimNoPositionTicks;
    private boolean grimPulse;
    private boolean grimPulseSent;
    private boolean grimLastLookValid;
    private float grimLastYaw;
    private float grimLastPitch;

    public AirStuckModule() {
        addSettings(mode, airCrits, allowRotate, alwaysHover, alwaysCrits, bravoReach,
                swapChestplate, swapMode, autoGlide);
    }

    public boolean isBravoHvHActive() {
        return isEnabled() && mode.is("BravoHvH");
    }

    public float getBravoAttackRange() {
        return bravoReach.getValue();
    }

    public boolean canAirCrit() {
        if (!isEnabled() || !locked || mc.player == null || !airCrits.getValue()
                || CriticalsModule.isCritBlocked()) {
            return false;
        }
        if (mode.is("BravoHvH") && alwaysCrits.getValue()) {
            return true;
        }
        return !mc.player.isOnGround() && savedFallDistance > 0.0;
    }

    public boolean shouldStopSprint() {
        if (!isEnabled() || !locked || mc.player == null || !airCrits.getValue()) {
            return false;
        }
        if (mode.is("BravoHvH") && alwaysCrits.getValue()) {
            return true;
        }
        return !mc.player.isOnGround();
    }

    @Override
    public void onEnable() {
        locked = false;
        waitTicks = 0;
        swappedOnLock = false;
        swappedFromElytra = false;
        if (mc.player != null) {
            if (shouldLockNow()) {
                lockNow();
            }
        }
    }

    @Override
    public void onDisable() {
        if (locked && mc.player != null) {
            if (mode.is("Grim") && grimPulse && grimPulseSent) {
                // Disabled during the reminder tick after the real position was sent:
                // the server is already at the pulse position, so do not rewind.
                anchorX = mc.player.getX();
                anchorY = mc.player.getY();
                anchorZ = mc.player.getZ();
                savedVelocity = mc.player.getVelocity();
                savedFallDistance = mc.player.fallDistance;
            }
            // Restore exact pre-freeze velocity and position so Grim's PredictionEngine resumes 1:1 with zero Simulation setback.
            mc.player.setPosition(anchorX, anchorY, anchorZ);
            mc.player.setVelocity(savedVelocity);
            mc.player.fallDistance = savedFallDistance;
        }
        locked = false;
        waitTicks = 0;
        grimNoPositionTicks = 0;
        grimPulse = false;
        grimPulseSent = false;
        grimLastLookValid = false;

        if (swappedOnLock && swapChestplate.getValue() && mc.player != null) {
            boolean wasElytra = swappedFromElytra;
            swappedOnLock = false;
            swappedFromElytra = false;
            Runnable swapBack = () -> {
                if (mc.player == null) return;
                if (wasElytra) {
                    if (!InventoryUtil.hasElytraEquipped() && ElytraSwapModule.getInstance().findElytraSlot() != -1) {
                        ElytraSwapModule.getInstance().swapChestplate();
                    }
                    if (autoGlide.getValue() && InventoryUtil.hasElytraEquipped() && !mc.player.isOnGround() && !mc.player.isGliding()) {
                        mc.player.startGliding();
                        NetworkUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
                    }
                } else if (InventoryUtil.hasElytraEquipped() && ElytraSwapModule.getInstance().findChestplateSlot() != -1) {
                    ElytraSwapModule.getInstance().swapChestplate();
                }
            };
            if (SlownessManager.isEnabled()) {
                SlownessManager.applySlowness(10, swapBack);
            } else {
                swapBack.run();
            }
        }
        swappedOnLock = false;
        swappedFromElytra = false;
    }

    private boolean shouldLockNow() {
        if (mc.player == null) return false;
        if (mode.is("BravoHvH") && alwaysHover.getValue()) return true;
        if (!airCrits.getValue() || mc.player.isOnGround()) return true;
        // If toggled mid-jump while still ascending, wait until natural fallDistance > 0 so server registers crits without illegal Y packets.
        return (mc.player.fallDistance > 0.0 && mc.player.getVelocity().y < 0.0) || waitTicks >= 12;
    }

    private void lockNow() {
        if (mc.player == null) return;
        anchorX = mc.player.getX();
        anchorY = mc.player.getY();
        anchorZ = mc.player.getZ();
        savedVelocity = mc.player.getVelocity();
        savedFallDistance = mc.player.fallDistance;
        // The lock tick itself emits one flying packet from the motion hook.
        grimNoPositionTicks = 1;
        grimPulse = false;
        grimPulseSent = false;
        grimLastLookValid = false;
        locked = true;

        mc.player.setVelocity(0.0, 0.0, 0.0);
        if (airCrits.getValue() && !mc.player.isOnGround()) {
            stopSprintBothSides();
        }
        performEnableSwap();
    }

    private void performEnableSwap() {
        if (!swapChestplate.getValue() || mc.player == null || mc.currentScreen != null) return;
        boolean hasElytra = InventoryUtil.hasElytraEquipped();
        if (swapMode.is("Elytra -> Chest")) {
            if (hasElytra && ElytraSwapModule.getInstance().findChestplateSlot() != -1) {
                ElytraSwapModule.getInstance().swapChestplate();
                swappedOnLock = true;
                swappedFromElytra = true;
            }
        } else if (ElytraSwapModule.getInstance().slots() != -1) {
            ElytraSwapModule.getInstance().swapChestplate();
            swappedOnLock = true;
            swappedFromElytra = hasElytra;
        }
    }

    private void stopSprintBothSides() {
        if (mc.player == null) return;
        mc.player.setSprinting(false);
        if (mc.player.lastSprinting) {
            mc.player.lastSprinting = false;
            NetworkUtil.sendSilentPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }
    }

    /**
     * BravoHvH crit seed. In air one micro-fall is enough; on the ground a tiny
     * up/down pair gives the server a legal falling tick before the attack lands.
     */
    private void sendBravoCritPacket() {
        if (mc.player == null) return;
        Rotation rot = RotationManager.getInstance().getRotation();
        float yaw = rot.getYaw();
        float pitch = Math.max(-90f, Math.min(90f, rot.getPitch()));

        if (!mc.player.isOnGround()) {
            CriticalsModule.sendMicroFall(anchorX, anchorY, anchorZ, yaw, pitch);
        } else {
            NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(
                    anchorX, anchorY + 0.0625, anchorZ, yaw, pitch, false, false));
            NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(
                    anchorX, anchorY, anchorZ, yaw, pitch, false, false));
        }
        mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.08);
    }

    /**
     * Exactly one flying packet per frozen tick. Rotation is only resent when it
     * actually changes, otherwise an on-ground-only packet keeps Grim's Post and
     * BadPacketsE state machine advancing without touching position prediction.
     */
    private void sendGrimFrozenPacket() {
        if (mc.player == null) return;

        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        if (RotationManager.getInstance().getCurrentRotationPlan() != null) {
            Rotation rot = RotationManager.getInstance().getRotation();
            yaw = rot.getYaw();
            pitch = rot.getPitch();
        }
        pitch = Math.max(-90f, Math.min(90f, pitch));

        boolean lookChanged = !grimLastLookValid
                || Float.compare(yaw, grimLastYaw) != 0
                || Float.compare(pitch, grimLastPitch) != 0;

        if (lookChanged) {
            NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                    yaw, pitch, mc.player.isOnGround(), mc.player.horizontalCollision));
            grimLastYaw = yaw;
            grimLastPitch = pitch;
            grimLastLookValid = true;
        } else {
            NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.OnGroundOnly(
                    mc.player.isOnGround(), mc.player.horizontalCollision));
        }
    }

    @Override
    public void onEvent() {
        EventListener moveEvent = MoveEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!locked || grimPulse) return;
            event.set(Vec3d.ZERO);
            MoveEvent.getInstance().setCancel(true);
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || mc.world == null) {
                toggle();
                return;
            }
            if (!locked) {
                waitTicks++;
                if (shouldLockNow()) {
                    lockNow();
                }
                return;
            }

            if (mode.is("Grim")) {
                if (grimPulse) {
                    // The previous tick was a real movement tick. Re-anchor where it ended.
                    anchorX = mc.player.getX();
                    anchorY = mc.player.getY();
                    anchorZ = mc.player.getZ();
                    savedVelocity = mc.player.getVelocity();
                    savedFallDistance = mc.player.fallDistance;
                    grimPulse = false;
                    grimPulseSent = false;
                    grimLastLookValid = false;
                } else if (grimNoPositionTicks >= GRIM_POSITION_INTERVAL) {
                    // BadPacketsE needs a position every 19 flying packets. Spend one
                    // legitimate movement tick instead of reporting a frozen anchor.
                    grimPulse = true;
                    grimNoPositionTicks = 0;
                    mc.player.setVelocity(savedVelocity);
                    if (airCrits.getValue() && !mc.player.isOnGround()) {
                        stopSprintBothSides();
                    }
                    return;
                }
            }

            mc.player.setVelocity(0.0, 0.0, 0.0);
            mc.player.setPosition(anchorX, anchorY, anchorZ);

            if (airCrits.getValue() && !mc.player.isOnGround()) {
                mc.player.fallDistance = Math.max(savedFallDistance, 0.08);
                stopSprintBothSides();
            }

            if (mode.is("Grim")) {
                grimNoPositionTicks++;
            }
        }));

        EventListener motionEvent = MotionEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || !locked) return;

            if (grimPulse) {
                // Force a genuine position packet for the reminder tick. 0.001 is above
                // vanilla's 0.0002 report threshold and far below Grim's 0.03 tolerance.
                mc.player.setPosition(mc.player.getX(), mc.player.getY() + 0.001, mc.player.getZ());
                return;
            }

            mc.player.setVelocity(0.0, 0.0, 0.0);
            mc.player.setPosition(anchorX, anchorY, anchorZ);

            // Grim only runs its prediction engine when a position arrives. Take over the
            // packet stream and emit one look/on-ground packet per tick, so Post stays
            // cleared and BadPacketsE sees the reminder pulse below. Legacy modes cancel.
            MotionEvent.getInstance().setCancel(true);
            if (mode.is("Grim")) {
                sendGrimFrozenPacket();
            }
        }));

        EventListener packetEvent = PacketEvent.getInstance().subscribe(new Listener<>(0, event -> {
            if (mc.player == null || mc.world == null || !locked) return;

            if (event.isReceive() && event.packet() instanceof PlayerPositionLookS2CPacket s2c) {
                var pos = s2c.change().position();
                anchorX = s2c.relatives().contains(PositionFlag.X) ? anchorX + pos.x : pos.x;
                anchorY = s2c.relatives().contains(PositionFlag.Y) ? anchorY + pos.y : pos.y;
                anchorZ = s2c.relatives().contains(PositionFlag.Z) ? anchorZ + pos.z : pos.z;
                savedVelocity = Vec3d.ZERO;
                savedFallDistance = 0.0;
                return;
            }

            if (!event.isSend()) return;

            if (event.packet() instanceof PlayerMoveC2SPacket move) {
                if (mode.is("Grim") && grimPulse) {
                    // Reminder tick: the task here is to deliver one real position.
                    if (move.changesPosition()) {
                        grimPulseSent = true;
                    }
                    return;
                }

                PacketEvent.getInstance().setCancel(true);
                return;
            }

            // Cancel Pong transactions & TickEnd while frozen to bypass Grim BadPacketsR and NegativeTimer after unfreezing.
            if (event.packet() instanceof CommonPongC2SPacket || event.packet() instanceof ClientTickEndC2SPacket) {
                PacketEvent.getInstance().setCancel(true);
                return;
            }

            if (mode.is("BravoHvH")
                    && event.packet() instanceof PlayerInteractEntityC2SPacket interactPacket
                    && CriticalsModule.isAttackPacket(interactPacket)) {
                boolean forceCrit = airCrits.getValue()
                        && (alwaysCrits.getValue() || !mc.player.isOnGround());
                if (forceCrit) {
                    stopSprintBothSides();
                    mc.player.fallDistance = Math.max(savedFallDistance, 0.08);

                    boolean criticalsWillSend = CriticalsModule.getInstance().isEnabled()
                            && CriticalsModule.getInstance().canCritHit();
                    if (alwaysCrits.getValue() && !criticalsWillSend) {
                        sendBravoCritPacket();
                    }
                }
                if (allowRotate.getValue()) {
                    Rotation rot = RotationManager.getInstance().getRotation();
                    jitterSign = -jitterSign;
                    float jitter = jitterSign * 0.003f;
                    NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                            rot.getYaw() + jitter,
                            Math.max(-90f, Math.min(90f, rot.getPitch() + jitter)),
                            mc.player.isOnGround(),
                            mc.player.horizontalCollision
                    ));
                }
            }
        }));

        addEvents(moveEvent, updateEvent, motionEvent, packetEvent);
    }
}
