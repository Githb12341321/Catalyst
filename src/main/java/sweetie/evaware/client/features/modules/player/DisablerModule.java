package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.PacketEvent;
import sweetie.evaware.api.event.events.client.TickEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.other.NetworkUtil;

/**
 * Prediction-engine maintenance for the movement stream.
 *
 * Grim is an authoritative predictor: it replays the player's movement from the
 * packets it receives. Almost every false flag there starts from the client and
 * the server disagreeing about the base state (position, on-ground, sprint), so
 * the useful work is resynchronising that base state instead of hiding the move.
 *
 * Matrix and Vulcan both trust the on-ground boolean more than they should, so
 * this module also carries a controlled ground flicker for the falling phase.
 */
@ModuleRegister(name = "Disabler", category = Category.PLAYER)
public class DisablerModule extends Module {
    @Getter private static final DisablerModule instance = new DisablerModule();

    private final ModeSetting mode = new ModeSetting("Mode").value("Grim").values("Grim", "Matrix", "Vulcan");

    private final BooleanSetting setbackResync = new BooleanSetting("Setback resync").value(true)
            .setVisible(() -> mode.is("Grim"));

    private final BooleanSetting velocityFlush = new BooleanSetting("Velocity flush").value(true)
            .setVisible(() -> mode.is("Grim"));

    private final BooleanSetting packetPacing = new BooleanSetting("Packet pacing").value(true)
            .setVisible(() -> mode.is("Grim"));

    private final SliderSetting flickerRate = new SliderSetting("Flicker rate").value(6f).range(2f, 20f).step(1f)
            .setVisible(() -> !mode.is("Grim"));

    private final SliderSetting flickerTicks = new SliderSetting("Flicker ticks").value(1f).range(1f, 4f).step(1f)
            .setVisible(() -> !mode.is("Grim"));

    private Vec3d setbackPos = Vec3d.ZERO;
    private boolean resyncPending;
    private boolean velocityPending;
    private int tickCounter;
    private int flickerLeft;
    private int lastX = Integer.MIN_VALUE;
    private int lastY = Integer.MIN_VALUE;
    private int lastZ = Integer.MIN_VALUE;

    public DisablerModule() {
        addSettings(mode, setbackResync, velocityFlush, packetPacing, flickerRate, flickerTicks);
    }

    @Override
    public void onEnable() {
        reset();
    }

    @Override
    public void onDisable() {
        reset();
    }

    private void reset() {
        setbackPos = Vec3d.ZERO;
        resyncPending = false;
        velocityPending = false;
        tickCounter = 0;
        flickerLeft = 0;
        lastX = Integer.MIN_VALUE;
        lastY = Integer.MIN_VALUE;
        lastZ = Integer.MIN_VALUE;
    }

    @Override
    public void onEvent() {
        EventListener tickEvent = TickEvent.getInstance().subscribe(new Listener<>(event -> onTick()));
        EventListener packetEvent = PacketEvent.getInstance().subscribe(new Listener<>(0, event -> onPacket(event)));
        addEvents(tickEvent, packetEvent);
    }

    private void onPacket(PacketEvent.PacketEventData event) {
        if (mc.player == null || mc.world == null) return;

        if (event.isReceive()) {
            if (event.packet() instanceof PlayerPositionLookS2CPacket look) {
                // The server just rewrote our position. Record where it put us so the
                // next tick can re-arm ground state from that exact base, not the stale one.
                setbackPos = look.change().position();
                resyncPending = true;
                return;
            }

            if (event.packet() instanceof EntityVelocityUpdateS2CPacket velocity
                    && velocity.getEntityId() == mc.player.getId()) {
                // A knockback packet invalidates Grim's movement prediction for one tick.
                // Queuing a look packet here makes the next tick start from a clean base.
                velocityPending = true;
            }
            return;
        }

        if (!(event.packet() instanceof PlayerMoveC2SPacket move)) return;
        if (!packetPacing.getValue() || !move.changesPosition()) return;

        int x = (int) Math.round(move.getX(0) * 4096.0);
        int y = (int) Math.round(move.getY(0) * 4096.0);
        int z = (int) Math.round(move.getZ(0) * 4096.0);

        if (x == lastX && y == lastY && z == lastZ) {
            // Two identical positions in one tick trip BadPacketsV. One is enough.
            PacketEvent.getInstance().setCancel(true);
            return;
        }

        lastX = x;
        lastY = y;
        lastZ = z;
    }

    private void onTick() {
        if (mc.player == null || mc.world == null) return;

        tickCounter++;

        if (mode.is("Grim")) {
            if (resyncPending && setbackResync.getValue()) {
                resyncPending = false;
                sendResync();
            }

            if (velocityPending && velocityFlush.getValue()) {
                velocityPending = false;
                NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                        mc.player.getYaw(),
                        mc.player.getPitch(),
                        mc.player.isOnGround(),
                        mc.player.horizontalCollision
                ));
            }
            return;
        }

        onGroundFlicker();
    }

    /**
     * Sends the two packets Grim's Post handler expects after a teleport: an
     * airborne base and a landed base. Without the pair the first post-setback
     * move is compared against the pre-setback velocity and gets flagged.
     */
    private void sendResync() {
        double y = setbackPos.y;
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(
                setbackPos.x, y + 0.0625, setbackPos.z,
                mc.player.getYaw(), mc.player.getPitch(), false, false));
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.Full(
                setbackPos.x, y, setbackPos.z,
                mc.player.getYaw(), mc.player.getPitch(), true, mc.player.horizontalCollision));
    }

    private void onGroundFlicker() {
        if (flickerLeft > 0) {
            flickerLeft--;
            NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.OnGroundOnly(true, false));
            if (flickerLeft == 0) {
                NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.OnGroundOnly(false, false));
            }
            return;
        }

        if (mc.player.isOnGround()) return;
        if (mc.player.getVelocity().y >= 0.0) return;
        if (tickCounter % flickerRate.getValue().intValue() != 0) return;

        flickerLeft = flickerTicks.getValue().intValue();
        NetworkUtil.sendSilentPacket(new PlayerMoveC2SPacket.OnGroundOnly(true, false));
    }
}
