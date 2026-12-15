package sweetie.evaware.client.ui.theme.basic;

import sweetie.evaware.client.ui.theme.Theme;

import java.awt.*;
import java.util.List;

/**
 * Data-driven theme preset to define curated color palettes without per-theme class boilerplate.
 */
public class PresetTheme extends ADefaultTheme {
    private final Color primary;
    private final Color secondary;
    private final Color blur;
    private final Color widgetBlur;
    private final Color backgroundBlur;
    private final Color text;
    private final Color inactiveText;
    private final Color knob;
    private final Color inactiveKnob;

    public PresetTheme(
            String name,
            Color primary,
            Color secondary,
            Color blur,
            Color widgetBlur,
            Color backgroundBlur,
            Color text,
            Color inactiveText,
            Color knob,
            Color inactiveKnob
    ) {
        super(name);
        this.primary = primary;
        this.secondary = secondary;
        this.blur = blur;
        this.widgetBlur = widgetBlur;
        this.backgroundBlur = backgroundBlur;
        this.text = text;
        this.inactiveText = inactiveText;
        this.knob = knob;
        this.inactiveKnob = inactiveKnob;
    }

    @Override public Color setPrimary() { return primary; }
    @Override public Color setSecondary() { return secondary; }
    @Override public Color setBlur() { return blur; }
    @Override public Color setWidgetBlur() { return widgetBlur; }
    @Override public Color setBackgroundBlur() { return backgroundBlur; }
    @Override public Color setText() { return text; }
    @Override public Color setInactiveText() { return inactiveText; }
    @Override public Color setKnob() { return knob; }
    @Override public Color setInactiveKnob() { return inactiveKnob; }

    public static List<Theme> createExtraThemes() {
        return List.of(
                new PresetTheme(
                        "Emerald",
                        new Color(46, 213, 115), new Color(24, 138, 72),
                        new Color(10, 17, 14, 232), new Color(18, 30, 24, 224), new Color(26, 44, 34, 228),
                        new Color(238, 252, 244), new Color(138, 174, 152),
                        new Color(120, 242, 168), new Color(165, 190, 176)
                ).update(),
                new PresetTheme(
                        "Cyber",
                        new Color(0, 224, 255), new Color(14, 134, 176),
                        new Color(10, 14, 20, 234), new Color(16, 24, 34, 226), new Color(24, 36, 52, 228),
                        new Color(236, 249, 255), new Color(134, 168, 188),
                        new Color(110, 240, 255), new Color(156, 178, 196)
                ).update(),
                new PresetTheme(
                        "Sunset",
                        new Color(255, 122, 48), new Color(176, 74, 28),
                        new Color(18, 12, 10, 232), new Color(30, 20, 16, 224), new Color(46, 30, 24, 228),
                        new Color(255, 244, 236), new Color(188, 152, 134),
                        new Color(255, 164, 108), new Color(192, 168, 156)
                ).update(),
                new PresetTheme(
                        "Amethyst",
                        new Color(168, 85, 247), new Color(109, 44, 178),
                        new Color(14, 11, 20, 234), new Color(24, 18, 34, 224), new Color(36, 26, 52, 228),
                        new Color(246, 240, 255), new Color(166, 146, 196),
                        new Color(204, 150, 255), new Color(178, 164, 198)
                ).update(),
                new PresetTheme(
                        "Sakura",
                        new Color(255, 132, 186), new Color(184, 74, 128),
                        new Color(18, 12, 16, 232), new Color(32, 20, 28, 224), new Color(48, 30, 42, 228),
                        new Color(255, 242, 248), new Color(194, 150, 172),
                        new Color(255, 182, 214), new Color(204, 176, 190)
                ).update(),
                new PresetTheme(
                        "Gold",
                        new Color(245, 184, 46), new Color(168, 118, 22),
                        new Color(15, 13, 10, 234), new Color(26, 22, 16, 224), new Color(40, 34, 24, 228),
                        new Color(255, 249, 232), new Color(186, 170, 132),
                        new Color(255, 212, 108), new Color(194, 182, 152)
                ).update(),
                new PresetTheme(
                        "Mint",
                        new Color(52, 232, 181), new Color(28, 146, 116),
                        new Color(10, 16, 16, 232), new Color(18, 28, 28, 224), new Color(26, 42, 42, 228),
                        new Color(236, 254, 248), new Color(142, 182, 172),
                        new Color(128, 244, 210), new Color(166, 192, 186)
                ).update(),
                new PresetTheme(
                        "Bloodline",
                        new Color(239, 35, 60), new Color(148, 18, 36),
                        new Color(14, 9, 10, 236), new Color(26, 14, 16, 226), new Color(40, 20, 24, 228),
                        new Color(255, 236, 238), new Color(186, 136, 142),
                        new Color(255, 102, 120), new Color(190, 156, 162)
                ).update(),
                new PresetTheme(
                        "Nordic",
                        new Color(110, 168, 254), new Color(66, 112, 182),
                        new Color(14, 17, 24, 232), new Color(22, 27, 38, 224), new Color(33, 40, 56, 228),
                        new Color(238, 244, 255), new Color(148, 162, 190),
                        new Color(156, 196, 255), new Color(168, 178, 198)
                ).update(),
                new PresetTheme(
                        "Toxic",
                        new Color(158, 240, 26), new Color(96, 156, 16),
                        new Color(12, 15, 10, 234), new Color(20, 26, 16, 224), new Color(30, 40, 22, 228),
                        new Color(244, 255, 232), new Color(158, 182, 134),
                        new Color(192, 248, 92), new Color(172, 190, 156)
                ).update(),
                new PresetTheme(
                        "Mocha",
                        new Color(212, 163, 115), new Color(142, 102, 66),
                        new Color(18, 14, 12, 232), new Color(30, 24, 20, 224), new Color(44, 35, 29, 228),
                        new Color(252, 245, 238), new Color(182, 162, 146),
                        new Color(232, 192, 152), new Color(192, 178, 166)
                ).update(),
                new PresetTheme(
                        "Midnight",
                        new Color(79, 124, 255), new Color(44, 74, 176),
                        new Color(9, 11, 20, 236), new Color(16, 20, 34, 226), new Color(24, 30, 52, 228),
                        new Color(238, 242, 255), new Color(142, 154, 192),
                        new Color(132, 164, 255), new Color(164, 172, 200)
                ).update()
        );
    }
}
