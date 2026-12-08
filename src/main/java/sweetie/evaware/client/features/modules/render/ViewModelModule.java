package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.RunSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.fonts.Fonts;
import sweetie.evaware.client.services.RenderService;
import sweetie.evaware.client.ui.widget.Widget;
import sweetie.evaware.client.ui.widget.WidgetManager;

import java.awt.*;
import java.util.Locale;

@ModuleRegister(name = "View Model", category = Category.RENDER)
public class ViewModelModule extends Module {
    @Getter private static final ViewModelModule instance = new ViewModelModule();

    public final SliderSetting rightX = new SliderSetting("Right X").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting rightY = new SliderSetting("Right Y").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting rightZ = new SliderSetting("Right Z").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting rightScale = new SliderSetting("Right size").value(1f).range(0.2f, 2.5f).step(0.05f);
    public final SliderSetting leftX = new SliderSetting("Left X").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting leftY = new SliderSetting("Left Y").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting leftZ = new SliderSetting("Left Z").value(0f).range(-2f, 2f).step(0.02f);
    public final SliderSetting leftScale = new SliderSetting("Left size").value(1f).range(0.2f, 2.5f).step(0.05f);
    public final BooleanSetting editInChat = new BooleanSetting("Edit in chat").value(true);

    private final RunSetting reset = new RunSetting("Reset").value(this::resetPos);

    @Getter private boolean dragging;
    private boolean draggingRight;
    private boolean editingRightLast = true;
    private double lastDragX;
    private double lastDragY;
    private long hintUntilMs;

    public ViewModelModule() {
        addSettings(rightX, rightY, rightZ, rightScale, leftX, leftY, leftZ, leftScale, editInChat, reset);
    }

    @Override
    public void onDisable() {
        dragging = false;
    }

    @Override
    public void onEvent() {
        EventListener render2DEvent = Render2DEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!(mc.currentScreen instanceof ChatScreen) || !editInChat.getValue()) {
                dragging = false;
                return;
            }
            if (!dragging && System.currentTimeMillis() > hintUntilMs) {
                return;
            }
            renderChatHint(event.matrixStack());
        }));
        addEvents(render2DEvent);
    }

    public boolean handleChatClick(double mouseX, double mouseY, int button) {
        if (button != 0 || !canEditInChat(mouseX, mouseY)) return false;

        dragging = true;
        draggingRight = isRightSide(mouseX);
        editingRightLast = draggingRight;
        lastDragX = mouseX;
        lastDragY = mouseY;
        hintUntilMs = System.currentTimeMillis() + 1600L;
        return true;
    }

    public void handleChatDrag(double mouseX, double mouseY) {
        if (!dragging) return;
        if (!isEnabled() || !editInChat.getValue() || !(mc.currentScreen instanceof ChatScreen) || mc.getWindow() == null) {
            dragging = false;
            return;
        }

        double dx = mouseX - lastDragX;
        double dy = mouseY - lastDragY;
        lastDragX = mouseX;
        lastDragY = mouseY;

        float sensitivity = 2.2f / Math.max(1f, mc.getWindow().getScaledHeight());
        if (draggingRight) {
            adjustSlider(rightX, (float) (dx * sensitivity));
            adjustSlider(rightY, (float) (-dy * sensitivity));
        } else {
            // Left arm X translation is negated in SwingAnimationModule, so invert dx to match cursor motion.
            adjustSlider(leftX, (float) (-dx * sensitivity));
            adjustSlider(leftY, (float) (-dy * sensitivity));
        }
        hintUntilMs = System.currentTimeMillis() + 1600L;
    }

    public boolean handleChatRelease(int button) {
        if (button == 0 && dragging) {
            dragging = false;
            hintUntilMs = System.currentTimeMillis() + 1200L;
            return true;
        }
        return false;
    }

    public boolean handleChatScroll(double mouseX, double mouseY, double vertical) {
        if (vertical == 0.0 || !canEditInChat(mouseX, mouseY)) return false;

        boolean right = isRightSide(mouseX);
        editingRightLast = right;
        SliderSetting scaleSetting = right ? rightScale : leftScale;
        float delta = (float) Math.signum(vertical) * 0.05f;
        adjustSlider(scaleSetting, delta);
        hintUntilMs = System.currentTimeMillis() + 1600L;
        return true;
    }

    private boolean canEditInChat(double mouseX, double mouseY) {
        if (!isEnabled() || !editInChat.getValue() || mc.player == null || mc.getWindow() == null) return false;
        if (!(mc.currentScreen instanceof ChatScreen)) return false;
        if (WidgetManager.getInstance().getScaleMenu().isOpen()) return false;

        float screenH = mc.getWindow().getScaledHeight();
        if (mouseY >= screenH - 22.0) return false;

        for (Widget widget : WidgetManager.getInstance().getWidgets()) {
            if (widget.isEnabled() && widget.getDraggable().isHovering()) {
                return false;
            }
        }
        return true;
    }

    private boolean isRightSide(double mouseX) {
        return mc.getWindow() == null || mouseX >= mc.getWindow().getScaledWidth() * 0.5;
    }

    private void adjustSlider(SliderSetting setting, float delta) {
        float clamped = MathHelper.clamp(setting.getValue() + delta, setting.getMin(), setting.getMax());
        float rounded = Math.round(clamped * 100f) / 100f;
        setting.setValue(rounded);
    }

    private void renderChatHint(MatrixStack ms) {
        if (mc.getWindow() == null) return;
        boolean right = dragging ? draggingRight : editingRightLast;
        float xVal = right ? rightX.getValue() : leftX.getValue();
        float yVal = right ? rightY.getValue() : leftY.getValue();
        float sizeVal = right ? rightScale.getValue() : leftScale.getValue();

        String text = String.format(
                Locale.US,
                "ViewModel [%s]  X: %.2f  Y: %.2f  Size: %.2fx",
                right ? "Right" : "Left", xVal, yVal, sizeVal
        );

        float fontSize = RenderService.getInstance().scaled(7.0f);
        float padX = RenderService.getInstance().scaled(8f);
        float h = RenderService.getInstance().scaled(16f);
        float w = Fonts.SF_MEDIUM.getWidth(text, fontSize) + padX * 2f;
        float x = (mc.getWindow().getScaledWidth() - w) * 0.5f;
        float y = RenderService.getInstance().scaled(12f);

        Color border = ColorUtil.setAlpha(UIColors.primary(), 210);
        Color bg = new Color(12, 13, 18, 225);
        RenderUtil.RECT.draw(ms, x, y, w, h, h * 0.5f, border);
        RenderUtil.RECT.draw(ms, x + 0.8f, y + 0.8f, w - 1.6f, h - 1.6f, Math.max(0f, h * 0.5f - 0.8f), bg);
        Fonts.SF_MEDIUM.drawText(ms, text, x + padX, y + (h - fontSize) * 0.5f, fontSize, UIColors.textColor());
    }

    private void resetPos() {
        rightX.setValue(0f);
        rightY.setValue(0f);
        rightZ.setValue(0f);
        rightScale.setValue(1f);
        leftX.setValue(0f);
        leftY.setValue(0f);
        leftZ.setValue(0f);
        leftScale.setValue(1f);
    }
}
