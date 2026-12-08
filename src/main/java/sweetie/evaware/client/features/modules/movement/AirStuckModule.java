package sweetie.evaware.client.features.modules.movement;

import lombok.Getter;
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
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.client.features.modules.combat.CriticalsModule;

@ModuleRegister(name = "Air Stuck", category = Category.MOVEMENT)
public class AirStuckModule extends Module {
    @Getter private static final AirStuckModule instance = new AirStuckModule();

    public final ModeSetting mode = new ModeSetting("Mode").value("BravoHvH").values("BravoHvH", "Packet");
    public final BooleanSetting airCrits = new BooleanSetting("Air crits").value(true);
    private final BooleanSetting allowRotate = new BooleanSetting("Allow rotate").value(true)
            .setVisible(() -> mode.is("BravoHvH"));

    @Getter private double anchorX;
    @Getter private double anchorY;
    @Getter private double anchorZ;
    private boolean hasAnchor;

    public AirStuckModule() {
        addSettings(mode, airCrits, allowRotate);
    }

    public boolean canAirCrit() {
        return isEnabled() && airCrits.getValue() && mc.player != null && !mc.player.isOnGround() && !CriticalsModule.isCritBlocked();
    }

    @Override
    public void onEnable() {
        if (mc.player != null) {
            anchorX = mc.player.getX();
            anchorY = mc.player.getY();
            anchorZ = mc.player.getZ();
            hasAnchor = true;
            mc.player.setVelocity(0.0, 0.0, 0.0);
        } else {
            hasAnchor = false;
        }
    }

    @Override
    public void onDisable() {
        hasAnchor = false;
    }

    @Override
    public void onEvent() {
        EventListener moveEvent = MoveEvent.getInstance().subscribe(new Listener<>(event -> {
            event.set(Vec3d.ZERO);
            MoveEvent.getInstance().setCancel(true);
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || mc.world == null) {
                toggle();
                return;
            }
            if (!hasAnchor) {
                anchorX = mc.player.getX();
                anchorY = mc.player.getY();
                anchorZ = mc.player.getZ();
                hasAnchor = true;
            }

            mc.player.setVelocity(0.0, 0.0, 0.0);
            mc.player.setPosition(anchorX, anchorY, anchorZ);

            if (airCrits.getValue() && !mc.player.isOnGround()) {
                mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.08);
            }
        }));

        EventListener motionEvent = MotionEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null) return;
            mc.player.setVelocity(0.0, 0.0, 0.0);

            if (mode.is("Packet")) {
                MotionEvent.getInstance().setCancel(true);
            } else {
                mc.player.setPosition(anchorX, anchorY, anchorZ);
                event.x(anchorX);
                event.y(anchorY);
                event.z(anchorZ);
            }
        }));

        EventListener packetEvent = PacketEvent.getInstance().subscribe(new Listener<>(0, event -> {
            if (mc.player == null || mc.world == null) return;

            if (event.isReceive() && event.packet() instanceof PlayerPositionLookS2CPacket s2c) {
                var pos = s2c.change().position();
                anchorX = s2c.relatives().contains(PositionFlag.X) ? anchorX + pos.x : pos.x;
                anchorY = s2c.relatives().contains(PositionFlag.Y) ? anchorY + pos.y : pos.y;
                anchorZ = s2c.relatives().contains(PositionFlag.Z) ? anchorZ + pos.z : pos.z;
                return;
            }

            if (!event.isSend()) return;

            if (mode.is("Packet")) {
                if (event.packet() instanceof PlayerMoveC2SPacket) {
                    PacketEvent.getInstance().setCancel(true);
                }
                return;
            }

            // BravoHvH mode: freeze world position while preserving rotations and micro-fall crits on attack.
            if (event.packet() instanceof PlayerMoveC2SPacket movePacket) {
                PacketEvent.getInstance().setCancel(true);
                if (allowRotate.getValue() && movePacket.changesLook()) {
                    float yaw = movePacket.getYaw(mc.player.getYaw());
                    float pitch = movePacket.getPitch(mc.player.getPitch());
                    NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, mc.player.isOnGround(), false));
                }
            } else if (event.packet() instanceof PlayerInteractEntityC2SPacket interactPacket
                    && CriticalsModule.isAttackPacket(interactPacket)
                    && airCrits.getValue()
                    && !mc.player.isOnGround()
                    && !CriticalsModule.getInstance().isEnabled()
                    && !CriticalsModule.isCritBlocked()) {
                Rotation rot = RotationManager.getInstance().getRotation();
                CriticalsModule.sendMicroFall(anchorX, anchorY, anchorZ, rot.getYaw(), rot.getPitch());
                mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.08);
            }
        }));

        addEvents(moveEvent, updateEvent, motionEvent, packetEvent);
    }
}
