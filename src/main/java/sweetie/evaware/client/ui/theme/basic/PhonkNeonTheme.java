package sweetie.evaware.client.ui.theme.basic;

import java.awt.*;

public class PhonkNeonTheme extends ADefaultTheme {
    public PhonkNeonTheme() {
        super("Phonk Neon");
    }

    @Override public Color setPrimary() { return new Color(255, 42, 109); }
    @Override public Color setSecondary() { return new Color(147, 51, 234); }
    @Override public Color setBlur() { return new Color(16, 14, 24, 235); }
    @Override public Color setWidgetBlur() { return new Color(12, 12, 20, 228); }
    @Override public Color setBackgroundBlur() { return new Color(26, 20, 38, 230); }
    @Override public Color setText() { return new Color(248, 244, 255); }
    @Override public Color setInactiveText() { return new Color(160, 148, 178); }
    @Override public Color setKnob() { return new Color(255, 76, 139); }
    @Override public Color setInactiveKnob() { return new Color(245, 240, 255); }
}
