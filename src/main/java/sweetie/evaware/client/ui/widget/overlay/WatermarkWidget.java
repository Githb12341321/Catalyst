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
        PING("Ping"),
        TIME("Time");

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
            elementStates.put(element, element == StatElement.NAME || element == StatElement.FPS || element == StatElement.TIME);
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

    private record StatPart(String text, String icon) {}
    private static final java.time.format.DateTimeFormatter CLOCK = java.time.format.DateTimeFormatter.ofPattern("HH:mm");

    @Override
    public void render(MatrixStack matrixStack) {
        if (mc.player == null) return;
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float height = scaled(14f);
        float pad = scaled(5f);
        float font = scaled(5.5f);
        float logo = scaled(7f);
        float avatar = scaled(9f);
        List<StatPart> parts = collectEnabledParts();
        float width = pad * 2f + logo + scaled(4f) + avatar;
        for (StatPart part : parts) width += scaled(11f) + getMediumFont().getWidth(part.text(), font);
        drawHudCard(matrixStack, x, y, width, height, scaled(5f), 255, false);
        RenderUtil.TEXTURE_RECT.draw(matrixStack, x + pad, y + (height - logo) / 2f, logo, logo, 0f,
                hudAccent(255), 0f, 0f, 1f, 1f, FileUtil.getImage("interface/logo"));
        float avatarX = x + pad + logo + scaled(4f);
        RenderUtil.TEXTURE_RECT.drawHead(matrixStack, mc.player, avatarX, y + (height - avatar) / 2f,
                avatar, avatar, 0f, scaled(3f), Color.WHITE);
        float partX = avatarX + avatar + scaled(4f);
        for (StatPart part : parts) {
            float iconSize = scaled(4.5f);
            float iconY = y + (height - iconSize) / 2f;
            if (part.icon().equals("clock")) {
                RenderUtil.RECT.draw(matrixStack, partX, iconY, iconSize, iconSize, iconSize / 2f, hudAccent(255));
                RenderUtil.RECT.draw(matrixStack, partX + scaled(2f), iconY + scaled(.8f), scaled(.55f), scaled(1.7f), 0f, new Color(28, 35, 57));
                RenderUtil.RECT.draw(matrixStack, partX + scaled(2f), iconY + scaled(2f), scaled(1.3f), scaled(.55f), 0f, new Color(28, 35, 57));
            } else if (part.icon().equals("user")) {
                RenderUtil.RECT.draw(matrixStack, partX + scaled(1f), iconY, scaled(2.5f), scaled(2.5f), scaled(1.25f), hudAccent(255));
                RenderUtil.RECT.draw(matrixStack, partX, iconY + scaled(2.5f), iconSize, scaled(2f), scaled(1f), hudAccent(255));
            } else {
                sweetie.evaware.api.utils.render.fonts.Fonts.ICONS.drawText(matrixStack, part.icon(), partX, iconY, iconSize, hudAccent(255));
            }
            float textX = partX + scaled(6.5f);
            getMediumFont().drawText(matrixStack, part.text(), textX, y + (height - font) / 2f, font, hudText(255));
            partX = textX + getMediumFont().getWidth(part.text(), font) + scaled(4.5f);
        }
        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private List<StatPart> collectEnabledParts() {
        List<StatPart> parts = new ArrayList<>();
        if (isElementEnabled(StatElement.NAME)) parts.add(new StatPart(mc.player.getName().getString(), "user"));
        if (isElementEnabled(StatElement.FPS)) parts.add(new StatPart(mc.getCurrentFps() + " FPS", "Y"));
        if (isElementEnabled(StatElement.BPS)) parts.add(new StatPart(String.format(Locale.US, "%.2f BPS", MathUtil.getEntityBPS(mc.player)), "V"));
        if (isElementEnabled(StatElement.XYZ)) parts.add(new StatPart(String.format(Locale.US, "%.0f %.0f %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ()), "W"));
        if (isElementEnabled(StatElement.PING)) parts.add(new StatPart(getPing() + " ms", "B"));
        if (isElementEnabled(StatElement.TIME)) parts.add(new StatPart(java.time.LocalTime.now().format(CLOCK), "clock"));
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
