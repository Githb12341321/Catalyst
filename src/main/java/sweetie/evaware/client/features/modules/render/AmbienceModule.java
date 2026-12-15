package sweetie.evaware.client.features.modules.render;

import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ColorSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.system.backend.Choice;

import java.awt.*;

@ModuleRegister(name = "Ambience", category = Category.RENDER)
public class AmbienceModule extends Module {
    @Getter private static final AmbienceModule instance = new AmbienceModule();

    @AllArgsConstructor
    private enum WorldTime implements ModeSetting.NamedChoice {
        NO_CHANGE("No change"),
        DAWN("Dawn"),
        DAY("Day"),
        NOON("Noon"),
        DUSK("Dusk"),
        NIGHT("Night"),
        MID_NIGHT("Mid Night");

        private final String name;

        @Override
        public String getName() {
            return name;
        }
    }

    @AllArgsConstructor
    public enum Weather implements ModeSetting.NamedChoice {
        NO_CHANGE("No change"),
        SUNNY("Sunny"),
        RAINY("Rainy"),
        SNOWY("Snowy"),
        THUNDER("Thunder");

        private final String name;

        @Override
        public String getName() {
            return name;
        }
    }

    private final ModeSetting time = new ModeSetting("Time").value(WorldTime.DAY).values(WorldTime.values());
    public final ModeSetting weather = new ModeSetting("Weather").value(Weather.SUNNY).values(Weather.values());

    private final BooleanSetting customFog = new BooleanSetting("Custom fog").value(false);
    private final ColorSetting fogColor = new ColorSetting("Fog color").value(new Color(200, 200, 200)).setVisible(customFog::getValue);
    private final SliderSetting fogDistance = new SliderSetting("Fog distance").value(-8f).range(-8f, 25f).step(1f).setVisible(customFog::getValue);
    private final SliderSetting fogDensity = new SliderSetting("Fog density").value(100f).range(0f, 100f).step(1f).setVisible(customFog::getValue);


    public AmbienceModule() {
        addSettings(
                time, weather,
                customFog, fogColor, fogDistance, fogDensity
        );
    }

    public long getTime(long original) {
        if (mc.world == null || !isEnabled()) return original;

        WorldTime selected = Choice.getChoiceByName(time.getValue(), WorldTime.values());

        return switch (selected) {
            case NO_CHANGE -> original;
            case DAWN -> 23041L;
            case DAY -> 1000L;
            case NOON -> 6000L;
            case DUSK -> 12610L;
            case NIGHT -> 13000L;
            case MID_NIGHT -> 18000L;
        };
    }

    public void applyCustomFog(Args args) {
        if (!isEnabled() || !customFog.getValue()) return;

        float viewDistance = args.get(6);
        float start = MathHelper.clamp(fogDistance.getValue(), -8f, viewDistance);
        float end = MathHelper.clamp(fogDistance.getValue() + fogDensity.getValue(), 0f, viewDistance);
        Color color = fogColor.getValue();

        args.set(2, new Vector4f(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f, color.getAlpha() / 255f));
        args.set(3, start);
        args.set(4, end);
        args.set(5, start);
        args.set(6, end);
    }

    @Override public void onEvent() {}
}