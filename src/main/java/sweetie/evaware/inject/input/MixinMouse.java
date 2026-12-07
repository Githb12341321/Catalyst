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

    @Inject(method = "onMouseButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/InactivityFpsLimiter;onInput()V"))
    public void mousePressHook(long window, MouseInput input, int action, CallbackInfo ci) {
        if (SharedClass.player() == null) return;

        int button = input.button();
        KeyEvent.getInstance().call(new KeyEvent.KeyEventData(button, action, true));

        MinecraftClient mc = MinecraftClient.getInstance();
        if (action == 1 && InterfaceModule.getInstance().isEnabled() && mc.currentScreen != null) {
            double mouseX = mc.mouse.getX() / mc.getWindow().getScaleFactor();
            double mouseY = mc.mouse.getY() / mc.getWindow().getScaleFactor();
            if (WidgetManager.getInstance().handleClick(mouseX, mouseY, button)) {
                return;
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
    }
}
