package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.pve.ChestLooting;

@ModuleRegister(name = "ChestStealer", category = Category.PLAYER)
public class ChestStealerModule extends Module {
    @Getter private static final ChestStealerModule instance = new ChestStealerModule();
    private final SliderSetting delay = new SliderSetting("Transfer delay ms").value(100f).range(50f, 500f).step(10f);
    private final SliderSetting openDelay = new SliderSetting("Open delay ms").value(200f).range(0f, 1000f).step(50f);
    private final BooleanSetting closeEmpty = new BooleanSetting("Close empty").value(true);
    private final BooleanSetting closeFull = new BooleanSetting("Close when full").value(false);
    private final ChestLooting looting = new ChestLooting();

    public ChestStealerModule() { addSettings(delay, openDelay, closeEmpty, closeFull); }
    @Override public void onEnable() { looting.reset(); }
    @Override public void onDisable() { looting.reset(); }
    @Override public void onEvent() {
        addEvents(UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (AutoWardenModule.getInstance().isLooting() || !ChestLooting.storageScreen()) { looting.reset(); return; }
            ChestLooting.Result result = looting.tick(mc.player.currentScreenHandler, delay.getValue().longValue(), openDelay.getValue().longValue());
            if ((result == ChestLooting.Result.EMPTY && closeEmpty.getValue())
                    || (result == ChestLooting.Result.FULL && closeFull.getValue())) mc.player.closeHandledScreen();
        })));
    }
}
