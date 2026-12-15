package sweetie.evaware.api.system.backend;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

/**
 * Process-wide kill switch for the client's own hooks.
 *
 * Mixins cannot be unmounted at runtime, so hiding is done by refusing to run
 * anything behind them: input dispatch, screen replacement, 2D render and every
 * module that could act on the world are all gated on this flag.
 *
 * The flag is deliberately not persisted. A restart comes back clean and
 * un-hidden, which is the expected behaviour after a panic.
 */
public final class HookGate {
    private static volatile boolean hidden;

    private HookGate() {
    }

    public static boolean hidden() {
        return hidden;
    }

    public static void hide() {
        hidden = true;
    }

    public static void show() {
        hidden = false;
    }

    /**
     * Removes the client's on-disk footprint: every saved module config.
     * Called from the panic path, never automatically.
     */
    public static void wipeConfigs() {
        Path dir = Paths.get(ClientInfo.CONFIG_PATH_MAIN);
        if (!Files.isDirectory(dir)) return;

        try (Stream<Path> files = Files.list(dir)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                            // Locked file: nothing to do at panic time.
                        }
                    });
        } catch (IOException ignored) {
            // Directory unreadable: nothing to do at panic time.
        }
    }
}
