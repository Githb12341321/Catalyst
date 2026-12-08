package sweetie.evaware.client.features.modules.combat;

import lombok.Getter;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.PacketEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.utils.other.NetworkUtil;
import sweetie.evaware.api.utils.player.PlayerUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.client.features.modules.movement.AirStuckModule;

@ModuleRegister(name = "Criticals", category = Category.COMBAT)
public class CriticalsModule extends Module {
    @Getter private static final CriticalsModule instance = new CriticalsModule();

    public final ModeSetting mode = new ModeSetting("Mode").value("Grim").values("Grim", "BravoHvH", "Packet");
    private final BooleanSetting onlyAura = new BooleanSetting("Only aura").value(false);

    private boolean sentCritPacketThisTick = false;

    public CriticalsModule() {
        addSettings(mode, onlyAura);
    }

    public static boolean isSlowFallOrWeb() {
        return mc.player != null
                && (mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING) || PlayerUtil.isInWeb());
    }

    private static boolean isCritImpossible() {
        return mc.player == null
                || mc.player.hasStatusEffect(StatusEffects.BLINDNESS)
                || mc.player.hasStatusEffect(StatusEffects.LEVITATION)
                || mc.player.isInLava()
                || mc.player.isClimbing()
                || mc.player.isRiding()
                || mc.player.hasVehicle()
                || mc.player.isSubmergedInWater()
                || mc.player.getAbilities().flying;
    }

    public boolean canCritHit() {
        if (!isEnabled() || mc.player == null) return false;
        if (!isSlowFallOrWeb() || isCritImpossible()) return false;
        if (onlyAura.getValue() && (!AuraModule.getInstance().isEnabled() || AuraModule.getInstance().target == null)) {
            return false;
        }
        return !mc.player.isOnGround() || PlayerUtil.isInWeb();
    }

    @Override
    public void onDisable() {
        sentCritPacketThisTick = false;
    }

    @Override
    public void onEvent() {
        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            sentCritPacketThisTick = false;
        }));

        // Priority 1 ensures Criticals sends micro-fall packets before AirStuck inspects or cancels movement packets.
        EventListener packetEvent = PacketEvent.getInstance().subscribe(new Listener<>(1, event -> {
            if (!event.isSend() || mc.player == null || mc.world == null) return;

            // Balance Grim Timer when player is stationary (e.g. inside cobweb) so we still send at most 1 movement packet in this tick.
            if (event.packet() instanceof PlayerMoveC2SPacket movePacket) {
                if (sentCritPacketThisTick && mode.is("Grim") && !movePacket.changesPosition() && !movePacket.changesLook()) {
                    sentCritPacketThisTick = false;
                    PacketEvent.getInstance().setCancel(true);
                }
                return;
            }

            if (!(event.packet() instanceof PlayerInteractEntityC2SPacket interactPacket)) return;
            if (!isAttackPacket(interactPacket)) return;
            if (!canCritHit()) return;

            // Ensure server & client are not sprinting, otherwise critical hits are ignored.
            mc.player.setSprinting(false);
            if (mc.player.lastSprinting) {
                mc.player.lastSprinting = false;
                NetworkUtil.sendSilentPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }

            double x = AirStuckModule.getInstance().isEnabled() ? AirStuckModule.getInstance().getAnchorX() : mc.player.getX();
            double y = AirStuckModule.getInstance().isEnabled() ? AirStuckModule.getInstance().getAnchorY() : mc.player.getY();
            double z = AirStuckModule.getInstance().isEnabled() ? AirStuckModule.getInstance().getAnchorZ() : mc.player.getZ();

            switch (mode.getValue()) {
                case "Grim" -> {
                    // Use PositionAndOnGround to avoid Grim AimDuplicateLook on 1.21+ while staying well within 0.001 simulation tolerance.
                    sendGrimMicroFall(x, y, z);
                    mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.001);
                    sentCritPacketThisTick = true;
                }
                case "BravoHvH" -> {
                    Rotation rot = RotationManager.getInstance().getRotation();
                    if (!mc.player.isOnGround()) {
                        sendMicroFall(x, y, z, rot.getYaw(), rot.getPitch());
                    } else if (PlayerUtil.isInWeb()) {
                        sendPacketCrit(x, y, z, rot.getYaw(), rot.getPitch(), 1.0e-4, 0.0);
                    }
                    mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.001);
                }
                case "Packet" -> {
                    Rotation rot = RotationManager.getInstance().getRotation();
                    sendPacketCrit(x, y, z, rot.getYaw(), rot.getPitch(), 0.0625, 0.0);
                    mc.player.fallDistance = Math.max(mc.player.fallDistance, 0.001);
                }
            }
        }));

        addEvents(updateEvent, packetEvent);
    }

    public static void sendGrimMicroFall(double x, double y, double z) {
        boolean horizontal = mc.player != null && mc.player.horizontalCollision;
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y - 1.0e-6, z, false, horizontal));
    }

    public static void sendMicroFall(double x, double y, double z, float yaw, float pitch) {
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(x, y - 1.0e-6, z, yaw, pitch, false, false));
    }

    private static void sendPacketCrit(double x, double y, double z, float yaw, float pitch, double upOffset, double downOffset) {
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(x, y + upOffset, z, yaw, pitch, false, false));
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(x, y + downOffset, z, yaw, pitch, false, false));
    }

    public static boolean isAttackPacket(PlayerInteractEntityC2SPacket packet) {
        final boolean[] attack = { false };
        packet.handle(new PlayerInteractEntityC2SPacket.Handler() {
            @Override
            public void interact(Hand hand) {
            }

            @Override
            public void interactAt(Hand hand, Vec3d pos) {
            }

            @Override
            public void attack() {
                attack[0] = true;
            }
        });
        return attack[0];
    }

    public static boolean isCritBlocked() {
        return mc.player == null || AuraModule.getInstance().combatExecutor.combatManager().shouldCancelCrit();
    }
}
