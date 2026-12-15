package sweetie.evaware.inject.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.RunArgs;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sweetie.evaware.EvaWare;
import sweetie.evaware.api.event.events.client.GameLoopEvent;
import sweetie.evaware.api.event.events.client.TickEvent;
import sweetie.evaware.api.system.backend.HookGate;
import sweetie.evaware.api.system.backend.SharedClass;
import sweetie.evaware.api.utils.framelimiter.FrameLimiter;
import sweetie.evaware.client.ui.menu.CustomMainMenuScreen;

@Mixin(MinecraftClient.class)
public class MixinMinecraftClient {
    @Shadow public ClientWorld world;
    @Shadow private boolean disconnecting;

    @Unique
    private final FrameLimiter frameLimiter = new FrameLimiter(false);

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen replaceTitleScreen(Screen screen) {
        if (HookGate.hidden()) {
            return screen;
        }
        if (!CustomMainMenuScreen.isUseVanillaMenu()
                && (screen instanceof TitleScreen || (screen == null && !disconnecting && world == null))) {
            return CustomMainMenuScreen.getInstance();
        }
        return screen;
    }

    @Inject(method = "render", at = @At("HEAD"))
    public void gameLoopHook(boolean tick, CallbackInfo ci) {
        if (HookGate.hidden()) return;
        frameLimiter.execute(60, () -> GameLoopEvent.getInstance().call());
    }

    @Inject(method = "tick", at = @At("HEAD"))
    public void preTickHook(CallbackInfo ci) {
        if (HookGate.hidden()) return;
        if (SharedClass.player() == null) return;

        TickEvent.getInstance().call();
    }

    @Inject(method = "close", at = @At("HEAD"))
    public void closeHook(CallbackInfo ci) {
        EvaWare.getInstance().onClose();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    public void initHook(RunArgs args, CallbackInfo ci) {
        EvaWare.getInstance().postLoad();
    }
}
