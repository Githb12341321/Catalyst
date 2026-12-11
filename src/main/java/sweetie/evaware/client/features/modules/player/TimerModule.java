package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.TickEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.client.TimerManager;
import sweetie.evaware.api.utils.task.TaskPriority;

@ModuleRegister(name = "Timer", category = Category.PLAYER)
public class TimerModule extends Module {
    @Getter private static final TimerModule instance = new TimerModule();

    private final SliderSetting multiplier = new SliderSetting("Multiplier").value(2f).range(0.1f, 5f).step(0.1f);
    private final BooleanSetting antiCheatLimit = new BooleanSetting("AC limit").value(true);
    private final SliderSetting maxSafe = new SliderSetting("Max safe").value(1.05f).range(1.0f, 1.5f).step(0.01f)
            .setVisible(antiCheatLimit::getValue);

    public TimerModule() {
        addSettings(multiplier, antiCheatLimit, maxSafe);
    }

    /**
     * Server-side timers are measured against the transaction clock, so a client
     * running faster than roughly 1.05x shows up as NegativeTimer on Grim before
     * anything else in the module matters. The cap keeps the multiplier honest and
     * leaves the raw value for servers that do not measure it.
     */
    public float safeMultiplier() {
        float target = multiplier.getValue();
        if (antiCheatLimit.getValue()) {
            target = Math.min(target, maxSafe.getValue());
        }
        return target;
    }

    @Override
    public void onEvent() {
        EventListener tickEvent = TickEvent.getInstance().subscribe(new Listener<>(event -> {
            float target = safeMultiplier();
            // A zero or negative multiplier would stall the render tick counter.
            if (!(target > 0.01f) || !Float.isFinite(target)) return;

            TimerManager.getInstance().addTimer(target, TaskPriority.NORMAL, this, 1);
        }));

        addEvents(tickEvent);
    }
}
