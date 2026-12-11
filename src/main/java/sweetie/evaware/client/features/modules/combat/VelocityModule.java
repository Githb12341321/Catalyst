package sweetie.evaware.client.features.modules.combat;

import lombok.Getter;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.events.client.PacketEvent;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.MultiBooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;

import java.util.concurrent.ThreadLocalRandom;

@ModuleRegister(name = "Velocity", category = Category.COMBAT)
public class VelocityModule extends Module {
    @Getter private static final VelocityModule instance = new VelocityModule();

    private final ModeSetting knockback = new ModeSetting("Knockback").value("None").values("None", "Cancel", "Jump reset");

    private final BooleanSetting throttle = new BooleanSetting("Throttle").value(true)
            .setVisible(() -> knockback.is("Cancel"));

    private final SliderSetting minSpeed = new SliderSetting("Min speed").value(0.0f).range(0.0f, 1.0f).step(0.01f)
            .setVisible(() -> knockback.is("Cancel") && throttle.getValue());

    private final SliderSetting passChance = new SliderSetting("Pass chance").value(0f).range(0f, 100f).step(1f)
            .setVisible(() -> knockback.is("Cancel") && throttle.getValue());

    private final MultiBooleanSetting pushing = new MultiBooleanSetting("Pushing").value(
            new BooleanSetting("Block").value(true),
            new BooleanSetting("Liquids").value(true),
            new BooleanSetting("Entity").value(true),
            new BooleanSetting("Fishing rod").value(true)
    );

    private boolean isFallDamage = false;

    public VelocityModule() {
        addSettings(knockback, throttle, minSpeed, passChance, pushing);
    }

    @Override
    public void onEvent() {
        PacketEvent packetInstance = PacketEvent.getInstance();
        EventListener packetEvent = packetInstance.subscribe(new Listener<>(event -> {
            handlePacketEvent(packetInstance, event);
        }));

        EventListener moveInputEvent = MovementInputEvent.getInstance().subscribe(new Listener<>(event -> {
            handleMoveInputEvent(event);
        }));

        addEvents(packetEvent, moveInputEvent);
    }

    private void handleMoveInputEvent(MovementInputEvent.MovementInputEventData event) {
        switch (knockback.getValue()) {
            case "Jump reset" -> {
                if (mc.player.hurtTime != 9 || !mc.player.isOnGround() || !mc.player.isSprinting() || isFallDamage) {
                    return;
                }

                event.setJump(true);
            }
        }
    }

    private void handlePacketEvent(PacketEvent event, PacketEvent.PacketEventData data) {
        if (data.packet() instanceof EntityVelocityUpdateS2CPacket velocityPacket && velocityPacket.getEntityId() == mc.player.getId()) {
            switch (knockback.getValue()) {
                case "Cancel" -> {
                    if (shouldPass(velocityPacket.getVelocity())) return;
                    event.setCancel(true);
                }

                case "Jump reset" -> {
                    isFallDamage = velocityPacket.getVelocity().x == 0.0
                            && velocityPacket.getVelocity().y == 0.0
                            && velocityPacket.getVelocity().z < 0;
                }
            }
        }
    }

    /**
     * A perfect 100% cancel is a signature, not a bypass: Grim's velocity check
     * compares the displacement after the packet to the expected knockback, so a
     * player who never moves on any hit is easy to separate from a legit one.
     * Small pushes stay natural and a configurable share of real knockbacks is
     * let through, which keeps the distribution believable.
     */
    private boolean shouldPass(Vec3d velocity) {
        if (!throttle.getValue()) return false;

        float chance = passChance.getValue();
        if (chance > 0f && ThreadLocalRandom.current().nextFloat() * 100f < chance) return true;

        float min = minSpeed.getValue();
        if (min <= 0f) return false;

        double horizontal = Math.hypot(velocity.x, velocity.z);
        return horizontal < min;
    }

    public boolean cancelPush(PushingSource data) {
        return isEnabled() && switch (data) {
            case BLOCK -> pushing.isEnabled("Block");
            case LIQUIDS -> pushing.isEnabled("Liquids");
            case ENTITY -> pushing.isEnabled("Entity");
            case FISHING_ROD -> pushing.isEnabled("Fishing rod");
        };
    }

    public enum PushingSource {
        BLOCK, LIQUIDS, ENTITY, FISHING_ROD
    }
}
