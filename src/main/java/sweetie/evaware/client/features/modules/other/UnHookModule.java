package sweetie.evaware.client.features.modules.other;

import lombok.Getter;
import net.minecraft.client.gui.screen.Screen;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleManager;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.system.backend.HookGate;

/**
 * Panic switch.
 *
 * Turning it on puts the process back to a vanilla-looking state in one tick:
 * every other module is disabled (packet-holding modules flush in their own
 * onDisable), client screens close, the HUD stops drawing, the window title is
 * restored, and HookGate blocks any further input dispatch or screen swap.
 *
 * It stays enabled while hidden. Its own bind is the only key that still works,
 * so the same key brings the client back.
 */
@ModuleRegister(name = "UnHook", category = Category.OTHER)
public class UnHookModule extends Module {
    @Getter private static final UnHookModule instance = new UnHookModule();

    private final BooleanSetting wipeConfigs = new BooleanSetting("Wipe configs").value(false);
    private final BooleanSetting restoreTitle = new BooleanSetting("Restore title").value(true);
    private final BooleanSetting closeScreens = new BooleanSetting("Close screens").value(true);

    public UnHookModule() {
        addSettings(wipeConfigs, restoreTitle, closeScreens);
    }

    @Override
    public void onEnable() {
        hide();
    }

    @Override
    public void onDisable() {
        HookGate.show();
    }

    @Override
    public void onEvent() {
        // Nothing to subscribe: the whole module is one action, run in onEnable.
    }

    /**
     * Safe to call from any key handler: idempotent, and it never touches the
     * world, only the client's own state.
     */
    public void hide() {
        HookGate.hide();

        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module == this) continue;
            // config = true skips the toggle sound; a panic should be silent.
            module.setEnabled(false, true);
        }

        if (mc.player != null && mc.inGameHud != null) {
            mc.inGameHud.getChatHud().clear(true);
        }

        if (closeScreens.getValue() && mc.currentScreen != null && isClientScreen(mc.currentScreen)) {
            mc.setScreen(null);
        }

        if (restoreTitle.getValue() && mc.getWindow() != null) {
            mc.getWindow().setTitle("Minecraft 1.21.11");
        }

        if (wipeConfigs.getValue()) {
            HookGate.wipeConfigs();
        }
    }

    private boolean isClientScreen(Screen screen) {
        return screen.getClass().getName().startsWith("sweetie.evaware");
    }
}
