package sweetie.evaware.client.features.modules.other;

import lombok.Getter;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.SliderSetting;

import java.util.concurrent.ThreadLocalRandom;

@ModuleRegister(name = "Roulette", category = Category.OTHER)
public class RouletteModule extends Module {
    @Getter private static final RouletteModule instance = new RouletteModule();

    private final SliderSetting chance = new SliderSetting("Close chance").value(50f).range(0f, 100f).step(1f);

    public RouletteModule() {
        addSettings(chance);
    }

    @Override
    public void setEnabled(boolean newState, boolean config) {
        if (config || !newState) {
            super.setEnabled(false, config);
            return;
        }

        ToggleSoundsModule.playToggle(true);
        boolean closeGame = ThreadLocalRandom.current().nextFloat() * 100f < chance.getValue();
        if (closeGame) {
            if (mc.player != null) {
                print("§c[Roulette] Не повезло — закрываю игру!");
            }
            mc.scheduleStop();
        } else if (mc.player != null) {
            print("§a[Roulette] Повезло — игра осталась открыта!");
        }
    }

    @Override
    public void onEvent() {
    }
}
