package sweetie.evaware.client.features.modules.render.targetesp;

import lombok.Getter;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.client.features.modules.render.targetesp.modes.*;

import java.util.LinkedHashMap;
import java.util.Map;

@ModuleRegister(name = "Target Esp", category = Category.RENDER)
public class TargetEspModule extends Module {
    @Getter private static final TargetEspModule instance = new TargetEspModule();

    private final Map<String, TargetEspMode> modes = new LinkedHashMap<>();
    private TargetEspMode currentMode;

    @Getter private final ModeSetting mode;
    private final ModeSetting animation = new ModeSetting("Animation").value("In").values("In", "Out", "None");
    private final SliderSetting duration = new SliderSetting("Duration").value(3f).range(1f, 20f).step(1f);
    private final SliderSetting size = new SliderSetting("Size").value(1f).range(0.1f, 2f).step(0.1f);
    private final SliderSetting inSize = new SliderSetting("In size").value(0f).range(0f, 1f).step(0.1f).setVisible(() -> animation.is("In"));
    private final SliderSetting outSize = new SliderSetting("Out size").value(2f).range(1f, 2f).step(0.1f).setVisible(() -> animation.is("Out"));
    public final BooleanSetting lastPosition = new BooleanSetting("Last position").value(true);
    public final BooleanSetting hurtColor = new BooleanSetting("Hurt color").value(true);

    public TargetEspModule() {
        // 3D modes
        modes.put("Orbit", new TargetEspOrbit());
        modes.put("Marker", new TargetEspTexture("target/rounded_target_esp"));
        modes.put("Square 3D", new TargetEspTexture("target/square_target_esp"));
        modes.put("Comets", new TargetEspComets());
        modes.put("Ring", new TargetEspRing());
        modes.put("Spiral", new TargetEspSpiral());
        modes.put("Soul", new TargetEspSoul());
        modes.put("Box 3D", new TargetEspBox3D());
        modes.put("Crystal", new TargetEspCrystal());

        // 2D modes
        modes.put("Corners 2D", new TargetEspCorners2D());
        modes.put("Marker 2D", new TargetEspMarker2D());
        modes.put("Lock 2D", new TargetEspLock2D());

        currentMode = modes.get("Orbit");

        mode = new ModeSetting("Mode")
                .value("Orbit")
                .values(modes.keySet().toArray(new String[0]));
        mode.onAction(() -> {
            TargetEspMode selected = modes.get(mode.getValue());
            if (selected != null) {
                currentMode = selected;
            }
        });

        addSettings(mode, animation, duration, size, inSize, outSize, lastPosition, hurtColor);
    }

    @Override
    public void onEvent() {
        EventListener render3DEvent = Render3DEvent.getInstance().subscribe(new Listener<>(event -> {
            TargetEspMode.updatePositions();
            currentMode.onRender3D(event);
        }));

        EventListener render2DEvent = Render2DEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || mc.world == null) return;
            TargetEspMode.updatePositions();
            currentMode.onRender2D(event);
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            currentMode.updateAnimation(duration.getValue().longValue() * 50, animation.getValue(), size.getValue(), inSize.getValue(), outSize.getValue());
            currentMode.updateTarget();
            currentMode.onUpdate();
        }));

        addEvents(render3DEvent, render2DEvent, updateEvent);
    }
}
