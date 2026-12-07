package sweetie.evaware.client.ui.theme.basic;

import java.awt.*;

/**
 * Clean monochrome obsidian-and-silver preset matching classic Nursultan panel contrast.
 */
public class ObsidianTheme extends ADefaultTheme {
    public ObsidianTheme() {
        super("Obsidian");
    }

    @Override public Color setPrimary() { return new Color(224, 228, 240); }
    @Override public Color setSecondary() { return new Color(138, 144, 162); }
    @Override public Color setBlur() { return new Color(12, 13, 18, 232); }
    @Override public Color setWidgetBlur() { return new Color(22, 24, 32, 224); }
    @Override public Color setBackgroundBlur() { return new Color(34, 37, 48, 228); }
    @Override public Color setText() { return new Color(250, 251, 255); }
    @Override public Color setInactiveText() { return new Color(156, 162, 178); }
    @Override public Color setKnob() { return new Color(242, 244, 250); }
    @Override public Color setInactiveKnob() { return new Color(160, 165, 180); }
}
