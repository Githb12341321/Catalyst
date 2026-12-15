package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.RunSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.pve.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

@ModuleRegister(name = "NeuroBaritone", category = Category.PLAYER)
public class NeuroBaritoneModule extends Module {
    @Getter private static final NeuroBaritoneModule instance = new NeuroBaritoneModule();
    private final ModeSetting mode = new ModeSetting("Mode").value("Record").values("Record", "Follow")
            .onAction(() -> { if (isEnabled()) setEnabled(false); });
    private final SliderSetting slot = new SliderSetting("Route slot").value(1f).range(1f, 5f).step(1f);
    private final BooleanSetting autoTrain = new BooleanSetting("Train after recording").value(true);
    private final BooleanSetting loop = new BooleanSetting("Loop closed route").value(false);
    private final RunSetting train = new RunSetting("Train saved route").value(this::trainSaved);
    private final PveMovement movement = new PveMovement(this);
    private final RouteFollower follower = new RouteFollower(movement);
    private final List<MovementRoute.Sample> samples = new ArrayList<>();
    private final AtomicBoolean training = new AtomicBoolean();
    private String recordedWorld, recordedDimension;
    private int recordingSlot;
    private boolean recording;
    private MovementRoute following;

    public NeuroBaritoneModule() { addSettings(mode, slot, autoTrain, loop, train); }
    @Override public void onEnable() {
        if (mc.player == null || mc.world == null) { print("Enter a world first"); setEnabled(false); return; }
        if (mode.is("Record")) {
            if (AutoWardenModule.getInstance().isEnabled() || AppleFarmerModule.getInstance().isEnabled()) {
                print("Stop AutoWarden / AppleFarmer before recording your movement"); setEnabled(false); return;
            }
            samples.clear(); recording = true; recordingSlot = slot.getValue().intValue();
            recordedWorld = RouteStore.worldId(); recordedDimension = RouteStore.dimension();
            print("Recording route " + recordingSlot + ". Walk the path; disable NeuroBaritone to save and train.");
        } else {
            try {
                following = RouteStore.load(slot.getValue().intValue());
                if (!RouteStore.matches(following)) throw new IOException("This route belongs to a different world or dimension");
                if (following.model() == null) throw new IOException("Train the saved route first");
                if (!movement.claim()) throw new IOException("Another PvE module controls movement");
                if (!follower.start(following, loop.getValue())) throw new IOException("Move within 6 blocks of the recorded path");
            } catch (IOException error) { print(error.getMessage()); setEnabled(false); }
        }
    }

    @Override public void onDisable() {
        movement.release(); following = null;
        if (!recording) return;
        recording = false;
        MovementRoute route = new MovementRoute(1, System.currentTimeMillis(), recordedWorld, recordedDimension, List.copyOf(samples), null);
        samples.clear();
        try {
            RouteStore.save(recordingSlot, route, true);
            print("Saved route " + recordingSlot + ": " + route.samples().size() + " movement samples");
            if (autoTrain.getValue()) trainRoute(recordingSlot, route);
        } catch (IOException error) { print("Route not saved: " + error.getMessage()); }
    }

    private void trainSaved() {
        if (recording) { print("Stop recording before training"); return; }
        try { trainRoute(slot.getValue().intValue(), RouteStore.load(slot.getValue().intValue())); }
        catch (IOException error) { print(error.getMessage()); }
    }

    private void trainRoute(int slot, MovementRoute route) {
        if (!training.compareAndSet(false, true)) { print("Training is already running"); return; }
        print("Training route " + slot + " locally...");
        CompletableFuture.runAsync(() -> {
            String message;
            try {
                var all = route.examples();
                List<ImitationModel.Example> train = new ArrayList<>(), validation = new ArrayList<>();
                for (int i = 0; i < all.size(); i++) (i % 5 == 0 ? validation : train).add(all.get(i));
                ImitationModel model = new ImitationModel();
                model.train(train, 80);
                MovementRoute trained = new MovementRoute(route.version(), route.revision(), route.world(), route.dimension(), route.samples(), model);
                message = RouteStore.saveTrained(slot, trained)
                        ? String.format(Locale.ROOT, "Route %d trained. Validation error %.4f. Select Follow or enable AutoWarden.", slot, model.loss(validation))
                        : "A newer recording replaced this route; old training was discarded";
            } catch (Exception error) { message = "Training failed: " + error.getMessage(); }
            String result = message;
            mc.execute(() -> { training.set(false); print(result); });
        });
    }

    @Override public void onEvent() {
        addEvents(MovementInputEvent.getInstance().subscribe(new Listener<>(event -> {
            if (recording && mc.player != null && mc.world != null && mc.currentScreen == null) {
                if (!recordedWorld.equals(RouteStore.worldId()) || !recordedDimension.equals(RouteStore.dimension())) { setEnabled(false); return; }
                var input = event.getPlayerInput();
                samples.add(new MovementRoute.Sample(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYaw(), mc.player.getPitch(),
                        input.forward(), input.backward(), input.left(), input.right(), input.jump(), input.sneak(), input.sprint(),
                        mc.player.isOnGround(), mc.player.horizontalCollision));
                if (samples.size() >= MovementRoute.MAX_SAMPLES) setEnabled(false);
            } else if (!recording) movement.input(event);
        })), SprintEvent.getInstance().subscribe(new Listener<>(movement::sprint)),
                UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
                    if (recording) return;
                    if (mc.player == null || !mc.player.isAlive() || following == null || !RouteStore.matches(following)) { setEnabled(false); return; }
                    if (mc.currentScreen != null) { movement.clear(); return; }
                    var result = follower.tick(false);
                    if (result != RouteFollower.Result.ACTIVE) { print("NeuroBaritone: " + result); setEnabled(false); }
                })));
    }
}
