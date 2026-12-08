package sweetie.evaware.inject.input;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sweetie.evaware.api.event.events.client.KeyEvent;
import sweetie.evaware.api.system.backend.SharedClass;
import sweetie.evaware.api.system.draggable.DraggableManager;
import sweetie.evaware.client.features.modules.render.InterfaceModule;
import sweetie.evaware.client.features.modules.render.ViewModelModule;
import sweetie.evaware.client.ui.clickgui.ScreenClickGUI;
import sweetie.evaware.client.ui.widget.WidgetManager;

@Mixin(Mouse.class)
public class MixinMouse {
    @Inject(method = "lockCursor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MinecraftClient;setScreen(Lnet/minecraft/client/gui/screen/Screen;)V"), cancellable = true)
    private void lockCursorHook(CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen instanceof ScreenClickGUI) {
            ci.cancel();
        }
    }

    @Inject(method = "onMouseButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/InactivityFpsLimiter;onInput()V"), cancellable = true)
    public void mousePressHook(long window, MouseInput input, int action, CallbackInfo ci) {
        if (SharedClass.player() == null) return;

        int button = input.button();
        KeyEvent.getInstance().call(new KeyEvent.KeyEventData(button, action, true));

        MinecraftClient mc = MinecraftClient.getInstance();
        boolean menuReleased = false;
        boolean viewModelReleased = false;
        if (mc.currentScreen != null) {
            if (action == 0) {
                if (InterfaceModule.getInstance().isEnabled()) {
                    menuReleased = WidgetManager.getInstance().handleRelease(button);
                }
                viewModelReleased = ViewModelModule.getInstance().handleChatRelease(button);
            } else if (action == 1) {
                double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
                double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
                if (InterfaceModule.getInstance().isEnabled() && WidgetManager.getInstance().handleClick(mouseX, mouseY, button)) {
                    ci.cancel();
                    return;
                }
                if (ViewModelModule.getInstance().handleChatClick(mouseX, mouseY, button)) {
                    ci.cancel();
                    return;
                }
            }
        }

        DraggableManager.getInstance().getDraggables().forEach((s, draggable) -> {
            if (draggable.getModule().isEnabled()) {
                if (action == 0) {
                    draggable.onRelease(button);
                } else if (action == 1) {
                    draggable.onClick(button);
                }
            }
        });

        if (menuReleased || viewModelReleased) {
            ci.cancel();
        }
    }

    @Inject(method = "onCursorPos", at = @At("HEAD"))
    private void cursorPosHook(long window, double x, double y, CallbackInfo ci) {
        if (SharedClass.player() == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() != null && ViewModelModule.getInstance().isDragging()) {
            double mouseX = x / mc.getWindow().getScaleFactor();
            double mouseY = y / mc.getWindow().getScaleFactor();
            ViewModelModule.getInstance().handleChatDrag(mouseX, mouseY);
        }
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void mouseScrollHook(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (SharedClass.player() == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen == null || mc.getWindow() == null) return;

        double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
        double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
        if (InterfaceModule.getInstance().isEnabled() && WidgetManager.getInstance().handleScroll(mouseX, mouseY, vertical)) {
            ci.cancel();
            return;
        }
        if (ViewModelModule.getInstance().handleChatScroll(mouseX, mouseY, vertical)) {
            ci.cancel();
        }
    }
}
