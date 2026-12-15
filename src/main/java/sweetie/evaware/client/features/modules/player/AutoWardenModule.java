package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.pve.*;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

@ModuleRegister(name = "AutoWarden", category = Category.PLAYER)
public class AutoWardenModule extends Module {
    @Getter private static final AutoWardenModule instance = new AutoWardenModule();
    private final SliderSetting slot = new SliderSetting("Route slot").value(1f).range(1f, 5f).step(1f);
    private final SliderSetting radius = new SliderSetting("Chest search radius").value(6f).range(3f, 10f).step(1f);
    private final SliderSetting delay = new SliderSetting("Loot delay ms").value(150f).range(50f, 500f).step(25f);
    private final SliderSetting dangerRange = new SliderSetting("Warden stop distance").value(16f).range(6f, 32f).step(1f);
    private final SliderSetting minHealth = new SliderSetting("Stop below health").value(8f).range(2f, 20f).step(1f);
    private final BooleanSetting sneak = new BooleanSetting("Sneak").value(true);
    private final BooleanSetting loop = new BooleanSetting("Loop closed route").value(false);
    private final PveMovement movement = new PveMovement(this);
    private final RouteFollower follower = new RouteFollower(movement);
    private final WalkingNavigator navigator = new WalkingNavigator(movement);
    private final ChestLooting looting = new ChestLooting();
    private final Set<BlockPos> visited = new HashSet<>();
    private MovementRoute route;
    private BlockPos chest;
    private long openedAt;
    private int ticks, approachTicks, readyToOpen;

    public AutoWardenModule() { addSettings(slot, radius, delay, dangerRange, minHealth, sneak, loop); }
    public boolean isLooting() { return isEnabled() && chest != null && openedAt != 0; }
    @Override public void onEnable() {
        visited.clear(); chest = null; openedAt = 0; ticks = approachTicks = readyToOpen = 0; navigator.reset(); looting.reset();
        try {
            if (mc.player == null || mc.world == null) throw new IOException("Enter the ancient city first");
            if (NeuroBaritoneModule.getInstance().isEnabled()) throw new IOException("Stop NeuroBaritone before starting AutoWarden");
            route = RouteStore.load(slot.getValue().intValue());
            if (!RouteStore.matches(route)) throw new IOException("The route belongs to a different world or dimension");
            if (route.model() == null) throw new IOException("Train this route in NeuroBaritone first");
            if (!movement.claim()) throw new IOException("Another PvE module controls movement");
            if (!follower.start(route, loop.getValue())) throw new IOException("Move within 6 blocks of your recorded route");
        } catch (IOException error) { print(error.getMessage()); setEnabled(false); }
    }
    @Override public void onDisable() { movement.release(); navigator.reset(); looting.reset(); route = null; chest = null; openedAt = 0; readyToOpen = 0; }
    private void stop(String reason) { print("AutoWarden: " + reason); setEnabled(false); }
    private void finishChest() {
        visited.add(chest); chest = null; openedAt = 0; approachTicks = readyToOpen = 0; navigator.reset(); looting.reset();
    }
    private BlockHitResult chestHit() {
        Vec3d eye = mc.player.getEyePos();
        if (eye.squaredDistanceTo(Vec3d.ofCenter(chest)) > 20.25) return null;
        var hit = mc.world.raycast(new RaycastContext(eye, Vec3d.ofCenter(chest), RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(chest) ? hit : null;
    }
    private BlockPos findChest() {
        int r = radius.getValue().intValue();
        BlockPos nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (BlockPos pos : BlockPos.iterate(mc.player.getBlockPos().add(-r, -3, -r), mc.player.getBlockPos().add(r, 3, r))) {
            if (visited.contains(pos) || !mc.world.isChunkLoaded(pos) || !(mc.world.getBlockEntity(pos) instanceof ChestBlockEntity)) continue;
            double candidate = mc.player.squaredDistanceTo(Vec3d.ofCenter(pos));
            if (candidate <= r * r && candidate < distance) { nearest = pos.toImmutable(); distance = candidate; }
        }
        return nearest;
    }
    private void update() {
        if (mc.player == null || !mc.player.isAlive() || route == null || !RouteStore.matches(route)) { stop("World changed or player unavailable"); return; }
        if (mc.player.getHealth() <= minHealth.getValue()) { stop("Low health"); return; }
        double danger = dangerRange.getValue();
        if (!mc.world.getEntitiesByClass(WardenEntity.class, mc.player.getBoundingBox().expand(danger),
                entity -> entity.isAlive() && mc.player.squaredDistanceTo(entity) <= danger * danger).isEmpty()) {
            stop("Warden nearby"); return;
        }
        ticks++;
        if (mc.currentScreen != null) {
            movement.clear();
            if (!isLooting() || ChestLooting.containerSlots(mc.player.currentScreenHandler) == 0) return;
            var result = looting.tick(mc.player.currentScreenHandler, delay.getValue().longValue(), 250);
            if (result == ChestLooting.Result.EMPTY || result == ChestLooting.Result.FULL) {
                mc.player.closeHandledScreen();
                finishChest();
                if (result == ChestLooting.Result.FULL) stop("Inventory full");
            }
            return;
        }
        if (chest == null && (ticks == 1 || ticks % 10 == 0)) { chest = findChest(); approachTicks = 0; }
        if (chest != null) {
            if (openedAt != 0) {
                if (ChestLooting.now() - openedAt > 3000) finishChest();
                else movement.stop(sneak.getValue());
                return;
            }
            if (!(mc.world.getBlockEntity(chest) instanceof ChestBlockEntity) || ++approachTicks > 300) { finishChest(); return; }
            BlockHitResult hit = chestHit();
            if (hit != null) {
                movement.stop(false);
                if (++readyToOpen < 3) return;
                PveMovement.look(hit.getPos(), 180f);
                if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted()) openedAt = ChestLooting.now();
                else finishChest();
            } else {
                readyToOpen = 0;
                if (!navigator.tick(chest, sneak.getValue())) finishChest();
            }
            return;
        }
        var result = follower.tick(sneak.getValue());
        if (result == RouteFollower.Result.FINISHED) {
            chest = findChest(); approachTicks = 0;
            if (chest == null) stop(result.toString());
        } else if (result != RouteFollower.Result.ACTIVE) stop(result.toString());
    }
    @Override public void onEvent() {
        addEvents(UpdateEvent.getInstance().subscribe(new Listener<>(event -> update())),
                MovementInputEvent.getInstance().subscribe(new Listener<>(movement::input)),
                SprintEvent.getInstance().subscribe(new Listener<>(movement::sprint)));
    }
}
