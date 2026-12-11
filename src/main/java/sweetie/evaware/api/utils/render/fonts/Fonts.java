package sweetie.evaware.api.utils.render.fonts;

import lombok.experimental.UtilityClass;
import java.util.HashMap;
import java.util.Map;

@UtilityClass
public class Fonts {
    public final String sf = "sf_pro";
    public final String ps = "product_sans";

    private static final Map<String, Font> cache = new HashMap<>();

    public final Font SF_BOLD = get(sf + "/sf_bold");
    // Reuse the bold atlas instead of shipping a near-identical semibold copy.
    public final Font SF_SEMIBOLD = SF_BOLD;
    public final Font SF_MEDIUM = get(sf + "/sf_medium");
    public final Font SF_REGULAR = get(sf + "/sf_regular");

    public final Font PS_BOLD = get(ps + "/productsans_bold");
    public final Font PS_MEDIUM = get(ps + "/productsans_medium");

    public final Font ICONS = get("other/icons");

    public float getMediumThickness() { return 0.07f; }
    public float getBoldThickness() { return 0.1f; }

    private Font get(String input) {
        return Font.builder().find(input).load();
    }
}