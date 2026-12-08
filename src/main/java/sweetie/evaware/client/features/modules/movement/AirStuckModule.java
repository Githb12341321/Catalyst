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

    public final ModeSetting mode = new ModeSetting("Mode").value("BravoHvH").values("BravoHvH", "Packet");
    public final BooleanSetting airCrits = new BooleanSetting("Air crits").value(true);
    private final BooleanSetting allowRotate = new BooleanSetting("Allow rotate").value(true)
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
    private Vec3d savedVelocity = Vec3d.ZERO;
    private double savedFallDistance;
    private int waitTicks;
    private int jitterSign = 1;
    private boolean swappedOnLock = false;
    private boolean swappedFromElytra = false;

    public AirStuckModule() {
        addSettings(mode, airCrits, allowRotate, swapChestplate, swapMode, autoGlide);
    }

    public boolean canAirCrit() {
        return isEnabled() && locked && airCrits.getValue()
                && mc.player != null && !mc.player.isOnGround()
                && savedFallDistance > 0.0
                && !CriticalsModule.isCritBlocked();
    }

    public boolean shouldStopSprint() {
        return isEnabled() && locked && airCrits.getValue() && mc.player != null && !mc.player.isOnGround();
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
            // Restore exact pre-freeze velocity and position so Grim's PredictionEngine resumes 1:1 with zero Simulation setback.
            mc.player.setPosition(anchorX, anchorY, anchorZ);
            mc.player.setVelocity(savedVelocity);
            mc.player.fallDistance = savedFallDistance;
        }
        locked = false;
        waitTicks = 0;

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

    @Override
    public void onEvent() {
        EventListener moveEvent = MoveEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!locked) return;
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

            mc.player.setVelocity(0.0, 0.0, 0.0);
            mc.player.setPosition(anchorX, anchorY, anchorZ);

            if (airCrits.getValue() && !mc.player.isOnGround()) {
                mc.player.fallDistance = Math.max(savedFallDistance, 0.08);
                stopSprintBothSides();
            }
        }));

        EventListener motionEvent = MotionEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || !locked) return;
            mc.player.setVelocity(0.0, 0.0, 0.0);
            mc.player.setPosition(anchorX, anchorY, anchorZ);
            // Skip vanilla sendMovementPackets so lastSprinting, lastYaw/Pitch, and ticksSinceLastPosition stay synced until unfreeze.
            MotionEvent.getInstance().setCancel(true);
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

            if (event.packet() instanceof PlayerMoveC2SPacket) {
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
                if (airCrits.getValue() && !mc.player.isOnGround()) {
                    stopSprintBothSides();
                    mc.player.fallDistance = Math.max(savedFallDistance, 0.08);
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
