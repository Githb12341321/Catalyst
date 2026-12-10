package sweetie.evaware.client.ui.widget.overlay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;
import java.io.File;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WatermarkWidget extends Widget {
    public enum StatElement {
        NAME("Name"),
        FPS("FPS"),
        BPS("BPS"),
        XYZ("XYZ"),
        PING("Ping");

        public final String label;

        StatElement(String label) {
            this.label = label;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type SETTINGS_TYPE = new TypeToken<Map<String, Boolean>>() {}.getType();

    private final EnumMap<StatElement, Boolean> elementStates = new EnumMap<>(StatElement.class);

    @Override
    public String getName() {
        return "Watermark";
    }

    public WatermarkWidget() {
        super(8f, 8f);
        setEnabled(true);
        for (StatElement element : StatElement.values()) {
            elementStates.put(element, true);
        }
        loadElementSettings();
    }

    public boolean isElementEnabled(StatElement element) {
        return elementStates.getOrDefault(element, true);
    }

    public void toggleElement(StatElement element) {
        elementStates.put(element, !isElementEnabled(element));
        saveElementSettings();
    }

    @Override
    public void render(MatrixStack matrixStack) {
        if (mc.player == null) return;

        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float pad = scaled(6.0f);
        float height = scaled(20f);
        float iconSize = scaled(12.5f);
        float fontSize = scaled(7.6f);
        float subSize = scaled(6.9f);

        String brand = ClientInfo.NAME;
        List<String> parts = collectEnabledParts();
        String stats = String.join("  /  ", parts);

        float brandW = getSemiBoldFont().getWidth(brand, fontSize);
        float statsW = stats.isEmpty() ? 0f : getMediumFont().getWidth(stats, subSize);
        float sepW = Math.max(0.75f, scaled(0.8f));
        float gap = scaled(5f);

        float width = stats.isEmpty()
                ? pad + iconSize + gap + brandW + pad * 1.15f
                : pad + iconSize + gap + brandW + gap + sepW + gap + statsW + pad * 1.2f;
        float round = height * 0.48f;

        drawGlassCard(matrixStack, x, y, width, height, round, 255, false);

        float iconX = x + pad;
        float iconY = y + (height - iconSize) / 2f;
        RenderUtil.TEXTURE_RECT.draw(matrixStack, iconX, iconY, iconSize, iconSize, 0f, UIColors.gradient(0), 0f, 0f, 1f, 1f, FileUtil.getImage("interface/logo"));

        float textX = iconX + iconSize + gap;
        float brandY = y + (height - fontSize) / 2f;
        getSemiBoldFont().drawText(matrixStack, brand, textX, brandY, fontSize, UIColors.textColor());

        if (!stats.isEmpty()) {
            float sepX = textX + brandW + gap;
            RenderUtil.RECT.draw(matrixStack, sepX, y + scaled(4.5f), sepW, height - scaled(9f), 0f, new Color(46, 50, 66));

            float statsX = sepX + sepW + gap;
            float statsY = y + (height - subSize) / 2f;
            getMediumFont().drawText(matrixStack, stats, statsX, statsY, subSize, UIColors.inactiveTextColor());
        }

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private List<String> collectEnabledParts() {
        List<String> parts = new ArrayList<>(5);
        if (isElementEnabled(StatElement.NAME)) {
            parts.add(mc.player.getName().getString());
        }
        if (isElementEnabled(StatElement.FPS)) {
            parts.add(mc.getCurrentFps() + " fps");
        }
        if (isElementEnabled(StatElement.BPS)) {
            parts.add(String.format(Locale.US, "%.2f bps", MathUtil.getEntityBPS(mc.player)));
        }
        if (isElementEnabled(StatElement.XYZ)) {
            parts.add(String.format(Locale.US, "%.1f, %.1f, %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()));
        }
        if (isElementEnabled(StatElement.PING)) {
            parts.add(getPing() + " ms");
        }
        return parts;
    }

    private int getPing() {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : 0;
    }

    private File settingsFile() {
        return new File(ClientInfo.CONFIG_PATH_OTHER, "watermark.json");
    }

    private void loadElementSettings() {
        File file = settingsFile();
        if (!file.exists()) return;
        try {
            Map<String, Boolean> map = GSON.fromJson(Files.readString(file.toPath()), SETTINGS_TYPE);
            if (map == null) return;
            for (StatElement element : StatElement.values()) {
                Boolean val = map.get(element.name());
                if (val != null) {
                    elementStates.put(element, val);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void saveElementSettings() {
        File file = settingsFile();
        try {
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            Map<String, Boolean> map = new java.util.LinkedHashMap<>();
            for (StatElement element : StatElement.values()) {
                map.put(element.name(), isElementEnabled(element));
            }
            Files.writeString(file.toPath(), GSON.toJson(map));
        } catch (Exception ignored) {
        }
    }
}
