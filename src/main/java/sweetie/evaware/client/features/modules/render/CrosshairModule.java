package sweetie.evaware.client.features.modules.render;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lombok.Getter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ColorSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.RunSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.ui.crosshair.CrosshairEditorScreen;

import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

@ModuleRegister(name = "Crosshair", category = Category.RENDER)
public class CrosshairModule extends Module {
    @Getter private static final CrosshairModule instance = new CrosshairModule();

    public static final int GRID_SIZE = 17;
    public static final int THEME_PRIMARY = 0x01_FF_FF_FE;
    public static final int THEME_SECONDARY = 0x01_FF_FF_FD;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @Getter
    private final ModeSetting mode = new ModeSetting("Mode")
            .value("Custom")
            .values("Custom", "Cross", "Dot", "Circle");

    private final RunSetting drawCanvas = new RunSetting("Draw Crosshair").value(() -> {
        if (mc != null) {
            mc.setScreen(new CrosshairEditorScreen(mc.currentScreen));
        }
    }).setVisible(() -> mode.is("Custom"));

    @Getter
    private final SliderSetting pixelSize = new SliderSetting("Pixel size")
            .value(1.2f).range(0.5f, 3.0f).step(0.1f)
            .setVisible(() -> mode.is("Custom"));

    private final SliderSetting gap = new SliderSetting("Gap")
            .value(2.5f).range(0f, 10f).step(0.5f)
            .setVisible(() -> mode.is("Cross") || mode.is("Circle"));

    private final SliderSetting length = new SliderSetting("Length")
            .value(4.5f).range(1f, 14f).step(0.5f)
            .setVisible(() -> mode.is("Cross"));

    private final SliderSetting thickness = new SliderSetting("Thickness")
            .value(1.2f).range(0.5f, 4f).step(0.2f)
            .setVisible(() -> !mode.is("Custom"));

    private final BooleanSetting themeColor = new BooleanSetting("Theme color").value(true);
    private final ColorSetting customColor = new ColorSetting("Color")
            .value(Color.WHITE)
            .setVisible(() -> !themeColor.getValue());

    private final BooleanSetting dynamicAttack = new BooleanSetting("Dynamic cooldown").value(true);
    private final BooleanSetting targetHighlight = new BooleanSetting("Target highlight").value(true);
    private final BooleanSetting cooldownBar = new BooleanSetting("Cooldown bar").value(false);
    private final BooleanSetting onlyFirstPerson = new BooleanSetting("Only first person").value(true);

    private final int[] canvas = new int[GRID_SIZE * GRID_SIZE];
    private boolean canvasLoaded = false;

    public CrosshairModule() {
        applyDefaultCrossPreset(false);
        addSettings(
                mode, drawCanvas, pixelSize,
                gap, length, thickness,
                themeColor, customColor,
                dynamicAttack, targetHighlight, cooldownBar, onlyFirstPerson
        );
    }

    @Override
    public void onEvent() {
        EventListener render2d = Render2DEvent.getInstance().subscribe(new Listener<>(event -> {
            renderInHud(event.matrixStack());
        }));
        addEvents(render2d);
    }

    public boolean shouldReplaceVanilla() {
        return isEnabled();
    }

    public int[] getCanvas() {
        if (!canvasLoaded) {
            loadCanvas();
        }
        return canvas;
    }

    public int getPixel(int x, int y) {
        if (x < 0 || y < 0 || x >= GRID_SIZE || y >= GRID_SIZE) return 0;
        return getCanvas()[y * GRID_SIZE + x];
    }

    public void setPixel(int x, int y, int argb) {
        if (x < 0 || y < 0 || x >= GRID_SIZE || y >= GRID_SIZE) return;
        getCanvas()[y * GRID_SIZE + x] = argb;
    }

    public void clearCanvas() {
        Arrays.fill(canvas, 0);
        saveCanvas();
    }

    public void applyDefaultCrossPreset(boolean persist) {
        Arrays.fill(canvas, 0);
        int c = GRID_SIZE / 2;
        canvas[c * GRID_SIZE + c] = THEME_SECONDARY;
        for (int d = 2; d <= 5; d++) {
            canvas[(c - d) * GRID_SIZE + c] = THEME_PRIMARY;
            canvas[(c + d) * GRID_SIZE + c] = THEME_PRIMARY;
            canvas[c * GRID_SIZE + (c - d)] = THEME_PRIMARY;
            canvas[c * GRID_SIZE + (c + d)] = THEME_PRIMARY;
        }
        if (persist) {
            saveCanvas();
        }
    }

    public void applyPreset(String preset) {
        Arrays.fill(canvas, 0);
        int c = GRID_SIZE / 2;
        switch (preset) {
            case "Cross" -> {
                applyDefaultCrossPreset(true);
                return;
            }
            case "Plus" -> {
                for (int d = 0; d <= 4; d++) {
                    int col = d == 0 ? THEME_SECONDARY : THEME_PRIMARY;
                    canvas[(c - d) * GRID_SIZE + c] = col;
                    canvas[(c + d) * GRID_SIZE + c] = col;
                    canvas[c * GRID_SIZE + (c - d)] = col;
                    canvas[c * GRID_SIZE + (c + d)] = col;
                }
            }
            case "Dot" -> {
                int outline = new Color(10, 11, 16, 235).getRGB();
                canvas[(c - 1) * GRID_SIZE + c] = outline;
                canvas[(c + 1) * GRID_SIZE + c] = outline;
                canvas[c * GRID_SIZE + (c - 1)] = outline;
                canvas[c * GRID_SIZE + (c + 1)] = outline;
                canvas[c * GRID_SIZE + c] = THEME_PRIMARY;
            }
            case "X" -> {
                canvas[c * GRID_SIZE + c] = THEME_SECONDARY;
                for (int d = 2; d <= 5; d++) {
                    canvas[(c - d) * GRID_SIZE + (c - d)] = THEME_PRIMARY;
                    canvas[(c - d) * GRID_SIZE + (c + d)] = THEME_PRIMARY;
                    canvas[(c + d) * GRID_SIZE + (c - d)] = THEME_PRIMARY;
                    canvas[(c + d) * GRID_SIZE + (c + d)] = THEME_PRIMARY;
                }
            }
            case "Circle" -> {
                int r = 4;
                for (int y = 0; y < GRID_SIZE; y++) {
                    for (int x = 0; x < GRID_SIZE; x++) {
                        double dist = Math.hypot(x - c, y - c);
                        if (Math.abs(dist - r) <= 0.55) {
                            canvas[y * GRID_SIZE + x] = THEME_PRIMARY;
                        }
                    }
                }
                canvas[c * GRID_SIZE + c] = THEME_SECONDARY;
            }
        }
        saveCanvas();
    }

    public void loadCanvas() {
        canvasLoaded = true;
        Path path = getStoragePath();
        if (!Files.exists(path)) {
            saveCanvas();
            return;
        }
        try {
            String raw = Files.readString(path);
            CanvasData data = GSON.fromJson(raw, CanvasData.class);
            if (data != null && data.pixels != null && data.pixels.length == GRID_SIZE * GRID_SIZE) {
                System.arraycopy(data.pixels, 0, canvas, 0, canvas.length);
            }
        } catch (Exception ignored) {
        }
    }

    public void saveCanvas() {
        canvasLoaded = true;
        try {
            Files.createDirectories(Path.of(ClientInfo.CONFIG_PATH_OTHER));
            CanvasData data = new CanvasData();
            data.size = GRID_SIZE;
            data.pixels = Arrays.copyOf(canvas, canvas.length);
            Files.writeString(getStoragePath(), GSON.toJson(data));
        } catch (IOException ignored) {
        }
    }

    private Path getStoragePath() {
        return Path.of(ClientInfo.CONFIG_PATH_OTHER, "crosshair.json");
    }

    private void renderInHud(MatrixStack ms) {
        if (mc.player == null || mc.world == null || mc.options.hudHidden || mc.currentScreen != null) {
            return;
        }
        if (onlyFirstPerson.getValue() && !mc.options.getPerspective().isFirstPerson()) {
            return;
        }

        float cx = mc.getWindow().getScaledWidth() * 0.5f;
        float cy = mc.getWindow().getScaledHeight() * 0.5f;

        float cooldown = mc.player.getAttackCooldownProgress(0.5f);
        float spread = dynamicAttack.getValue() ? (1.0f - cooldown) * 3.0f : 0f;
        boolean onTarget = targetHighlight.getValue()
                && mc.crosshairTarget instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity living
                && living.isAlive();

        Color basePrimary = themeColor.getValue() ? UIColors.primary() : customColor.getValue();
        Color baseSecondary = themeColor.getValue() ? UIColors.secondary() : customColor.getValue();
        if (onTarget) {
            basePrimary = ColorUtil.interpolate(basePrimary, new Color(255, 76, 110), 0.72f);
            baseSecondary = ColorUtil.interpolate(baseSecondary, new Color(255, 195, 90), 0.55f);
        }

        switch (mode.getValue()) {
            case "Custom" -> renderCustomCanvas(ms, cx, cy, pixelSize.getValue(), spread, onTarget, basePrimary, baseSecondary);
            case "Cross" -> renderBuiltInCross(ms, cx, cy, gap.getValue() + spread, length.getValue(), thickness.getValue(), basePrimary, baseSecondary);
            case "Dot" -> {
                float r = thickness.getValue() * 1.4f + spread * 0.3f;
                RenderUtil.RECT.draw(ms, cx - r - 0.6f, cy - r - 0.6f, (r + 0.6f) * 2f, (r + 0.6f) * 2f, r + 0.6f, new Color(10, 11, 16, 180));
                RenderUtil.RECT.draw(ms, cx - r, cy - r, r * 2f, r * 2f, r, basePrimary);
            }
            case "Circle" -> {
                float radius = gap.getValue() + 2.5f + spread;
                float stroke = thickness.getValue();
                int segments = 24;
                for (int i = 0; i < segments; i++) {
                    double a = (Math.PI * 2.0 * i) / segments;
                    float px = cx + (float) (Math.cos(a) * radius) - stroke * 0.5f;
                    float py = cy + (float) (Math.sin(a) * radius) - stroke * 0.5f;
                    RenderUtil.RECT.draw(ms, px, py, stroke, stroke, stroke * 0.45f, basePrimary);
                }
                RenderUtil.RECT.draw(ms, cx - stroke * 0.5f, cy - stroke * 0.5f, stroke, stroke, stroke * 0.5f, baseSecondary);
            }
        }

        if (cooldownBar.getValue() && cooldown < 0.99f) {
            float barW = 18f;
            float barH = 2.0f;
            float bx = cx - barW * 0.5f;
            float by = cy + 12f;
            RenderUtil.RECT.draw(ms, bx, by, barW, barH, 1f, new Color(15, 16, 22, 165));
            RenderUtil.GRADIENT_RECT.draw(ms, bx, by, Math.max(2f, barW * cooldown), barH, 1f, basePrimary, baseSecondary, baseSecondary, basePrimary);
        }
    }

    public void renderCustomCanvas(
            MatrixStack ms,
            float cx,
            float cy,
            float cellPx,
            float spreadPx,
            boolean highlight,
            Color themePrim,
            Color themeSec
    ) {
        int[] pixels = getCanvas();
        int mid = GRID_SIZE / 2;

        for (int y = 0; y < GRID_SIZE; y++) {
            for (int x = 0; x < GRID_SIZE; x++) {
                int raw = pixels[y * GRID_SIZE + x];
                if (raw == 0) continue;

                Color color = resolvePixelColor(raw, themePrim, themeSec, highlight);
                int dx = x - mid;
                int dy = y - mid;

                float ox = dx * cellPx;
                float oy = dy * cellPx;
                if (spreadPx > 0.01f && (dx != 0 || dy != 0)) {
                    double len = Math.hypot(dx, dy);
                    ox += (float) ((dx / len) * spreadPx);
                    oy += (float) ((dy / len) * spreadPx);
                }

                float px = cx + ox - cellPx * 0.5f;
                float py = cy + oy - cellPx * 0.5f;
                RenderUtil.RECT.draw(ms, px, py, cellPx, cellPx, 0f, color);
            }
        }
    }

    public static Color resolvePixelColor(int raw, Color themePrim, Color themeSec, boolean highlight) {
        if (raw == THEME_PRIMARY) {
            return themePrim;
        }
        if (raw == THEME_SECONDARY) {
            return themeSec;
        }
        Color c = new Color(raw, true);
        if (highlight) {
            return ColorUtil.interpolate(c, new Color(255, 76, 110, c.getAlpha()), 0.55f);
        }
        return c;
    }

    private void renderBuiltInCross(MatrixStack ms, float cx, float cy, float gapVal, float lenVal, float thickVal, Color prim, Color sec) {
        float halfT = thickVal * 0.5f;
        RenderUtil.RECT.draw(ms, cx - halfT, cy - gapVal - lenVal, thickVal, lenVal, halfT * 0.5f, prim);
        RenderUtil.RECT.draw(ms, cx - halfT, cy + gapVal, thickVal, lenVal, halfT * 0.5f, prim);
        RenderUtil.RECT.draw(ms, cx - gapVal - lenVal, cy - halfT, lenVal, thickVal, halfT * 0.5f, prim);
        RenderUtil.RECT.draw(ms, cx + gapVal, cy - halfT, lenVal, thickVal, halfT * 0.5f, prim);
        RenderUtil.RECT.draw(ms, cx - halfT, cy - halfT, thickVal, thickVal, halfT, sec);
    }

    private static final class CanvasData {
        int size;
        int[] pixels;
    }
}
